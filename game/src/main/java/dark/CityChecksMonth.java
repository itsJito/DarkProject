package dark;

import static dark.CityChecks.*;

import dark.ai.Elapsed;
import dark.ai.Routine;
import dark.econ.Money;
import dark.econ.Tax;
import dark.world.DevCity;
import java.util.*;
import rpg.ai.Npc;

/** Does anybody in this town have a life. CITY_ONLY=cityMonth,liveMorning,liveNine,liveLunch,liveEvening,liveNight,clockRate,liveWatch,liveWalk,liveRound,roadRoutes,rushForgets,liveRoad,seatStarts,seatFreed,sitFilm,noJumps,shopDay,dinnerTime,oldHunger,messHall,whoLives,oldTown,tightSpot,liveTurf,sameDay */
final class CityChecksMonth {
    private CityChecksMonth() {}
    private static final int DAYS = Integer.parseInt(System.getenv().getOrDefault("MONTH_DAYS", "30"));
    private static final String[] TILLS = {"biz:store", "biz:diner", "biz:restaurant", "biz:clothing", "biz:gunstore", "biz:jeweler", "biz:supplier", "biz:landlord", "biz:bank", "biz:utility", "biz:vending", Tax.TREASURY, Tax.POLICE, Tax.CIVIC, "org:mafia", "org:kinfolk", "org:demonios", "org:yakuza", "org:union", "civ:errands", "biz:fence"};

    private static List<Npc> locals() { List<Npc> l = new ArrayList<>(); for (Npc n : g.npcs) if (!n.dummy && n.routine != null && n.routine.visitor == null) l.add(n); return l; }
    private static List<Npc> visitors() { List<Npc> l = new ArrayList<>(); for (Npc n : g.npcs) if (!n.dummy && n.routine != null && n.routine.visitor != null) l.add(n); return l; }
    private static long worth(Npc n) { return c.money.pocketOf(n.id) + c.money.checkingOf(n.id) + c.money.savingsOf(n.id); }
    private static String spread(List<Npc> l) { long[] w = l.stream().mapToLong(CityChecksMonth::worth).sorted().toArray(); if (w.length == 0) return "-"; return String.format("low $%d, 10%% $%d, middle $%d, 90%% $%d, top $%d", w[0], w[w.length / 10], w[w.length / 2], w[w.length * 9 / 10], w[w.length - 1]); }
    private static long owed() { long t = 0; for (var k : c.money.claims) if (k.wage) t += k.amount; return t; }
    private static String tills() { StringBuilder b = new StringBuilder(); for (String k : TILLS) if (c.ledger.has(k)) b.append(k.substring(k.indexOf(':') + 1)).append(' ').append(c.ledger.balance(k)).append("  "); return b.toString(); }
    private static final Set<Integer> gone = new HashSet<>();

    /** THE FAST SIMULATION: thirty days lived in ten-minute steps. Nobody's legs move; the money, the shifts and the meals are real. */
    static void cityMonth() {
        t.section("Month: " + DAYS + " days, FAST SIMULATION (ten-minute steps, nobody watched walking)");
        CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        t.frames(120); CityChecksEvents.hour(6); t.frames(30);
        List<Npc> us = locals(), them = visitors(); int alive0 = (int) g.npcs.stream().filter(n -> n.alive).count();
        System.out.printf("    (month) %d residents with a routine, %d visitors, %d people in all%n", us.size(), them.size(), g.npcs.size());
        System.out.println("    (month) start: " + spread(us)); System.out.println("    (month) tills: " + tills());
        c.elapsed.salt = Long.parseLong(System.getenv().getOrDefault("MONTH_SEED", "0")) * 7919; long in0 = c.ledger.poured(), out0 = c.ledger.drained(), held0 = c.ledger.internalTotal();
        System.out.println("    (month) seed " + c.elapsed.salt / 7919 + ", held $" + held0); c.elapsed.lives.clear(); c.elapsed.steps = 0; long[] ext0 = {ext("ext:contracts"), ext(Tax.OUTSIDE), ext("ext:sales")};
        Map<String, Integer> dry = new TreeMap<>(); Map<Long, Integer> broke = new HashMap<>(); long real = System.nanoTime(); double from = g.state.minutes; int misplaced = 0, looked = 0;
        List<Long> held = new ArrayList<>(); Map<Long, Map<String, Long>> why = new HashMap<>(); double seen = g.state.minutes; Map<String, Integer> moved = new HashMap<>(); Map<String, Long> last = new HashMap<>();
        Map<String, Integer> wrong = new TreeMap<>(); Map<String, Long> low = new TreeMap<>(); long owedMax = 0;
        for (int d = 0; d < DAYS; d++) {
            boolean look = d % 6 == 0;
            for (double h : new double[]{14, 20, 27, 30}) {
                double to = Math.floor(from / 1440) * 1440 + d * 1440 + h * 60, by = to - g.state.minutes; if (by <= 0) continue;
                g.advanceTime(by, look ? "a night of it" : "the month"); t.frames(2);
                if (!look || h == 30) continue;
                for (Npc n : us) {
                    if (!n.alive || g.law.inCustody(n) || n.duty != null || n.hunt != null || n.fightTarget != 0 || c.military.enlisted(n.id)) continue;
                    double hr = g.state.hourOfDay(); Routine r = n.routine; looked++;
                    String in = r.bedtime(hr) ? "home" : r.onShift(hr) ? "work" : "out"; float x = in.equals("home") ? n.homeX : r.postX, z = in.equals("home") ? n.homeZ : r.postZ;
                    if (!in.equals("out") && Math.hypot(n.x - x, n.z - z) > 10) { misplaced++; wrong.merge(String.format("%s: %s (%s, home %s at %.0f,%.0f, really at %.0f,%.0f %s, %s)", in, n.name, r.schedule, r.home, n.homeX, n.homeZ, n.x, n.z, String.valueOf(c.hold(n)), n.lastOutcome), 1, Integer::sum); }
                }
            }
            for (var st : c.stores.stores.values()) for (var l : st.lines.values()) if (l.qty == 0) dry.merge(st.id + "/" + l.sku, 1, Integer::sum);
            for (var e : c.ledger.log()) if (e.minute() > seen) { trace(why, e.to(), e.reason(), e.amount()); trace(why, e.from(), e.reason(), -e.amount()); } seen = g.state.minutes;
            for (Npc n : us) if (n.alive && worth(n) < 5) broke.merge(n.id, 1, Integer::sum);
            for (String k : TILLS) if (c.ledger.has(k)) { long b = c.ledger.balance(k); low.merge(k, b, Math::min); Long o = last.put(k, c.ledger.get(k).turnover); if (o != null && o != c.ledger.get(k).turnover) moved.merge(k, 1, Integer::sum); }
            owedMax = Math.max(owedMax, owed()); long in1 = c.ledger.poured(), out1 = c.ledger.drained();
            System.out.printf("    (month) money, day %2d: in $%d, out $%d, held $%d%n", d + 1, in1 - in0, out1 - out0, c.ledger.internalTotal()); held.add(c.ledger.internalTotal()); in0 = in1; out0 = out1;
            if (d % 5 == 4 || d == 0) System.out.printf("    (month) day %2d: %s | wages owed $%d | %s%n", d + 1, spread(us), owed(), tills());
        }
        double secs = (System.nanoTime() - real) / 1e9; int days = DAYS;
        System.out.printf("    (month) %d days in %.1f s, %d steps%n", days, secs, c.elapsed.steps);
        List<String> idle = new ArrayList<>(), sleepless = new ArrayList<>(), starved = new ArrayList<>(), shut = new ArrayList<>(), unpaid = new ArrayList<>(); double work = 0, sleep = 0, out = 0, meals = 0, home = 0; int count = 0;
        for (Npc n : us) {
            Elapsed.Life l = c.elapsed.lives.get(n.id); if (!n.alive || c.military.enlisted(n.id)) continue;
            if (l == null) { idle.add(n.name + " (nothing at all)"); continue; }
            count++; work += l.work / 60.0 / days; sleep += l.sleep / 60.0 / days; out += l.leisure / 60.0 / days; meals += l.meals / (double) days; home += l.homeMeals / (double) days;
            boolean job = n.routine.schedule != Routine.Schedule.IDLE;
            if (job && l.worked.cardinality() < due(n.routine, (int) (from / 1440), days) * .9) idle.add(n.name + " " + l.worked.cardinality());
            if (l.slept.cardinality() < days * .9) sleepless.add(n.name + " " + l.slept.cardinality());
            if (l.ate.cardinality() < days * .9) starved.add(n.name + " " + l.ate.cardinality());
            if (l.out.cardinality() < days * .8) shut.add(n.name + " " + l.out.cardinality());
            if (n.routine.employer != null && l.shifts < days * .8) unpaid.add(n.name + " " + l.shifts);
        }
        System.out.printf("    (month) the average day: %.1f h work, %.1f h sleep, %.1f h to themselves, %.1f meals bought, %.1f at home%n", work / count, sleep / count, out / count, meals / count, home / count);
        Map<String, double[]> by = new TreeMap<>(); for (Npc n : us) { var l = c.elapsed.lives.get(n.id); if (l != null) { var q = by.computeIfAbsent(n.routine.schedule.name(), k -> new double[4]); q[0]++; q[1] += l.work / 60.0 / days; q[2] += l.meals / (double) days; q[3] += l.homeMeals / (double) days; } }
        for (var e : by.entrySet()) System.out.printf("    (month)   %s: %.0f people, %.1f h work, %.1f meals bought, %.1f at home%n", e.getKey(), e.getValue()[0], e.getValue()[1] / e.getValue()[0], e.getValue()[2] / e.getValue()[0], e.getValue()[3] / e.getValue()[0]);
        System.out.println("    (month) end: " + spread(us)); System.out.println("    (month) lowest tills: " + low);
        System.out.printf("    (month) from outside: contracts $%d, public money $%d, visitors' trade $%d; income tax $%d, sales tax $%d%n", ext("ext:contracts") - ext0[0], ext(Tax.OUTSIDE) - ext0[1], ext("ext:sales") - ext0[2], c.money.tax.incomeCollected, c.money.tax.salesCollected);
        System.out.println("    (month) shelves empty at day's end (days): " + dry); System.out.println("    (month) in the wrong place: " + wrong);
        List<String> top = new ArrayList<>(); us.stream().sorted(Comparator.comparingLong(n -> -worth(n))).limit(6).forEach(n -> top.add(n.name + " $" + worth(n) + " (" + n.routine.title + ")")); System.out.println("    (month) richest: " + top);
        t.need("everybody with a job goes to it " + first(idle), idle.isEmpty()); t.need("everybody sleeps " + first(sleepless), sleepless.isEmpty());
        t.need("everybody eats " + first(starved), starved.isEmpty()); t.need("everybody gets some time to themselves " + first(shut), shut.isEmpty());
        t.need("shop staff get paid for their shifts " + first(unpaid), unpaid.isEmpty());
        t.need(String.format("people are where the hour says (%d of %d not)", misplaced, looked), looked > 0 && misplaced <= looked * .03);
        String rec = c.ledger.reconcile(); t.need("every dollar's accounted for (" + rec + ")", rec == null || rec.isEmpty());
        for (String k : TILLS) if (c.ledger.has(k) && c.ledger.balance(k) < 0) t.need(k + " isn't in the red", false);
        t.need("nobody's owed a week's wages (most owed $" + owedMax + ")", owedMax < 1500);
        List<Long> look = new ArrayList<>(broke.keySet()); look.sort(Comparator.comparingInt(k -> -broke.get(k)));
        us.stream().sorted(Comparator.comparingLong(n -> -worth(n))).limit(3).forEach(n -> look.add(Math.min(6, look.size()), n.id));
        for (long id : look.subList(0, Math.min(9, look.size()))) { Npc n = (Npc) g.actor(id); var led = c.elapsed.lives.get(id); System.out.printf("    (month) books of %s (%s, %s, employer %s): $%d now, worked %d days, skint %d days, %s%n", n.name, n.title, n.routine.key, n.routine.employer, worth(n), led == null ? 0 : led.worked.cardinality(), broke.getOrDefault(id, 0), why.get(id)); }
        List<String> poor = new ArrayList<>(); for (var e : broke.entrySet()) if (e.getValue() > days / 2) poor.add(g.nameOf(e.getKey())); t.need("nobody's skint for good " + first(poor), poor.isEmpty());
        long[] w = us.stream().filter(n -> n.alive).mapToLong(CityChecksMonth::worth).sorted().toArray(); long mid = w[w.length / 2];
        t.need("a month's work doesn't make everybody rich, or poor (middle $" + mid + ")", mid >= 60 && mid <= 3500);
        t.need("shops keep something on the shelves " + dry, dry.values().stream().noneMatch(v -> v > days / 3));
        List<String> flat = new ArrayList<>(); for (String k : new String[]{"biz:store", "biz:diner", "biz:restaurant", "biz:clothing", "biz:supplier", "biz:landlord", Tax.POLICE, Tax.CIVIC}) if (c.ledger.balance(k) < 200) flat.add(k + " " + c.ledger.balance(k)); t.need("no business or service goes under " + flat, flat.isEmpty());
        var hh = c.households; int behind = 0, tenants = 0; long arrears = 0; for (var r : hh.rents.values()) { tenants++; arrears += r.owed; if (r.owed > 300) behind++; }
        System.out.printf("    (month) groceries $%d (%d went without), wages $%d, rent $%d, spent out $%d, overheads $%d, arrears $%d%n", hh.groceries, hh.wentWithout, hh.wages, hh.rentPaid, hh.spent, hh.overheads, arrears);
        System.out.printf("    (month) OUTSIDE MONEY, nobody here paid it: crews and club $%d%n", hh.takings);
        t.need("rent gets paid (" + tenants + " tenants, " + behind + " more than a week behind)", tenants > 60 && (days < 8 || hh.rentPaid > 0) && behind <= tenants / 20);
        List<String> dead0 = new ArrayList<>(); for (String k : TILLS) if (c.ledger.has(k) && !Set.of("civ:errands", "biz:fence", "org:union").contains(k) && moved.getOrDefault(k, 0) < Math.max(1, days / 7)) dead0.add(k); t.need("money moves through every till " + first(dead0), dead0.isEmpty());
        System.out.println("    (month) nobody but the player uses: errands, fence; union pot only moves in a dispute"); t.need("sales tax gets collected", c.money.tax.salesCollected > 0);
        int dead = 0; for (Npc n : us) if (!n.alive) dead++; t.need("they're still here at the end of it (" + dead + " gone)", dead <= us.size() / 20);
        Set<Integer> dow = new HashSet<>(); StringBuilder weeks = new StringBuilder(); double worst = 0; for (int d = 14; d < held.size(); d += 7) { double up = held.get(d) / (double) held.get(d - 7) - 1; weeks.append(String.format("day %d $%d (%+.1f%%) ", d + 1, held.get(d), up * 100)); if (d >= 21) worst = Math.max(worst, Math.abs(up)); }
        System.out.println("    (month) same day each week: " + weeks);
        if (days >= 22) t.need(String.format("the money in town levels off (worst week %.1f%%)", worst * 100), worst < .03);
        t.need("the tax was collected and spent", c.money.tax.incomeCollected > 0 && c.money.tax.allocatedPolice > 0);
    }
    // ------------------------------------------------------------------ watched live: real legs, real doors
    /** Alex: dinner time, nobody's hunger touched. Who eats and how hungry they were, and two of them on film: one at a counter, one in the barracks. SUPPER_AT=diner|military for just the one. */
    static void dinnerTime() {
        String only = System.getenv().getOrDefault("SUPPER_AT", "diner|military"); double from = Double.parseDouble(System.getenv().getOrDefault("SUPPER_FROM", "18.1"));
        for (String at : only.split("\\|")) {
            boolean base = at.equals("military"); t.section("Alex's dinner time at the " + at + ", WATCHED LIVE"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
            c.elapsed.salt = Long.parseLong(System.getenv().getOrDefault("MONTH_SEED", "0")) * 7919; double by = ((from - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by + 1440, "a night of it");
            float[] spot = base ? DevCity.place(at).point("gather") : DevCity.place(at).point("door"); t.at(spot[0], spot[1], spot[2], 0); t.frames(60); c.trade.diary = new ArrayList<>(); float[] till = base ? null : dark.econ.Trade.till(at);
            Map<Long, Float> began = new HashMap<>(); Set<Long> tried = new HashSet<>(), fed = new HashSet<>(); Map<String, Integer> how = new TreeMap<>(); Npc star = null; float empty = 0; double t0 = g.time, bite = -1; int seen = 0;
            while (g.time - t0 < 150 && (bite < 0 || g.time < bite + 10)) {
                for (Npc n : locals()) if (n.alive) began.put(n.id, n.hunger); t.frames(star != null ? 6 : 15);
                for (; seen < c.trade.diary.size(); seen++) { var b = c.trade.diary.get(seen); if (b.fed() && began.containsKey(b.who()) && fed.add(b.who())) how.merge(began.get(b.who()) > .55f ? "because they were starving for it" : "because it was dinner time", 1, Integer::sum); }
                if (star == null) for (Npc n : locals()) {
                    if (star != null || !n.loaded || !n.alive || tried.contains(n.id) || base != c.military.enlisted(n.id) || n.hunger > .55f) continue;
                    boolean off = base ? "going home to eat".equals(n.routine.doing) && Math.hypot(n.x - n.homeX, n.z - n.homeZ) > 3 : "going for food".equals(n.routine.doing) && Math.hypot(n.x - till[0], n.z - till[2]) < 14;
                    if (off) { tried.add(n.id); empty = n.hunger; if (CityChecksReel.film("dinner-" + at, astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, List.of(n), List.of())) star = n; }
                }
                if (star != null && bite < 0 && "eating".equals(star.routine.doing)) { bite = g.time; t.reel.mark("the first bite"); }
            }
            t.cut(); g.reviewCam = null; c.trade.diary = null;
            if (base) { int two = 0; StringBuilder in = new StringBuilder(); var men = c.military.roster(); for (Npc n : men) for (Npc o : men) if (n.id < o.id && n.alive && o.alive && Math.abs(n.y - o.y) < 1 && Math.hypot(n.x - o.x, n.z - o.z) < .4) { two++; in.append(' ').append(n.name).append(" (").append(n.routine.doing).append(") in ").append(o.name).append(" (").append(o.routine.doing).append(");"); }
                System.out.println("    (dinner time) soldiers stood inside each other: " + two + in); t.need("nobody's stood inside anybody (" + two + " pairs)", two == 0); }
            System.out.printf("    (dinner time) %s, to %s: ate %s; on film %s, hunger %.2f when they set off%n", at, clock(), how, star == null ? "nobody" : star.name + " (" + star.routine.title + ")", empty);
            t.need("somebody has their dinner at the " + at + " on film", bite >= 0); t.need("the books balance", c.ledger.reconcile() == null);
        }
    }
    /** Alex: a town saved when everybody got hungry twice as fast. Nobody loses their dinner over it. OLD_SAVES=a,b */
    static void oldHunger() {
        for (String f : System.getenv().getOrDefault("OLD_SAVES", "build/rebuild.json").split(",")) {
            t.section("Alex's old stomachs: " + f); t.need("it loads", new rpg.SaveSystem(g).load(java.nio.file.Path.of(f))); float mine = c.needs.hunger; double most = 0, sum = 0; int n0 = 0;
            for (Npc n : Folk.folk()) { most = Math.max(most, n.hunger); sum += n.hunger; n0++; } System.out.printf("    (old) you %.2f, %d people %.2f on average, hungriest %.2f, at %s%n", mine, n0, sum / Math.max(1, n0), most, clock());
            t.need("nobody's off the scale", mine >= 0 && mine <= 1 && most <= 1); g.advanceTime(60, "an hour"); float up = c.needs.hunger - mine; System.out.printf("    (old) an hour later you're %.4f hungrier%n", up);
            t.need("you get hungry at the new speed", mine > .95f || Math.abs(up - .03125f) < .004f); int hours = 0, bad = 0; Map<String, Integer> who = new TreeMap<>(); int[] when = new int[48]; System.out.println("    (old) shelves on loading: " + shelves());
            for (int h = 0; h < 48; h++) { g.advanceTime(60, "an hour"); for (Npc n : Folk.folk()) { hours++; if (n.hunger > .9f) { bad++; when[h]++; who.merge(n.name + ", " + n.routine.title + ", worth $" + worth(n) + ", last no: " + c.trade.sulking(n, "diner"), 1, Integer::sum); } } }
            System.out.println("    (old) starving by the hour: " + Arrays.toString(when) + "; who: " + who);
            System.out.printf("    (old) two days on: %d of %d hours starving; %s%n", bad, hours, shelves()); t.need("two days on, they're fed (" + bad + " of " + hours + ")", hours > 0 && bad < hours / 100); t.need("the books balance", c.ledger.reconcile() == null);
            Map<Long, Integer> cup = new TreeMap<>(); for (Npc n : Folk.folk()) cup.put(n.id, c.trade.larder(n)); float now = c.needs.hunger; String had = shelves(); var again = java.nio.file.Path.of("build", "old-hunger-again.json");
            t.need("saved and loaded again", new rpg.SaveSystem(g).save(again) && new rpg.SaveSystem(g).load(again)); Map<Long, Integer> then = new TreeMap<>(); for (Npc n : Folk.folk()) then.put(n.id, c.trade.larder(n));
            t.need("same cupboards, same stomach", cup.equals(then) && Math.abs(now - c.needs.hunger) < .001f); t.need("and nothing new on the shelves the second time", had.equals(shelves()));
        }
    }
    /** Alex: the army's mess. Everything faces its table, every way through it works, and one sitting on film from the door to getting up again. */
    /** The whole dinner hour, both sittings, counted and not drawn. */
    static void messHour() {
        t.section("Alex's mess hour"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); var base = DevCity.place("military"); var nav = g.vox.navigation;
        t.need("there's a mess", base.has("mess")); if (!base.has("mess")) return;
        List<rpg.objects.Furniture> chairs = new ArrayList<>(); for (var f : g.objects.furniture) if (f.name.equals("Mess chair")) chairs.add(f);
        var wrong = dark.world.Placing.wrong(g); wrong.removeIf(w -> !w.startsWith("Mess") && !w.startsWith("Serving")); t.need("16 chairs, all the right way round " + wrong, chairs.size() == 16 && wrong.isEmpty());
        // saved stood where there's a wall now
        Npc walled = c.military.roster().get(40); float[] home = {g.player.x, g.player.y, g.player.z}; int wx = (int) Math.floor(base.point("mess")[0]) - 1, wz = (int) Math.floor(base.point("mess")[2]) - 4; g.teleport(walled, wx + .5f, DevCity.FLOOR, wz + .5f); g.teleport(g.player, wx + .5f, DevCity.FLOOR, wz + 6.5f); var file = java.nio.file.Path.of("build", "mess-wall.json");
        t.need("it saves and loads with two of them in the wall", g.vox.solid(wx, DevCity.FLOOR, wz) && new rpg.SaveSystem(g).save(file) && new rpg.SaveSystem(g).load(file)); t.frames(90); boolean out = true; for (rpg.actor.Actor a : new rpg.actor.Actor[]{g.player, c.military.roster().get(40)}) if (Math.abs(a.x - wx - .5) < .5 && g.vox.solid(wx, DevCity.FLOOR, (int) Math.floor(a.z))) out = false; t.need("neither of them's still in it", out);
        float[] in = base.point("mess"); List<String> cut = new ArrayList<>(); List<String> from = new ArrayList<>(List.of("door", "gather", "gate0", "gate1")); for (int i = 0; i < 9; i++) from.add("patrol" + i); for (int i = 0; i < 12; i++) from.add("yard" + i); for (int i = 0; i < 50; i++) { from.add("post" + i); from.add("bunk" + i); }
        for (String k : from) { float[] p = base.point(k); int px = (int) Math.floor(p[0]), pz = (int) Math.floor(p[2]); if (g.vox.solid(px, DevCity.FLOOR, pz)) { cut.add(k + " is in a wall"); continue; } for (float[] q : new float[][]{in, base.point("door")}) if (Math.hypot(p[0] - q[0], p[2] - q[2]) > 1 && nav.route(p[0], nav.standY(p[0], p[1], p[2]), p[2], q[0], nav.standY(q[0], q[1], q[2]), q[2], d -> true, false, 0, null, g.time) == null) cut.add(k + (q == in ? " to the mess" : " to the gate")); }
        t.need("every bunk, post and gate still gets to the gate and to the mess " + cut, cut.isEmpty());
        // ten in the morning first: a quarter of them are out in the yard, and it used to be eleven men on three spots
        double by = ((10 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by + 1440, "a night of it"); float[] yard = base.point("gather"); t.at(yard[0], yard[1], yard[2], 0); t.frames(60);
        Map<String, Integer> stuck = new TreeMap<>(); int looks = 0; for (double t1 = g.time + 45; g.time < t1; looks++) { t.frames(30); if (g.time < t1 - 20) continue; var men = c.military.roster(); for (Npc n : men) for (Npc o : men) if (n.id < o.id && n.alive && o.alive && Math.abs(n.y - o.y) < 1 && Math.hypot(n.x - o.x, n.z - o.z) < .35) stuck.merge(n.name + " (" + n.routine.doing + ") in " + o.name + " (" + o.routine.doing + ")", 1, Integer::sum); }
        stuck.values().removeIf(v -> v < 8); System.out.println("    (mess) yard at ten, stood in each other for eight looks running: " + stuck); t.need("nobody shares a spot in the yard " + stuck.keySet(), stuck.isEmpty());
        g.advanceTime(((11.9 - g.state.hourOfDay()) % 24 + 24) % 24 * 60, "till dinner"); t.at(in[0], in[1], in[2], 0); t.frames(60);
        Set<Long> sat = new HashSet<>(), up = new HashSet<>(), stood = new HashSet<>(); int most = 0; double t0 = g.time; Map<Long, float[]> was = new HashMap<>(); List<String> jumps = new ArrayList<>(); Map<Integer, Integer> when = new TreeMap<>(); Map<String, Near> who = new TreeMap<>(); Set<String> hands = new TreeSet<>();
        while (g.time - t0 < 215) {
            t.frames(8); int now = 0; var men = c.military.roster(); messLook(who, hands);
            for (Npc n : men) {
                boolean here = messed(n); if (here) { now++; sat.add(n.id); } else if (sat.contains(n.id)) up.add(n.id);
                if ("eating".equals(n.routine.doing) && !here && !gate(n) && !sat.contains(n.id)) stood.add(n.id);
                float[] b4 = was.put(n.id, new float[]{n.x, n.z}); if (b4 != null && Math.hypot(b4[0] - n.x, b4[1] - n.z) > 2.5) jumps.add(String.format("%s %.1f m, %s", n.name, Math.hypot(b4[0] - n.x, b4[1] - n.z), n.routine.doing));
            }
            most = Math.max(most, now); when.merge((int) ((g.state.hourOfDay() - 11.5) * 12), now, Math::max);
        }
        StringBuilder five = new StringBuilder(); for (var e : when.entrySet()) five.append(String.format("%02d:%02d %d, ", 11 + (30 + e.getKey() * 5) / 60, (30 + e.getKey() * 5) % 60, e.getValue()));
        System.out.printf("    (mess) %d sat down, %d got up again, %d at once at most, %d ate stood up; most in the chairs in each five minutes: %s%n    (mess) jumps %s%n    (mess) up with food in hand: %s%n", sat.size(), up.size(), most, stood.size(), five, jumps, hands); int hall = messNear(who, true), yardN = messNear(who, false);
        t.need("nobody jumps across the yard (" + jumps.size() + ")", jumps.isEmpty()); t.need("nobody ate stood up (" + stood.size() + ")", stood.isEmpty()); t.need("most of the army had dinner in there (" + sat.size() + ")", sat.size() >= 25);
        t.need("nobody's inside anybody in the hall, sat or stood (" + hall + ", and " + yardN + " in the yard)", hall == 0); t.need("nobody gets up with food in his hand (" + hands.size() + ")", hands.isEmpty()); t.need("the books balance", c.ledger.reconcile() == null);
    }
    /** On the gate or the fence: they eat where they stand. */
    private static boolean gate(Npc n) { String on = c.military.activity.get(n.id); return "gate".equals(on) || "patrol".equals(on) || "relief".equals(on); }
    private static boolean messed(Npc n) { return n.seated && g.objects.get(n.seatFurniture) instanceof rpg.objects.Furniture f && f.name.equals("Mess chair"); }
    /** Two of them too close: the nearest they got, how near their bodies let them, how many looks it lasted and where. */
    private static final class Near { double cm = 1e9, touch; int looks; String at; boolean hall; }
    /** The engine keeps two men 60 cm apart, middle to middle, a man and a woman 53, two women 45. Brushing past is fine, five centimetres deeper than that and one of them's wearing the other. The hall is what's between its walls, not the road outside. */
    private static void messLook(Map<String, Near> who, Set<String> hands) {
        var men = c.military.roster(); float[] in = DevCity.place("military").point("mess");
        for (Npc n : men) {
            for (Npc o : men) if (n.id < o.id && n.alive && o.alive && Math.abs(n.y - o.y) < 1.5 && Math.hypot(n.x - o.x, n.z - o.z) < .6) {
                boolean hall = messIn(n, in) || messIn(o, in); var x = who.computeIfAbsent((hall ? "hall " : "yard ") + n.id + " " + o.id, k -> new Near()); double d = Math.hypot(n.x - o.x, n.z - o.z) * 100; x.looks++; x.hall = hall;
                if (d < x.cm) { x.cm = d; x.touch = (n.radius + o.radius) * 100; x.at = String.format("%s (%s%s, %.1f m/s) and %s (%s%s, %.1f m/s) at %.1f, %.1f", n.name, n.seated ? "sat, " : "", n.routine.doing, Math.hypot(n.vx, n.vz), o.name, o.seated ? "sat, " : "", o.routine.doing, Math.hypot(o.vx, o.vz), n.x - in[0], n.z - in[2]); }
            }
            if (!n.seated && n.working != null && "eat".equals(n.working.action) && !gate(n)) hands.add(n.name);
        }
    }
    private static boolean messIn(Npc n, float[] in) { return n.x > in[0] - 1.6 && n.x < in[0] + 9.6 && Math.abs(n.z - in[2]) < 6.1; }
    private static int messNear(Map<String, Near> who, boolean hall) {
        int k = 0, deep = 0; for (var x : who.values()) if (x.hall == hall) { k++; if (x.cm < x.touch - 5) deep++; }
        System.out.printf("    (mess) %s: %d pairs under 60 cm, %d of them more than 5 cm into each other's bodies%n", hall ? "in the hall" : "in the yard", k, deep);
        for (var x : who.values()) if (x.hall == hall && (hall || x.cm < x.touch - 5)) System.out.printf("    (mess)   %.0f cm (they touch at %.0f), %d looks: %s%n", x.cm, x.touch, x.looks, x.at);
        return deep;
    }
    /** One man's dinner, on film, forty seconds and out. */
    static void messHall() {
        t.section("Alex's mess hall"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); var base = DevCity.place("military"); t.need("there's a mess", base.has("mess")); if (!base.has("mess")) return;
        g.advanceTime(((11.9 - g.state.hourOfDay()) % 24 + 24) % 24 * 60 + 1440, "till dinner tomorrow, on day one nobody's hungry yet"); float[] in = base.point("mess"); t.at(in[0], in[1], in[2], 0); t.frames(60);
        Npc star = null; double t0 = g.time, on = -1, down = -1, rose = -1; Map<String, Near> who = new TreeMap<>(); Set<String> hands = new TreeSet<>();
        while (star == null ? g.time - t0 < 60 : g.time - on < 40 && (rose < 0 || g.time < rose + 6)) {
            t.frames(star == null ? 15 : 8);
            if (star == null) { for (Npc n : c.military.roster()) if (star == null && n.loaded && "off to the mess".equals(n.routine.doing) && Math.hypot(n.x - in[0], n.z - in[2]) > 5 && CityChecksReel.film("mess", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, List.of(n), List.of())) { star = n; on = g.time; } continue; }
            messLook(who, hands);
            if (down < 0 && star.seated) { down = g.time; t.reel.mark("sits down"); } if (down >= 0 && rose < 0 && !star.seated) { rose = g.time; t.reel.mark("gets up"); }
        }
        t.cut(); g.reviewCam = null; System.out.printf("    (mess) on film %s; up with food in hand %s%n", star == null ? "nobody" : star.name, hands); int hall = messNear(who, true), yardN = messNear(who, false);
        t.need("a whole meal on film", down >= 0 && rose >= 0); t.need("nobody's inside anybody in the hall while it's rolling (" + hall + ", and " + yardN + " in the yard)", hall == 0); t.need("nobody gets up with food in his hand (" + hands.size() + ")", hands.isEmpty());
    }
    /** Alex: the shops from six to ten with everybody really walking there. Skipped time never sees anybody stay in with the telly, so this is where that'd cost somebody a customer. */
    static void shopEvening() { evening(90, 245, 0, 0); }
    /** Same day, same luck, with you half a town away: anybody who's off the map can shop without being seen. */
    static void shopEveningHank() { evening(35, 200, 0, 0); }
    /** Hank, starving, nothing on him, and a customer in the shop. She gets served, the sign goes round, the door's locked, and only then does he go. */
    static void aloneShut() {
        t.section("Alex's gunstore, shut for a bit"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); var tr = c.trade; var p = DevCity.place("gunstore"); float[] till = dark.econ.Trade.till("gunstore"), door = p.point("door");
        g.advanceTime(((14.2 - g.state.hourOfDay()) % 24 + 24) % 24 * 60, "the night before, till ten past two"); Npc hank = (Npc) g.actor(dark.ai.Residents.id("gunClerk")), her = null; t.at(door[0] + 5, door[1], door[2] + 5, 0); t.frames(600);
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.routine != null && n.routine.visitor != null && !p.inside(n.x, n.z)) { her = n; break; }
        t.need("Hank's in, and there's a customer to send", p.inside(hank.x, hank.z) && her != null); if (her == null) return;
        g.teleport(her, till[0], till[1], till[2]); tr.stock(hank, -tr.larder(hank)); hank.hunger = .6f; hank.routine.mealAsk = 0; t.frames(2);
        var front = dark.world.CityFixtures.DOORS.entrySet().stream().filter(e -> e.getKey().startsWith("gunstore/") && e.getValue().fascia != null).map(Map.Entry::getValue).findFirst().orElse(null); String was = front == null ? null : front.fascia.hours();
        double t0 = g.time, sign = -1, clear = -1, out = -1, back = -1, naked = 0; boolean locked = false, early = false, served = false;
        while (g.time - t0 < 200 && back < 0) {
            t.frames(5); boolean in = p.inside(hank.x, hank.z), hers = p.inside(her.x, her.z);
            if (sign < 0 && front != null && "BACK SOON".equals(front.fascia.hours())) { sign = g.time; System.out.println("    (alone) " + g.state.clockText() + " sign's round, customer in " + hers); if (hers) { served = !"SHUT".equals(String.valueOf(tr.sell(her, "gunstore", "nothing", 1))); } }
            if (clear < 0 && !hers) clear = g.time; if (g.time - t0 > 15 && hers) g.teleport(her, door[0] + 9, door[1], door[2] + 9);   // she's seen enough
            if (out < 0 && !in) { out = g.time; early = clear < 0; System.out.println("    (alone) " + g.state.clockText() + " he's out: " + hank.lastOutcome); }
            if (!in && tr.open("gunstore")) naked += 5 / 60.0; if (out > 0 && front != null && front.locked) locked = true;
            if (out > 0 && in) { back = g.time; t.frames(30); System.out.printf("    (alone) %s he's back after %.0f s, hunger %.2f, open %b, locked %b, sign %s%n", g.state.clockText(), back - out, hank.hunger, tr.open("gunstore"), front != null && front.locked, front == null ? "-" : front.fascia.hours()); }
        }
        t.need("the sign went round before he left", sign > 0 && (out < 0 || sign < out)); t.need("whoever was in there still got served", served); t.need("he only left once she'd gone", out > 0 && !early);
        t.need("the door was locked behind him", locked); t.need(String.format("never open with nobody in it (%.1f s)", naked), naked < .2); t.need("he ate and came back", back > 0 && hank.hunger < .5f);
        t.need("open again, unlocked, the hours back on the sign", tr.open("gunstore") && front != null && !front.locked && java.util.Objects.equals(was, front.fascia.hours()));
    }
    static void shopEveningFar() { evening(90, 245, 0, 1); }
    /** And the same two hours skipped. Whatever the three of them don't agree on is a lie in the monthly figures. */
    static void shopEveningSkipped() { evening(90, 245, 0, 2); }
    /** Till the last shop's shut, so somebody still on his way at quarter past seven doesn't count as lost. */
    static void shopEveningShut() { evening(262, 780, 0, 0); }
    static void shopEveningShutSkipped() { evening(262, 780, 0, 2); }
    /** One person's trip to one shop: when he meant to go, if he went, how near he got and what came of it. */
    private static final class Trip {
        final Npc n; final String shop; final double at; double due = -1, seen = -1, set = -1, near = 1e9; boolean done; final Map<String, Integer> instead = new TreeMap<>();
        Trip(Npc n, String shop, double at) { this.n = n; this.shop = shop; this.at = at; }
        void look(double h, float[] till, Map<Long, Double> now) {
            if (done) return; if (now.getOrDefault(n.id, 1d) < 0) { done = true; return; }
            if (h < at) return; if (due < 0) due = h; if (n.loaded) { if (seen < 0) seen = h; near = Math.min(near, Math.hypot(n.x - till[0], n.z - till[2])); }
            String d = n.routine == null ? "no routine" : n.routine.doing; boolean going = Set.of("round the shops", "off out for dinner", "getting the shopping in").contains(d); if (n.loaded && going && set < 0) set = h;
            if (!(n.loaded && going)) instead.merge(n.loaded ? d + ", " + n.goal : "off the map", 1, Integer::sum);
        }
        String end(long bought, String no) { return bought > 0 ? "bought" : done ? no == null ? "gave up or never got there" : "came away with nothing" : due < 0 ? "not time yet" : seen < 0 ? "off the map all along" : set < 0 ? "in town, never set off" : "set off, never got there"; }
    }
    /** The same till ten, to see what the telly costs the shops. Give it CITY_BUDGET=560. Nobody with a telly at home, no evening. */
    static void tellyEvening() { evening(255, 500, 5, 0); }
    private static void evening(int minutes, int secs, int least, int mode) {
        t.section("Alex's shops, a live evening"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); var tr = c.trade;
        List<String> sets = new ArrayList<>(); for (Npc n : locals()) { var p = n.alive && Float.isFinite(n.homeX) ? DevCity.placeAt(n.homeX, n.homeZ) : null; if (p != null) for (var f : g.objects.furniture) if (f.interior == rpg.render.InteriorModel.TV && f.exists() && Math.abs(f.floor - n.homeY) < 1 && p.inside(f.x, f.z)) { sets.add(n.name + " in " + p.id); break; } }
        System.out.println("    (evening) got a telly at home: " + sets.size() + " " + sets); if (least > 0) { t.need("at least " + least + " people with a telly to stay in for (" + sets.size() + ")", sets.size() >= least); if (sets.size() < least) return; }
        g.advanceTime(((17.75 - g.state.hourOfDay()) % 24 + 24) % 24 * 60 + 1440, "till quarter to six tomorrow, a normal day"); float[] at = DevCity.place("clothing").point("door"), me = mode == 1 ? DevCity.place("military").point("gather") : at; t.at(me[0], me[1], me[2], 0); t.frames(900);
        tr.diary = new ArrayList<>(); tr.sales.clear(); tr.refusals.clear(); Set<Long> in = new HashSet<>(); Map<Integer, Integer> telly = new TreeMap<>(); double from = g.state.minutes, end = from + minutes, bare = 0; List<Trip> trips = new ArrayList<>(); String[] all6 = {"clothing", "store", "diner", "restaurant", "jeweler", "gunstore"}; int called = c.population.calledIn; c.population.cant.clear(); double census = 0; int noes = 0; Map<String, String> last = new TreeMap<>(); for (String shop : all6) { tr.meaning(shop).forEach((k, v) -> { if (v >= 0 && g.actor(k) instanceof Npc n) trips.add(new Trip(n, shop, v)); }); System.out.printf("    (trip) %s is %.0f m from you%n", shop, Math.hypot(dark.econ.Trade.till(shop)[0] - me[0], dark.econ.Trade.till(shop)[2] - me[2])); } List<String> away = new ArrayList<>(); long real = System.nanoTime();
        if (mode == 2) { g.advanceTime(minutes, "the same evening, skipped"); for (String shop : all6) { var now = tr.meaning(shop); for (Trip x : trips) if (x.shop.equals(shop)) { x.done = now.getOrDefault(x.n.id, 1d) < 0; if (g.state.hourOfDay() >= x.at) x.due = x.at; } } }
        while (g.state.minutes < end && (System.nanoTime() - real) / 1e9 < secs) {
            double b4 = g.state.minutes; t.frames(30); int now = 0;
            for (Npc n : locals()) { String d = n.routine.doing; if (n.alive && d != null && !d.isEmpty() && (d + " at home").equals(n.lastOutcome)) { now++; in.add(n.id); } }
            telly.merge((int) ((g.state.minutes - from) / 30), now, Math::max);
            if (g.state.minutes >= census) { census = g.state.minutes + 15; int come = 0, there = 0, near = 0; for (var v : c.population.visitors.values()) if (v.active) come++; for (Npc n : g.npcs) if (n.loaded && n.alive) { there++; if (Math.hypot(n.x - at[0], n.z - at[2]) < 60) near++; } System.out.printf("    (town) %s: %d on the map, %d of them come-and-go locals and visitors, limit %d; %d within 60 m of the clothing store; called in %d, couldn't come %s%n", g.state.clockText(), there, come, dark.ai.Population.CEILING, near, c.population.calledIn - called, c.population.cant); }
            // who's meant to be behind each counter, every time that changes, and again whenever a customer finds nobody
            for (String shop : all6) { String s = ""; for (Npc n : g.npcs) if (n.alive && n.routine != null && n.routine.onShift(g.state.hourOfDay()) && (dark.econ.Trade.worksAt(n, shop) || c.stores.get(shop) != null && c.stores.get(shop).clerk == n.id)) { var p = DevCity.place(shop); s += String.format("%s %s, \"%s\", goal %s; ", n.name, p.inside(n.x, n.z) ? "in" : "OUT", n.routine.doing, n.goal); if (!p.inside(n.x, n.z) && !last.getOrDefault(shop + n.id, "").equals("out")) System.out.printf("    (clerk) %s %s walked out of the %s: \"%s\", hunger %.2f, duty %s%n", g.state.clockText(), n.name, shop, n.lastOutcome, n.hunger, n.duty == null ? "none" : n.duty.why); last.put(shop + n.id, p.inside(n.x, n.z) ? "in" : "out"); } last.put(shop, s); }
            for (; noes < tr.refusals.size(); noes++) { var r = tr.refusals.get(noes); if (r.why() == dark.econ.Trade.No.NOBODY) System.out.printf("    (clerk) %s: %s found nobody at the %s. On shift: %s%n", g.state.clockText(), g.nameOf(r.who()), r.shop(), last.getOrDefault(r.shop(), "-").isEmpty() ? "nobody at all" : last.get(r.shop())); }
            for (String shop : all6) { var on = tr.meaning(shop); float[] till = dark.econ.Trade.till(shop); for (Trip x : trips) if (x.shop.equals(shop)) x.look(g.state.hourOfDay(), till, on); }
            double h = g.state.hourOfDay(); boolean man = false; for (Npc n : g.npcs) if (n.alive && n.routine != null && "clothing".equals(n.routine.employer) && n.routine.onShift(h) && DevCity.place("clothing").inside(n.x, n.z)) man = true;
            if (h >= 18 && h < 20 && !man) { bare += g.state.minutes - b4; if (away.isEmpty() || bare > away.size() * 5) for (Npc n : g.npcs) if (n.alive && n.routine != null && "clothing".equals(n.routine.employer)) away.add(String.format("%s %s: on shift %b, \"%s\" (%s), goal %s, %.0f m from the shop, hunger %.2f", g.state.clockText(), n.name, n.routine.onShift(h), n.lastOutcome, n.routine.doing, n.goal, Math.hypot(n.x - at[0], n.z - at[2]), n.hunger)); }
        }
        System.out.printf("    (evening) %.0f min of it, %.0f s real; stay-in number %.1f; %d people stayed in, most at once by the half hour %s%n", g.state.minutes - from, (System.nanoTime() - real) / 1e9, rpg.Tuning.f("ai.eveningsIn", -1), in.size(), telly);
        for (String x : away) System.out.println("    (evening)   nobody serving " + x);
        System.out.println("    (trip) called in off the map: " + (c.population.calledIn - called));
        for (String shop : all6) {
            Map<String, Integer> ends = new TreeMap<>(); int k = 0;
            for (Trip x : trips) if (x.shop.equals(shop)) {
                k++; long got = 0; for (var y : tr.sales) if (y.who() == x.n.id && y.shop().equals(shop)) got += y.qty(); String no = null; for (var y : tr.refusals) if (y.who() == x.n.id && y.shop().equals(shop)) no = y.why().toString();
                String how = x.end(got, no); ends.merge(how, 1, Integer::sum);
                if (shop.equals("clothing") || mode != 2 && !how.equals("bought") && !how.equals("not time yet")) { var top = x.instead.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null); System.out.printf("    (trip)   %s: %s (%s) meant to go at %.1f, on the map from %.1f, set off %.1f, got within %.0f m, refused %s, mostly %s, now \"%s\": %s%n", shop, x.n.name, x.n.routine == null ? "-" : x.n.routine.title, x.at, x.seen, x.set, x.near > 1e8 ? -1 : x.near, no, top == null ? "-" : top.getKey(), x.n.lastOutcome, how); }
            }
            System.out.println("    (trip) " + shop + ": " + k + " meant to go from here on, " + ends);
        }
        for (String shop : all6) {
            int[] n = new int[9], no = new int[9]; long money = 0; Set<Long> who = new HashSet<>(); int home = 0; Map<String, Integer> why = new TreeMap<>();
            for (var x : tr.sales) if (x.shop().equals(shop)) { n[Math.clamp((int) ((x.minute() - from) / 30), 0, 8)] += x.qty(); money += x.money(); who.add(x.who()); }
            for (var x : tr.refusals) if (x.shop().equals(shop)) { no[Math.clamp((int) ((x.minute() - from) / 30), 0, 8)]++; why.merge(x.why().toString(), 1, Integer::sum); }
            for (long id : who) if (in.contains(id)) home++;
            System.out.printf("    (evening) %s: %d sold, $%d, %d customers (%d of them stayed in at some point); by the half hour %s, refused %s %s%n", shop, Arrays.stream(n).sum(), money, who.size(), home, Arrays.toString(n), Arrays.toString(no), why);
        }
        int bad = 0, all = 0; for (Npc n : Folk.folk()) { all++; if (n.hunger > .9f) bad++; } System.out.printf("    (evening) starving at the end: %d of %d; clothing store open with nobody serving for %.0f min between 18 and 20%n", bad, all, bare);
        boolean sold = !tr.sales.isEmpty(); tr.diary = null; if (least > 0) t.need("and they did stay in (" + in.size() + ")", in.size() >= least); t.need("all of it, till " + g.state.clockText(), g.state.minutes >= end - 2); t.need("somebody bought something", sold); t.need("nobody's starving (" + bad + ")", bad == 0); t.need("somebody serving in the clothing store till eight (" + Math.round(bare) + " min without)", bare < 10); t.need("the books balance", c.ledger.reconcile() == null);
    }
    /** Who's on the gate and the fence at that hour, awake and really stood there. Every five minutes, off to bed and back. */
    static void gateNight() { guard("the night", 22.5, 150); guard("an afternoon", 14, 30); }
    /** The night shift going home. */
    static void gateMorning() { guard("the morning", 5.5, 110); }
    /** Whoever's got the gate, properly hungry. Does he stand there, or go and buy lunch? */
    static void gateHungry() { famished = true; try { guard("lunch", 14, 30); } finally { famished = false; } }
    private static boolean famished;
    /** The evening change on film, the way you'd see it stood at the gate: the new man walks up, the old one goes. Thirty seconds. */
    static void gateFilm() {
        t.section("Alex's change of guard"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); var base = DevCity.place("military"); float[] a = base.point("gate0"), b = base.point("gate1");
        g.advanceTime(((17.1 - g.state.hourOfDay()) % 24 + 24) % 24 * 60, "till just before the change"); t.at(a[0] + 9, a[1], a[2] + 1, 0); t.frames(60);
        Npc old = null, fresh = null; double t0 = g.time, on = -1, came = -1, went = -1;
        while (on < 0 ? g.time - t0 < 90 : g.time - on < 30 && (went < 0 || g.time < went + 6)) {
            t.frames(8);
            if (on < 0) {
                for (Npc n : c.military.roster()) if (n.loaded && "relief".equals(c.military.activity.get(n.id)) && Math.min(Math.hypot(n.x - a[0], n.z - a[2]), Math.hypot(n.x - b[0], n.z - b[2])) < 12) { float[] p = Math.hypot(n.x - a[0], n.z - a[2]) < Math.hypot(n.x - b[0], n.z - b[2]) ? a : b;
                    Npc h = null; for (Npc o : c.military.roster()) if ("gate".equals(c.military.activity.get(o.id)) && Math.hypot(o.x - p[0], o.z - p[2]) < 2.5) h = o; if (h == null) continue;
                    if (CityChecksReel.film("guard", astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, List.of(h, n), List.of())) { old = h; fresh = n; on = g.time; } break; }
                continue;
            }
            if (came < 0 && "gate".equals(c.military.activity.get(fresh.id))) { came = g.time; t.reel.mark("he's got the gate"); }
            if (came >= 0 && went < 0 && Math.min(Math.hypot(old.x - a[0], old.z - a[2]), Math.hypot(old.x - b[0], old.z - b[2])) > 6) { went = g.time; t.reel.mark("the old one's off"); }
        }
        t.cut(); g.reviewCam = null; System.out.printf("    (gate) on film: %s for %s, took over after %.1f s, the old one gone after %.1f s%n", fresh == null ? "nobody" : fresh.name, old == null ? "nobody" : old.name, came < 0 ? -1 : came - on, went < 0 ? -1 : went - on);
        t.need("a change of guard on film", came >= 0 && went >= came);
    }
    private static void guard(String name, double from, int minutes) {
        t.section("Alex's gate, " + name); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); var base = DevCity.place("military"); float[] in = base.point("gather"), a = base.point("gate0"), b = base.point("gate1");
        g.advanceTime(((from - .5 - g.state.hourOfDay()) % 24 + 24) % 24 * 60, "till " + name); t.at(in[0], in[1], in[2], 0); t.frames(1800);   // half an hour for them to get where they're going
        if (famished) for (Npc n : c.military.roster()) if ("gate".equals(c.military.activity.get(n.id))) { n.hunger = .6f; System.out.println("    (post) " + g.state.clockText() + " made hungry on the gate: " + n.name); }
        int bare = 0, fenceless = 0, looks = 0, least = 99; Map<Npc, String> post = new HashMap<>(); List<String> walked = new ArrayList<>(); Map<Long, String> early = new HashMap<>(); double end = g.state.minutes + minutes, next = g.state.minutes, gap = 0, worst = 0, last = g.state.minutes; List<String> empty = new ArrayList<>();
        while (g.state.minutes < end) {
            t.frames(15); var men = c.military.roster();
            // the diner's first shift while we're up anyway: when they set off, from where, and when they're in. It opens at seven
            for (Npc n : g.npcs) if (n.alive && n.routine != null && dark.econ.Trade.worksAt(n, "diner")) { String s = DevCity.place("diner").inside(n.x, n.z) ? "in" : n.routine.onShift(g.state.hourOfDay()) ? "on his way" : "not due"; if (!s.equals(early.put(n.id, s))) System.out.printf("    (early) %s %s: %s, %.0f m from home, %.0f m from his post, walk reckoned %.2f h, \"%s\"%n", g.state.clockText(), n.name, s, Math.hypot(n.x - n.homeX, n.z - n.homeZ), Math.hypot(n.x - n.routine.postX, n.z - n.routine.postZ), n.routine.walk, n.lastOutcome); } List<String> gate = new ArrayList<>(), fence = new ArrayList<>(), asleep = new ArrayList<>(); int on = 0;
            for (Npc n : men) {
                String act = c.military.activity.get(n.id), had = post.get(n); boolean gone = !n.alive || !base.inside(n.x, n.z) || Math.min(Math.hypot(n.x - a[0], n.z - a[2]), Math.hypot(n.x - b[0], n.z - b[2])) > 3;
                // stood at the gate and now he isn't: say why, relieved or not
                if ("gate".equals(had) && (!"gate".equals(act) || gone)) { String s = String.format("%s %s #%d left the gate: %s, now %s, goal %s, \"%s\", %.1f, %.1f off it, hunger %.2f, duty %s, fighting %d, afraid of %d, on the floor %b", g.state.clockText(), n.name, men.indexOf(n), "gate".equals(act) ? "NOT RELIEVED" : "relieved", act, n.goal, n.lastOutcome, n.x - a[0], n.z - a[2], n.hunger, n.duty == null ? "none" : n.duty.kind, n.fightTarget, n.fearOf, n.ragdoll != 0); System.out.println("    (post) " + s); if ("gate".equals(act)) walked.add(s); }
                if ("gate".equals(act) && !gone) post.put(n, act); else post.remove(n);
                if (!n.alive) continue; boolean home = base.inside(n.x, n.z); if (home) on++; if (!n.loaded || !home) continue;
                double d = Math.min(Math.hypot(n.x - a[0], n.z - a[2]), Math.hypot(n.x - b[0], n.z - b[2])); String who = n.name + " #" + men.indexOf(n);
                if (n.goal == rpg.ai.Brain.Goal.SLEEP) { if (men.indexOf(n) >= 18 && men.indexOf(n) < 24) asleep.add(who); continue; }
                if (d < 2.5) gate.add(who); else if ("patrol".equals(c.military.activity.get(n.id)) && Math.hypot(n.x - n.homeX, n.z - n.homeZ) > 2.5) fence.add(who);
            }
            double now = g.state.minutes; if (gate.isEmpty()) { gap += now - last; worst = Math.max(worst, gap); } else gap = 0; last = now; least = Math.min(least, on);
            if (now < next) continue; next = now + 5; looks++; if (gate.isEmpty()) { bare++; empty.add(g.state.clockText()); } if (fence.isEmpty()) fenceless++;
            System.out.println("    (gate) " + g.state.clockText() + " gate " + gate + ", fence " + fence + (asleep.isEmpty() ? "" : ", old guard asleep " + asleep) + ", on the base " + on); if (famished) for (Npc n : men) if ("gate".equals(c.military.activity.get(n.id))) System.out.printf("    (post)   %s hunger %.2f, \"%s\"%n", n.name, n.hunger, n.lastOutcome);
        }
        System.out.printf("    (gate) %s: gate empty %d of %d looks, %.0f minutes at a stretch at worst; fence empty %d; fewest on the base %d%n", name, bare, looks, worst, fenceless, least);
        t.need("there's always somebody awake on the gate, " + name + " " + empty, bare == 0 && worst < 1); t.need("nobody walks off the gate before he's relieved (" + walked.size() + ")", walked.isEmpty()); t.need("and somebody on the fence (" + fenceless + " looks without)", fenceless == 0); t.need("never fewer than forty on the base (" + least + ")", least >= 40);
    }
    /** One person under the microscope. */
    private static final class Watch {
        final Npc n; final float sx, sz; double start = -1, dueAt; int aim = -1; double best, path, still, stillMax, idle; float lx, lz; final int nudges; final double hunger, cash; boolean arrived, moved, sat, talked; int turns; final Map<String, Integer> flips = new TreeMap<>(); Object goal; double arrivedAt = -1; final Set<String> did = new LinkedHashSet<>();
        Watch(Npc n, double d) { this.n = n; sx = lx = n.x; sz = lz = n.z; best = d; nudges = n.nudges; hunger = n.hunger; cash = worth(n); }
    }
    private static float[] want(Npc n) {
        Routine r = n.routine; double h = g.state.hourOfDay();
        return r.bedtime(h) ? new float[]{n.homeX, n.homeY, n.homeZ, 0} : r.onShift(h) ? new float[]{r.postX, r.postY, r.postZ, 1} : null;
    }
    private static double off(Npc n, float[] w) { if (w != null && w[3] == 1 && DevCity.placeOrNull(n.routine.postPlace) != null && DevCity.place(n.routine.postPlace).inside(n.x, n.z)) return 0; return w == null ? 0 : Math.hypot(n.x - w[0], n.z - w[2]) + (Math.abs(n.y - w[1]) > 2.5 ? 6 : 0); }
    /** Everybody put where they belong at {@code from}, then left the hell alone for {@code secs} of play. */
    private static List<Watch> live(String name, double from, double secs) {
        t.section(name + ": WATCHED LIVE, full 3D, from " + String.format("%02d:%02d", (int) from, (int) (from % 1 * 60)));
        CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); t.frames(30);
        double by = ((from - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); t.frames(5);
        PAGE.clear(); List<Watch> l = new ArrayList<>();
        for (Npc n : locals()) if (n.alive && !g.law.inCustody(n) && !c.military.enlisted(n.id) && n.routine.home != null) l.add(new Watch(n, off(n, want(n))));
        long real = System.nanoTime(); double t0 = g.time;
        int shots = 0; Map<Long, Long> foes = new HashMap<>(); Map<String, Integer> fights = new TreeMap<>();
        while (g.time - t0 < secs && (System.nanoTime() - real) / 1e9 < 62) {
            t.frames(30);
            tail(l, g.time - t0); diary(l);
            for (Npc n : g.npcs) { long was = foes.getOrDefault(n.id, 0L); if (n.alive && n.fightTarget != 0 && n.fightTarget != was) fights.merge(n.name + " on " + g.nameOf(n.fightTarget) + " (" + (c.factionOps.live != null && (c.factionOps.live.crew.contains(n.id) || c.factionOps.live.opponents.contains(n.id)) ? "turf" : n.provokedBy == n.fightTarget ? "provoked" : n.cs.lastAttacker == n.fightTarget ? "hit back" : n.watch() ? "police" : String.valueOf(n.goalReason)) + ")", 1, Integer::sum); foes.put(n.id, n.fightTarget); }
            if (g.time - t0 > secs * (.25 + shots * .3) && shots < 3) picture(name, ++shots);
            for (Watch w : l) {
                Npc n = w.n; double step = Math.hypot(n.x - w.lx, n.z - w.lz); w.path += step; w.lx = n.x; w.lz = n.z; float[] to = want(n);
                if (Math.hypot(n.x - w.sx, n.z - w.sz) > 4) w.moved = true; if (n.seatFurniture != 0) w.sat = true; if (n.socialPartner != 0 || n.routine.doing != null && n.routine.doing.startsWith("talking with")) w.talked = true;
                if (n.routine.doing != null && !n.routine.doing.isEmpty()) w.did.add(n.routine.doing);
                if (w.goal != null && w.goal != n.goal) { w.turns++; w.flips.merge(w.goal + ">" + n.goal, 1, Integer::sum); } w.goal = n.goal;
                double d = off(n, to); if (to != null && w.aim != (int) to[3]) { w.aim = (int) to[3]; w.start = d; w.dueAt = g.time - t0; w.path = 0; w.stillMax = w.still = 0; w.arrivedAt = -1; w.arrived = false; }
                w.best = Math.min(w.best, d);
                if (to != null && d < 10) { if (!w.arrived) { w.arrived = true; w.arrivedAt = g.time - t0; } w.still = 0; continue; }
                w.arrived = false;
                boolean busy = n.seatFurniture != 0 || n.socialPartner != 0 || n.duty != null || n.fightTarget != 0 || n.fearOf != 0;
                if (to != null && step < .15 && !busy) { w.still += .5; w.stillMax = Math.max(w.stillMax, w.still); } else w.still = 0;
            }
        }
        System.out.printf("    (month) %s: watched %d people for %.0f s of play, to %02d:%02d (%.0f s real)%n", name, l.size(), g.time - t0, (int) g.state.hourOfDay(), (int) (g.state.hourOfDay() % 1 * 60), (System.nanoTime() - real) / 1e9);
        List<Watch> worst = new ArrayList<>(l); worst.sort(Comparator.comparingInt(w -> -w.turns)); double hours = Math.max(.1, (g.time - t0) * .8 / 60); int all = 0; for (Watch w : l) all += w.turns;
        System.out.printf("    (month) %s: fights picked: " + fights.toString().replace("%", "%%") + "%n    (month) %s: people change their minds %.1f times a game hour%n", name, name, all / hours / l.size());
        for (Watch w : worst.subList(0, 6)) System.out.printf("    (month)   changeable: %s, %.1f an hour %s%n", w.n.name, w.turns / hours, w.flips);
        return l;
    }
    /** Six nobodies and what they did with themselves, line by line. Read it like you'd have to believe it. */
    private static final Map<Long, String[]> PAGE = new LinkedHashMap<>();
    private static void diary(List<Watch> l) {
        if (PAGE.isEmpty()) for (Watch w : l) {
            var role = c.roles.role(w.n.id); boolean plain = !w.n.watch() && !role.syndicate() && role != dark.role.Roles.Role.INDEPENDENT_CRIMINAL && w.n.loaded;
            if (plain && PAGE.size() < 6 && g.roll(w.n.id, 5150) < .55) PAGE.put(w.n.id, new String[]{"", ""});
        }
        for (Watch w : l) {
            String[] p = PAGE.get(w.n.id); if (p == null) continue; Npc n = w.n;
            Npc with = n.socialPartner != 0 && g.actor(n.socialPartner) instanceof Npc o ? o : null; String words = n.speech == null ? "" : String.valueOf(n.speech);
            String now = n.goal + " | " + n.routine.doing + " | " + n.lastOutcome + (n.seatFurniture != 0 ? " | sat" : "") + (with != null ? " | with " + with.name + (with.distTo(n) > 4 ? " (who's " + Math.round(with.distTo(n)) + " m away)" : "") : "");
            boolean said = !words.isEmpty() && !words.equals(p[1]); p[1] = words;
            if (now.equals(p[0]) && !said) continue; p[0] = now;
            System.out.printf("    (diary) %s %s (%s) at %.0f,%.0f hungry %.2f: %s%s%n", g.state.clockText(), n.name, n.routine.title, n.x, n.z, n.hunger, now, said ? " | says \"" + words + "\"" : "");
        }
    }
    private static final Set<String> TAILED = Set.of("Gus Ferreira", "Hank Doyle", "Joey Marino");
    private static final Map<Long, String> LAST = new HashMap<>();
    /** Three of them followed down the street with a notebook, once a second, and every time they change their mind. */
    private static void tail(List<Watch> l, double at) {
        for (Watch w : l) {
            Npc n = w.n; if (!TAILED.contains(n.name) || w.start < 10 || w.arrived) continue;
            String aim = String.format("%s to %.0f,%.0f%s legs %s of %s next %.0f,%.0f", n.goal, n.gx, n.gz, n.hasGoalPos ? "" : " (none)", n.legAt, n.legs == null ? "-" : n.legs.length, n.legsX, n.legsZ);
            boolean turned = !aim.equals(LAST.put(n.id, aim));
            if (turned || (int) (at * 2) % 2 == 0) System.out.printf("    (tail) %5.1f %s at %.1f,%.1f,%.1f post %.0f,%.0f left %.0f walked %.0f speed %.1f %s| %s | %s%n", at, n.name.split(" ")[0], n.x, n.y, n.z, n.routine.postX, n.routine.postZ, off(n, want(n)), w.path, Math.hypot(n.vx, n.vz), turned ? "NEW " : "", aim, n.lastOutcome);
        }
    }
    /** Wherever there's most going on. */
    private static void picture(String name, int k) {
        Npc at = null; int best = -1;
        for (Npc n : g.npcs) { if (!n.alive || !n.loaded) continue; boolean roof = false; for (int q = 2; q < 8; q++) roof |= g.vox.solid((int) Math.floor(n.x), (int) Math.floor(n.y + .1f) + q, (int) Math.floor(n.z)); if (roof) continue; int c0 = 0; for (Npc o : g.npcs) if (o.alive && o.loaded && Math.abs(o.y - n.y) < 2 && Math.hypot(o.x - n.x, o.z - n.z) < 9) c0++; if (c0 > best) { best = c0; at = n; } }
        if (at == null) return;
        // the town's only drawn round the player, so he comes too, and stands behind the camera
        float[] cam = null; double far = -1;
        for (int q = 0; q < 16; q++) {
            double an = q * Math.PI / 8; float cx = at.x + (float) Math.cos(an) * 7.5f, cz = at.z + (float) Math.sin(an) * 7.5f;
            if (g.vox.solid((int) Math.floor(cx), (int) Math.floor(at.y + 2.6f), (int) Math.floor(cz)) || !g.vox.sight(cx, at.y + 2.6f, cz, at.x, at.y + 1.4f, at.z)) continue;
            double open = 0; for (Npc o : g.npcs) if (o.alive && o.loaded && o.distTo(at) < 9 && g.vox.sight(cx, at.y + 2.6f, cz, o.x, o.y + 1.4f, o.z)) open++;
            if (open > far) { far = open; cam = new float[]{cx, at.y + 2.6f, cz}; }
        }
        if (cam == null) return;
        float bx = cam[0] + (cam[0] - at.x) * .4f, bz = cam[2] + (cam[2] - at.z) * .4f;
        t.at(bx, at.y, bz, 0);
        g.reviewCam = new float[]{cam[0], cam[1], cam[2], at.x, at.y + 1.1f, at.z}; t.shot("life-" + name.toLowerCase().replace(' ', '-').replace(",", "") + "-" + k); g.reviewCam = null;
    }
    /** Who got there, who's still walking, and who's stood at a wall like a prat. */
    private static void verdict(List<Watch> l, String what, double secs) {
        // the late crowd are still in their pits of a morning. that's not a commute
        int bed = 0; for (Watch w : l) { float[] to = want(w.n); if (to != null && to[3] == 0 && w.start < 10 && off(w.n, to) < 10) bed++; }
        System.out.printf("    (month) %s: %d are in bed and meant to be%n", what, bed);
        List<String> lazy = new ArrayList<>(); List<Double> took = new ArrayList<>(); int beat = 0, due = 0, there = 0, coming = 0, nudged = 0, already = 0; List<String> stuck = new ArrayList<>(), circles = new ArrayList<>(), late = new ArrayList<>();
        for (Watch w : l) {
            Npc n = w.n; float[] to = want(n); if (to == null || !n.alive || w.start < 0) continue;
            if (to[3] == 1 && n.routine.schedule == Routine.Schedule.PATROL) { beat++; if (w.path < 40) lazy.add(n.name); continue; }
            if (to[3] == 0 && w.start < 10 && what.equals("to work")) continue;
            due++; if (w.arrivedAt >= 0 && w.start >= 10) took.add(w.arrivedAt - w.dueAt); double d = off(n, to); if (n.nudges > w.nudges) nudged++;
            if (w.arrived || d < 10) { there++; if (w.start < 10) already++; continue; }
            String why = String.format("%s (%s, %.0f m off, walked %.0f, still %.0f s, %s)", n.name, n.routine.title, d, w.path, w.stillMax, n.lastOutcome);
            if (w.stillMax > 20) stuck.add(why); else if (w.path > 60 && w.start - d < w.path * .15) circles.add(why); else if (w.start - d > 8) coming++; else late.add(why);
        }
        System.out.printf("    (month) %s: %d due, %d there (%d never left), %d on the way and gaining, %d stuck, %d going round in circles, %d not getting anywhere, %d nudged past something%n", what, due, there, already, coming, stuck.size(), circles.size(), late.size(), nudged);
        for (var x : List.of(stuck, circles, late)) for (String s : x.subList(0, Math.min(12, x.size()))) System.out.println("    (month)   " + (x == stuck ? "stuck: " : x == circles ? "circles: " : "nowhere: ") + s);
        took.sort(null); System.out.printf("    (month) %s: %d walked it and got there, middle %.0f s, slowest %.0f s; %d on patrol, %d of them not walking it%n", what, took.size(), took.isEmpty() ? 0 : took.get(took.size() / 2), took.isEmpty() ? 0 : took.get(took.size() - 1), beat, lazy.size());
        t.need(what + ": they get there or they're well on the way (" + (there + coming) + " of " + due + ")", due > 0 && there + coming >= due * .95);
        t.need(what + ": hardly anybody's stuck " + first(stuck), stuck.size() <= Math.max(1, due / 50)); t.need(what + ": nobody walks in circles " + first(circles), circles.size() <= Math.max(1, due / 50));
    }
    static void liveMorning() { verdict(live("Morning commute", 6.3, 150), "to work", 150); }
    /** The eight and nine o'clock lot. */
    static void liveNine() { verdict(live("Nine o'clock start", 7.9, 150), "to work", 150); }
    static void liveNight() { verdict(live("Bedtime", 21.8, 150), "to bed", 150); }
    static void liveLunch() { free(live("Lunch", 11.9, 120), "lunch"); }
    static void liveEvening() { free(live("Evening", 18.8, 120), "evening"); }
    private static void free(List<Watch> l, String what) {
        int ate = 0, sat = 0, talked = 0, nothing = 0, off = 0; List<String> dull = new ArrayList<>(); Map<String, Integer> did = new TreeMap<>();
        for (Watch w : l) {
            if (w.n.hunger < w.hunger - .1) ate++; if (w.sat) sat++; if (w.talked) talked++;
            for (String s : w.did) did.merge(s, 1, Integer::sum);
            if (want(w.n) != null) continue;
            off++; if (!w.moved && !w.sat && !w.talked && w.did.size() < 2) { nothing++; dull.add(w.n.name + " (" + w.n.routine.title + ", " + w.n.lastOutcome + ")"); }
        }
        System.out.printf("    (month) %s: %d ate, %d sat down, %d talked to somebody, %d off the clock, %d of those did bugger all%n", what, ate, sat, talked, off, nothing);
        System.out.println("    (month) what they were at: " + did); if (!dull.isEmpty()) System.out.println("    (month) idle: " + dull.subList(0, Math.min(12, dull.size())));
        t.need(what + ": people find something to do " + first(dull), nothing <= Math.max(2, off / 10)); t.need(what + ": some of them eat (" + ate + ")", ate >= 5); t.need(what + ": some of them talk (" + talked + ")", talked >= 5);
        t.need(what + ": there's variety in it (" + did.size() + " things)", did.size() >= 8); verdict(l, what, 120);
    }
    // ------------------------------------------------------------------ Howard: sit on a bench and look at them
    /** Eye height, a few steps off, side-on if there's room. Null if there's nowhere to stand. */
    private static float[] seatFor(Npc n, float dist) {
        float[] best = null; double top = -9;
        for (int q = 0; q < 24; q++) {
            double an = q * Math.PI / 12; float x = n.x + (float) Math.cos(an) * dist, z = n.z + (float) Math.sin(an) * dist;
            int bx = (int) Math.floor(x), by = (int) Math.floor(n.y + .1f), bz = (int) Math.floor(z);
            if (g.vox.solid(bx, by, bz) || g.vox.solid(bx, by + 1, bz) || !g.vox.sight(x, n.y + 1.65f, z, n.x, n.y + 1.3f, n.z) || !g.vox.sight(x, n.y + 1.65f, z, n.x, n.y + .4f, n.z)) continue;
            if (masked(n, x, z)) continue;
            double side = Math.abs(Math.cos(an) * Math.cos(n.yaw) - Math.sin(an) * Math.sin(n.yaw)), crowd = 0;
            for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 1.6) crowd++;
            double v = side - crowd; if (v > top) { top = v; best = new float[]{x, n.y + 1.65f, z}; }
        }
        return best;
    }
    /** A film of somebody: every third frame, camera walking along with them, and every frame drawn so their legs are their own. */
    private static boolean film(String what, Npc n, int shots) {
        float[] eye = seatFor(n, 4.2f); if (eye == null) { System.out.println("    (watch) nowhere to stand to see " + n.name); return false; }
        t.at(eye[0] + (eye[0] - n.x) * .5f, n.y, eye[2] + (eye[2] - n.z) * .5f, 0);
        eye = seatFor(n, 4.2f); if (eye == null) return false;
        float dx = eye[0] - n.x, dz = eye[2] - n.z; t.drawAll = true;
        for (int k = 0; k < 24; k++) { g.reviewCam = new float[]{n.x + dx, n.y + 1.65f, n.z + dz, n.x, n.y + 1, n.z}; t.frames(1); }
        System.out.printf("    (watch) %s: %s (%s), %s | %s | %s, speed %.1f%n", what, n.name, n.routine == null ? "-" : n.routine.title, n.goal, n.routine == null ? "-" : n.routine.doing, n.lastOutcome, Math.hypot(n.vx, n.vz));
        for (int k = 0; k < shots; k++) { g.reviewCam = new float[]{n.x + dx, n.y + 1.65f, n.z + dz, n.x, n.y + 1, n.z}; t.shot(String.format("watch-%s-%02d", what, k)); t.frames(3); }
        t.drawAll = false; g.reviewCam = null; return true;
    }
    /** At work means in the place, on the clock, with an employer. Lounging in the plaza with a camera doesn't count. */
    private static boolean working(Npc n) {
        Routine r = n.routine; var p = DevCity.placeOrNull(r.postPlace);
        return r.visitor == null && r.employer != null && r.activity == Routine.Activity.WORK && r.onShift(g.state.hourOfDay()) && !c.roles.role(n.id).syndicate() && p != null && !p.doors.isEmpty() && p.inside(n.x, n.z);
    }
    /** Somebody else's fat head between the lens and them. */
    private static boolean masked(Npc n, float x, float z) {
        double dx = n.x - x, dz = n.z - z, l = Math.hypot(dx, dz);
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded) { double a = ((o.x - x) * dx + (o.z - z) * dz) / l, b = Math.abs((o.x - x) * dz - (o.z - z) * dx) / l; if (a > 0 && a < l && b < .7) return true; }
        return false;
    }
    /** Twenty real seconds is five minutes, whatever the hour. */
    static void clockRate() {
        t.section("Howard's clock: an hour is four minutes of play");
        for (double h : new double[]{12, 0.1, 6}) {
            g.advanceTime(((h - g.state.hourOfDay()) % 24 + 24) % 24 * 60, "a wait"); t.frames(1); double m = g.state.minutes, s = g.time, r = g.minuteRate(); long at = System.nanoTime(); t.frames(240); double got = (g.state.minutes - m) / (g.time - s); System.out.printf("    (clock) %.0f ms a frame%n", (System.nanoTime() - at) / 240e6);
            t.need(String.format("at %04.1f a second is a quarter of a minute (%.4f, says %.4f)", h, got, r), Math.abs(got - .25) < .002 && Math.abs(r - .25) < .002);
        }
    }
    private static float worst;
    /** Side on, along with them, every third frame, with how fast they were really going on each one. */
    private static int strip(String what, Npc n, int shots) {
        double yx = Math.cos(n.yaw), yz = -Math.sin(n.yaw); int side = masked(n, n.x + (float) yx * 4.2f, n.z + (float) yz * 4.2f) || !g.vox.sight(n.x + (float) yx * 4.2f, n.y + 1.5f, n.z + (float) yz * 4.2f, n.x, n.y + 1, n.z) ? -1 : 1, mid = 0;
        float dx = (float) yx * 4.2f * side, dz = (float) yz * 4.2f * side; t.drawAll = true; if (!what.equals("stop") && !what.equals("start")) t.frames(20); worst = 0; StringBuilder b = new StringBuilder(); double was = Math.hypot(n.vx, n.vz), at = g.time;
        for (int k = 0; k < shots; k++) {
            g.reviewCam = new float[]{n.x + dx, n.y + 1.65f, n.z + dz, n.x, n.y + 1, n.z}; t.shot(String.format("walk-%s-%02d", what, k)); t.frames(3);
            double v = Math.hypot(n.vx, n.vz); b.append(String.format(" %.2f(%+.0f)slip%.0fcm", v, (v - was) / Math.max(1e-3, g.time - at), n.footSlip * 100)); worst = Math.max(worst, n.footSlip); was = v; at = g.time; if (v > 1) mid++;
        }
        t.drawAll = false;
        System.out.printf("    (walk) %s: %s, %s, speed(change/s)%s%n", what, n.name, n.routine.doing, b); return mid;
    }
    /** The same trips to work with and without a thought for traffic: how far, how much of it in the road, and what the thinking costs. */
    static void roadRoutes() {
        t.section("Howard's roads: planned with and without the pavement"); var nav = g.vox.navigation; var who = locals().stream().filter(o -> o.routine.home != null && Math.hypot(o.homeX - o.routine.postX, o.homeZ - o.routine.postZ) > 25).limit(60).toList();
        double[] ms = new double[2], len = new double[2], tar = new double[2], cells = new double[2]; double worst = 0; int same = 0; List<Integer> jay = new ArrayList<>(); double[] first = new double[who.size()];
        for (int pass = 0; pass < 6; pass++) for (int m = 0; m < 2; m++) for (int k = 0; k < who.size(); k++) {
            Npc o = who.get(k); Routine r = o.routine; nav.road = m == 0 ? 1 : rpg.ai.RuntimeNavigation.ROAD; long ex = nav.expansions, at = System.nanoTime();
            float hy = nav.standY(o.homeX, o.homeY, o.homeZ), py = nav.standY(r.postX, r.postY, r.postZ); int[] way = nav.route(o.homeX, hy, o.homeZ, r.postX, py, r.postZ, d -> true, false, o.id, null, g.time);
            double took = (System.nanoTime() - at) / 1e6; nav.road = 1; if (pass < 3 || way == null) continue;
            ms[m] += took / 3; cells[m] += (nav.expansions - ex) / 3.0; if (pass > 3) continue; if (m == 0) same++;
            float x = o.homeX, z = o.homeZ, y = hy; double d = 0; boolean in = false; for (int h : way) { float[] q = rpg.ai.RuntimeNavigation.point(h); int s = Math.max(1, (int) (Math.hypot(q[0] - x, q[1] - z) * 2)); for (int i = 0; i < s; i++) { float px = x + (q[0] - x) * i / s, pz = z + (q[1] - z) * i / s; boolean r1 = nav.roadAt((int) Math.floor(px), Math.round(q[2]), (int) Math.floor(pz)); if (r1) tar[m] += Math.hypot(q[0] - x, q[1] - z) / s; if (r1 && !in && m == 1) jay.add(crossing(px, q[2], pz)); in = r1; } d += Math.hypot(q[0] - x, q[1] - z); x = q[0]; z = q[1]; }
            len[m] += d; if (m == 0) first[k] = d; else worst = Math.max(worst, d - first[k]);
        }
        System.out.printf("    (road) %d trips, each: %.0f m / %.0f m long, %.0f m / %.0f m of it in the road, worst detour %.0f m, %.2f ms / %.2f ms, %.0f / %.0f cells%n", same, len[0] / same, len[1] / same, tar[0] / same, tar[1] / same, worst, ms[0] / same, ms[1] / same, cells[0] / same, cells[1] / same);
        System.out.printf("    (road) stepped into the road off a crosswalk %d times; %d with one within 5 m, %d within 10 m; metres to it: %s%n", jay.size(), jay.stream().filter(v -> v <= 5).count(), jay.stream().filter(v -> v <= 10).count(), jay.stream().sorted().toList());
        t.need("they keep out of the road", tar[1] < tar[0] * .5); t.need("nobody goes miles round for it", worst < 40);
    }
    /** Run somewhere, walk back: only the walk's worth remembering. */
    static void rushForgets() {
        t.section("Howard's roads: a route learned at a run isn't learned"); g.ui.console.core.set("ai_ignore_player", "1"); var nav = g.vox.navigation; Npc n = null; float[] to = null;
        for (Npc o : locals()) { if (!o.alive || o.offstage || o.duty != null || o.goal != rpg.ai.Brain.Goal.CITY && o.goal != rpg.ai.Brain.Goal.IDLE || Math.abs(o.y - rpg.world.Places.FLOOR) > .5f) continue;
            for (int[] c : nav.reach(o.x, o.y, o.z, 4000)) if (Math.hypot(c[0] - o.x, c[2] - o.z) > 26 && Math.abs(c[1] - o.y) < .5f && !nav.roadAt(c[0], c[1], c[2])) { to = new float[]{c[0] + .5f, c[2] + .5f}; break; } if (to != null) { n = o; break; } }
        t.need("somebody free to send", n != null); if (n == null) return; float[] from = {n.x, n.z}; n.routeBook.routes.clear();
        for (boolean run : new boolean[]{true, false}) {
            float[] at = run ? to : from; n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, at[0], at[1], Float.NaN, run, g.time + 90, "sent"); n.duty.y = n.y; int f = 0; for (; f < 2400 && Math.hypot(n.x - at[0], n.z - at[1]) > 1.6; f += 10) t.frames(10); t.frames(30);
            int kept = 0; for (var r : n.routeBook.routes) if (r.points.length > 0 && Math.hypot(r.x - at[0], r.z - at[1]) < 1) kept++;
            System.out.printf("    (road) %s %s in %.0f s, %.1f m off, routes kept %d%n", n.name, run ? "ran" : "walked back", f / 60.0, Math.hypot(n.x - at[0], n.z - at[1]), kept);
            t.need(run ? "got there running" : "got back walking", Math.hypot(n.x - at[0], n.z - at[1]) < 2); t.need(run ? "nothing learned at a run" : "the walk's remembered", run ? kept == 0 : kept == 1); n.duty = null;
        }
    }
    /** One keeping to the pavement, one getting across. */
    /**
     * What the shops sell between two hours, SHOP_WATCH=1 with everybody on their own legs, otherwise skipped. Same town, same
     * seed, same morning, so the two books can be laid side by side. SHOP_DAYS for a longer skip.
     */
    static void shopDay() {
        boolean watch = "1".equals(System.getenv("SHOP_WATCH")); double from = Double.parseDouble(System.getenv().getOrDefault("SHOP_FROM", "7")), to = Double.parseDouble(System.getenv().getOrDefault("SHOP_TO", "31")); int days = Integer.parseInt(System.getenv().getOrDefault("SHOP_DAYS", "1"));
        t.section("Howard's shops, " + (watch ? "WATCHED LIVE" : "FAST SIMULATION") + String.format(" %.1f to %.1f, %d day(s)", from, to, days)); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        c.elapsed.salt = Long.parseLong(System.getenv().getOrDefault("MONTH_SEED", "0")) * 7919; System.out.println("    (shelf) the day the town opens: " + shelves()); double by = ((from - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); t.frames(5);
        Map<Integer, StringBuilder> plates = new TreeMap<>(); var tr = c.trade; tr.books.clear(); tr.next.clear(); tr.wishes.clear(); Map<String, List<String>> shut = new TreeMap<>(); Map<Integer, StringBuilder> vans = new TreeMap<>(); c.elapsed.lives.clear(); long held = c.ledger.internalTotal(); Map<String, long[]> door = new TreeMap<>(); for (var a : c.ledger.accounts()) if (a.external) door.put(a.id, new long[]{c.ledger.externalOut(a.id), c.ledger.externalIn(a.id)});
        Purses purses = days < 7 ? null : new Purses(); Folk folk = days < 7 || watch ? null : new Folk((int) (g.state.minutes / 1440)); tr.diary = new ArrayList<>(); Map<Long, String> then = new LinkedHashMap<>(); Map<Long, Float> began = new HashMap<>(); for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null) began.put(n.id, n.hunger); double look = 0;
        Map<Long, Float> was = new HashMap<>(); Map<String, Integer> bites = new TreeMap<>(); System.out.println("    (shop) shelves to start: " + shelves()); double end = g.state.minutes + (to - from) * 60 + (days - 1) * 1440; long wall = System.nanoTime(); int frames = 0, hungry = 0, looked = 0;
        Map<Long, double[]> solo = new LinkedHashMap<>(); Map<String, Double> dry = new HashMap<>(); Set<String> broke = new TreeSet<>(); double[] worst = new double[3];
        tr.sales.clear(); Map<Long, Double> about = new HashMap<>(); double clock = g.state.minutes;
        for (double next = 0; g.state.minutes < end - .01; ) {
            double gone = (g.state.minutes - clock) / 60; clock = g.state.minutes; for (Npc n : g.npcs) if (n.alive && n.routine != null && n.routine.visitor != null && !n.offstage) about.merge(n.id, gone, Double::sum);
            if (watch) {
                for (Npc n : g.npcs) if (n.alive && !n.dummy) was.put(n.id, n.hunger); Map<String, Integer> told = new HashMap<>(tr.next); int rung = 0; for (var b : tr.books.values()) rung += b.sold;
                t.game.tick(1 / 30f); if (++frames % 1800 == 0) t.frames(1);
                // whoever's less hungry than a frame ago ate something. where they got it's another matter
                int now = 0; for (var b : tr.books.values()) now += b.sold; boolean counted = now != rung || !told.equals(tr.next);
                for (Npc n : g.npcs) { Float h = was.get(n.id); if (h != null && h - n.hunger > .03f) bites.merge((counted ? "in the book: " : "NOT IN THE BOOK: ") + (n.routine == null ? "no routine" : n.routine.visitor != null ? "visitor" : c.military.enlisted(n.id) ? "soldier" : "resident") + ", " + n.goal + (n.lastOutcome == null ? "" : ", " + n.lastOutcome.replaceAll("[0-9.]+", "#")), 1, Integer::sum); }
            } else g.advanceTime(Math.min(60, end - g.state.minutes), "a day of it");
            if (watch && g.state.minutes >= look) { look = g.state.minutes + 10; for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null && n.hunger > .55f) then.merge(n.id, String.format(" [%s %.2f %s %s]", clock(), n.hunger, n.goal, n.lastOutcome), String::concat); }
            if (days >= 7 && !watch && g.state.hourOfDay() < .99) for (Npc n : locals()) if (n.alive && !c.military.enlisted(n.id)) { nights.merge(n.id, 1, Integer::sum); if (tr.larder(n) == 0) bareNights.merge(n.id, 1, Integer::sum); }
            if (purses != null) purses.read(); if (folk != null) { folk.hour(); int d = (int) (g.state.minutes / 1440); if (d != splitDay && (d - folk.from) % 7 == 0) { splitDay = d; System.out.println("    (split) day " + (d - folk.from) + ": " + split()); } }
            for (var s : c.stores.stores.values()) if (!c.stores.empty(s)) dry.remove(s.id); else { double since = dry.computeIfAbsent(s.id, k -> g.state.minutes); if (g.state.minutes - since > 1440 && broke.add(s.id)) System.out.printf("    (shop) %s: not a dinner on the shelf or the van since day %d%n", s.id, (int) (since / 1440)); }
            { int none = 0, all = 0; for (Npc n : locals()) if (n.alive && !c.military.enlisted(n.id)) { all++; if (tr.larder(n) == 0) none++; } boolean nowt = true; for (var s : c.stores.stores.values()) if (s.id.equals("store")) for (var l : s.lines.values()) if (l.qty > 0 && dark.item.CityItems.NUTRITION.getOrDefault(l.sku, 0f) >= .15f) nowt = false; int w = nowt ? 0 : 2; if (none > worst[w] * all) worst[w] = none / (double) all; if (none == all && worst[1] == 0) { worst[1] = g.state.minutes / 1440; System.out.printf("    (shop) every cupboard in town bare, day %d%n", (int) worst[1]); } }
            // the sign on the door against the rota, for the hour that's coming
            if (g.state.minutes >= next) { double at = g.state.hourOfDay(); for (String id : new String[]{"store", "diner", "restaurant", "clothing", "gunstore", "jeweler"}) { double[] sign = dark.econ.Trade.hours(id); for (double q = at + .01; q < Math.min(24, at + 1); q += .25) if (q >= sign[0] && q < sign[1] - .02 && !tr.manned(id, q)) { shut.computeIfAbsent(id, k -> new ArrayList<>()).add(String.format("day %d %02d:%02d", (int) (g.state.minutes / 1440), (int) q, (int) (q % 1 * 60))); break; } } }
            // the first ten days, every shelf by itself: day one is what a new player sees
            if (days > 6 && g.state.minutes >= next && Set.of(8, 12, 18, 20).contains((int) g.state.hourOfDay()) && g.state.minutes < 11 * 1440) for (String id : new String[]{"store", "diner", "restaurant"}) { StringBuilder on = new StringBuilder(); for (var l : c.stores.get(id).lines.values()) if (dark.item.CityItems.filling(l.sku)) { int van = 0; for (var o : c.stores.orders) if (o.store().equals(id) && o.sku().equals(l.sku)) van += o.qty(); on.append(String.format("%s %d (van %d), ", l.sku, l.qty, van)); } System.out.printf("    (shelf) day %d %02dh %s: %s%n", (int) (g.state.minutes / 1440), (int) g.state.hourOfDay(), id, on); }
            if (days > 6 && g.state.minutes >= next) { int van = 0; for (var o : c.stores.orders) if (o.store().equals("diner") && dark.item.CityItems.filling(o.sku())) van += o.qty(); vans.computeIfAbsent((int) (g.state.minutes / 1440), k -> new StringBuilder()).append((int) g.state.hourOfDay()).append("h:").append(van).append(' '); }
            if (days > 6 && g.state.minutes >= next) { int d = (int) (g.state.minutes / 1440), left = 0; for (var l : c.stores.get("diner").lines.values()) if (dark.item.CityItems.filling(l.sku)) left += l.qty; plates.computeIfAbsent(d, k -> new StringBuilder()).append((int) g.state.hourOfDay()).append("h:").append(left).append(' '); }
            // the three who are on by themselves all day, every day
            if (g.state.minutes >= next) for (String key : new String[]{"gunClerk", "jeweler", "teller"}) if (g.actor(dark.ai.Residents.id(key)) instanceof Npc n && n.alive) { double[] x = solo.computeIfAbsent(n.id, k -> new double[5]); x[0]++; x[1] += n.hunger; x[2] = Math.max(x[2], n.hunger); if (n.hunger > .55f) x[3]++; if (tr.larder(n) == 0) x[4]++; }
            if (g.state.minutes >= next) { next = g.state.minutes + 60; for (Npc n : locals()) if (n.alive) { looked++; if (n.hunger > .9f) hungry++; } }
        }
        System.out.printf("    (shop) shelves at the end: %s%n    (shop) ran to %.2f, %.0f s, %.1f ms a frame%n", shelves(), g.state.hourOfDay(), (System.nanoTime() - wall) / 1e9, (System.nanoTime() - wall) / 1e6 / Math.max(1, frames));
        if (days == 1) {
            double hrs = 0; for (double h : about.values()) hrs += h; int fed = 0; for (var b : tr.diary) if (about.containsKey(b.who()) && b.fed()) fed++;
            System.out.printf("    (visitors) %d of them, %.0f hours in town between them, %d meals, %.3f a head an hour%n", about.size(), hrs, fed, fed / Math.max(1, hrs));
            for (var x : tr.sales) System.out.printf("    (sale) %02.0f:%02.0f|%d|%s|%s|%s|%d%n", Math.floor(x.minute() / 60 % 24), Math.floor(x.minute() % 60), x.who(), about.containsKey(x.who()) ? "visitor" : c.military.enlisted(x.who()) ? "soldier" : "resident", x.shop(), x.sku(), x.qty());
        }
        if (!nights.isEmpty()) {
            int[] band = new int[5]; Map<String, int[]> trade = new TreeMap<>(); StringBuilder worstOf = new StringBuilder();
            for (var e : nights.entrySet()) { double q = bareNights.getOrDefault(e.getKey(), 0) / (double) e.getValue(); band[(int) Math.min(4, q * 5)]++; if (g.actor(e.getKey()) instanceof Npc n && n.routine != null) { var v = trade.computeIfAbsent(n.routine.schedule + (c.population.settled().contains(n) ? " settled" : ""), k -> new int[2]); v[0]++; v[1] += bareNights.getOrDefault(n.id, 0); if (q >= .8) worstOf.append(n.name).append(" (").append(n.routine.title).append("), "); } }
            System.out.printf("    (bare) at midnight: %d people never or hardly (under a fifth of nights), %d up to two fifths, %d three, %d four, %d nearly every night: %s%n", band[0], band[1], band[2], band[3], band[4], worstOf);
            for (var e : trade.entrySet()) System.out.printf("    (bare) %s: %d people, %.1f bare nights each of %d%n", e.getKey(), e.getValue()[0], e.getValue()[1] / (double) e.getValue()[0], days);
            nights.clear(); bareNights.clear();
        }
        System.out.printf("    (dinner) crews sent out %d times, back %d, never came back %d, club skint %d; pots at the start %s%n", c.grub.sent, c.grub.home, c.grub.lost, c.grub.skint, c.grub.opened);
        for (var s : c.compounds.sites) if (s.op != null && s.op.operator != null) System.out.printf("    (dinner) %s: shelf %d for %d people, pot $%d, trips and cost %s%n", s.op.operator, c.grub.left(s.op), s.op.staff.size(), c.ledger.balance("org:" + s.op.operator.name().toLowerCase()), java.util.Arrays.toString(c.grub.spent.get("org:" + s.op.operator.name().toLowerCase())));
        for (var e : plates.entrySet()) {
            int[] no = new int[24]; int all = 0; for (var r : tr.refusals) if (r.shop().equals("diner") && r.why() == dark.econ.Trade.No.SOLD_OUT && (int) (r.minute() / 1440) == e.getKey()) { no[(int) (r.minute() / 60) % 24]++; all++; }
            if (all > 0 || Set.of(10, 11, 22, 28).contains(e.getKey())) System.out.println("    (diner) day " + e.getKey() + " shelf " + e.getValue() + "| van " + vans.get(e.getKey()) + "| refused " + byHour(no));
        }
        for (var e : solo.entrySet()) { double[] x = e.getValue(); int out = 0, in = 0, no = 0; for (var b : tr.diary) if (b.who() == e.getKey()) if (!b.fed()) no++; else if (b.what().equals("home")) in++; else out++; System.out.printf("    (alone) %s: hunger %.2f on average, %.2f at worst, %.0f of %.0f hours properly hungry, %.0f with nothing in; ate %d out, %d of their own, %d times nothing%n", g.nameOf(e.getKey()), x[1] / x[0], x[2], x[3], x[0], x[4], out, in, no); }
        // sold out, day by day, and did they get something else
        for (String id : new String[]{"store", "diner", "restaurant"}) { Map<Integer, Set<Long>> no = new TreeMap<>(); for (var r : tr.refusals) if (r.shop().equals(id) && r.why() == dark.econ.Trade.No.SOLD_OUT && r.meals() == 0) no.computeIfAbsent((int) (r.minute() / 1440), k -> new TreeSet<>()).add(r.who());
            for (var e : no.entrySet()) { int same = 0, next2 = 0, out = 0; for (long w : e.getValue()) { double at = 1e18, ate = 1e18; String what = ""; for (var r : tr.refusals) if (r.who() == w && r.shop().equals(id) && (int) (r.minute() / 1440) == e.getKey()) at = Math.min(at, r.minute()); for (var b : tr.diary) if (b.who() == w && b.fed() && b.minute() >= at) { ate = b.minute() - at; what = b.what(); break; } if (ate < 240) same++; else if (ate < 1440) next2++; else out++; } System.out.printf("    (none left) day %d %s: %d people, %d ate within four hours, %d within a day, %d later or never%n", e.getKey(), id, e.getValue().size(), same, next2, out); } }
        // who couldn't pay for a dinner that was there, and when they got something after all
        for (var r : tr.refusals) if (r.shop().equals("diner") && r.why() == dark.econ.Trade.No.SOLD_OUT && r.meals() > 0) {
            String next = "NOTHING after that"; for (var b : tr.diary) if (b.who() == r.who() && b.minute() > r.minute() && b.fed()) { next = String.format("ate %.0f min later, %s", b.minute() - r.minute(), b.what()); break; }
            double before = -1; for (var b : tr.diary) if (b.who() == r.who() && b.fed() && b.minute() <= r.minute()) before = r.minute() - b.minute();
            System.out.printf("    (skint) day %d %02d:%02d %s%s had $%d: %s%n", (int) (r.minute() / 1440), (int) (r.minute() / 60 % 24), (int) (r.minute() % 60), g.nameOf(r.who()), c.population.visitors.containsKey(r.who()) ? " (visitor, " + c.population.visitors.get(r.who()).category + ")" : g.actor(r.who()) instanceof Npc n && n.routine != null ? " (" + n.routine.title + ")" : "", r.most(), (before < 0 ? "never ate in town before, " : String.format("had eaten %.0f min before, ", before)) + next);
        }
        for (String key : new String[]{"lena", "omar", "stylist"}) { long id = dark.ai.Residents.id(key); StringBuilder got = new StringBuilder(); for (var x : tr.sales) if (x.who() == id && !dark.item.CityItems.NUTRITION.containsKey(x.sku())) got.append(String.format("day %d %s $%d, ", (int) (x.minute() / 1440), x.sku(), x.money())); System.out.println("    (bought) " + g.nameOf(id) + " has $" + c.money.checkingOf(id) + " in the bank and $" + c.money.pocketOf(id) + " on them: " + got); }
        for (var want : dark.econ.Trade.Want.values()) {
            Map<String, Integer> why = new TreeMap<>(); Map<String, Map<String, Integer>> names = new TreeMap<>(); int all = 0;
            for (var w : tr.wishes) if (w.want() == want) { all++; String k = (g.actor(w.who()) instanceof Npc n && c.military.enlisted(n.id) ? "soldier, " : "") + (w.why() == null ? "set off" : w.why()); why.merge(k, 1, Integer::sum); if (w.why() != null) names.computeIfAbsent(k, x -> new TreeMap<>()).merge(g.nameOf(w.who()) + " #" + w.who(), 1, Integer::sum); }
            System.out.println("    (wish) " + want + ": " + all + " wanted it, " + why);
            for (var e : names.entrySet()) System.out.println("    (wish)   " + want + ", " + e.getKey() + ", " + e.getValue().size() + " people: " + e.getValue());
        }
        System.out.println("    (sign) hours the sign says open and nobody's down to serve: " + (shut.isEmpty() ? "none" : shut)); t.need("every shop's open all the hours on its sign (" + shut.keySet() + ")", shut.isEmpty());
        for (String shop : new String[]{"diner", "store"}) { // the same man asking three times is one refusal
            Map<Long, Double> last = new HashMap<>(); int asked = 0, empty = 0, poor = 0, other = 0; int[] hour = new int[24]; Set<Integer> on = new TreeSet<>(); Set<Long> who = new HashSet<>();
            for (var r : tr.refusals) { if (!r.shop().equals(shop) || r.why() != dark.econ.Trade.No.SOLD_OUT) continue; asked++; Double b4 = last.put(r.who(), r.minute()); if (b4 != null && r.minute() - b4 < 60) continue; if (r.meals() == 0) empty++; else if (r.sku() == null) poor++; else other++; hour[(int) (r.minute() / 60) % 24]++; on.add((int) (r.minute() / 1440)); who.add(r.who()); }
            StringBuilder h = new StringBuilder(); for (int i = 0; i < 24; i++) if (hour[i] > 0) h.append(i).append("h:").append(hour[i]).append(' ');
            System.out.printf("    (shop) %s refusals: asked %d times, %d after merging, %d people; no meals left %d, meals left but none they could pay for %d, wanted more than was left %d; by hour %s; on days %s%n", shop, asked, empty + poor + other, who.size(), empty, poor, other, h, on); }
        int sold = 0; for (var e : tr.books.entrySet()) { var b = e.getValue(); sold += b.sold; StringBuilder s = new StringBuilder(); for (var w : dark.econ.Trade.No.values()) { int all = 0; for (int x : b.no[w.ordinal()]) all += x; if (all > 0) s.append(String.format("; %s %d tries by %d people %s", w, all, b.turned.get(w.ordinal()).size(), byHour(b.no[w.ordinal()]))); } System.out.printf("    (shop) %s sold %d for $%d to %d people %s%s%n", e.getKey(), b.sold, b.money, b.buyers.size(), byHour(b.hours), s); }
        if (days == 1 && to - from < 10) for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null) { StringBuilder s = new StringBuilder(); for (var b : tr.diary) if (b.who() == n.id) s.append(String.format(" %02.0f:%02.0f %s", Math.floor(b.minute() / 60 % 24), Math.floor(b.minute() % 60), b.what())); System.out.printf("    (eat) %d|%s|%s|%.2f|%.2f|%s|%s%n", n.id, n.name, n.routine.visitor != null ? "visitor" : c.military.enlisted(n.id) ? "soldier" : "resident", began.getOrDefault(n.id, -1f), n.hunger, s, then.getOrDefault(n.id, "")); }
        if (purses != null) purses.print(); if (folk != null) folk.print();
        // whoever went without three days running: once is a long shift, three's a way to die
        if (days >= 3) { Map<Long, BitSet> ate = new HashMap<>(); int d0 = (int) ((end - (to - from) * 60 - (days - 1) * 1440) / 1440) + 1, d1 = (int) (end / 1440); for (var b : tr.diary) if (b.fed()) ate.computeIfAbsent(b.who(), k -> new BitSet()).set((int) (b.minute() / 1440)); List<String> gaunt = new ArrayList<>();
            for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null && n.routine.visitor == null) { var s = ate.getOrDefault(n.id, new BitSet()); int run = 0, most = 0; for (int d = d0; d < d1; d++) { run = s.get(d) ? 0 : run + 1; most = Math.max(most, run); } if (most >= 3) gaunt.add(n.name + " " + most + " days"); }
            System.out.println("    (shop) didn't eat three days running: " + gaunt.size() + " " + gaunt); }
        if (days >= 3) { int[] ate = new int[4]; StringBuilder who = new StringBuilder(); for (Npc n : locals()) if (n.alive && !c.military.enlisted(n.id) && tr.larder(n) == 0) { int out = 0, in = 0; for (var b : tr.diary) if (b.who() == n.id && b.fed() && b.minute() > end - 1440) if (b.what().equals("home")) in++; else out++; ate[Math.min(3, in + out)]++; who.append(String.format(" %s (%s, off %s) %d out %d in %.2f;", n.name, n.routine.title, n.routine.schedule, out, in, n.hunger)); }
            for (Npc n : locals()) if (n.alive && !c.military.enlisted(n.id) && n.hunger > .9f) { StringBuilder s = new StringBuilder(); for (var b : tr.diary) if (b.who() == n.id && b.minute() > end - 2880) s.append(String.format(" %s%s;", String.format("%d %02d:%02d", (int) (b.minute() / 1440), (int) (b.minute() / 60) % 24, (int) b.minute() % 60), " " + b.what() + (b.fed() ? "" : " (nothing)"))); System.out.printf("    (shop) starving now: %s, %s, in on the job %.1f to %.1f, cupboard %d:%s%n", n.name, n.routine.title, n.routine.hours()[0], n.routine.hours()[1], tr.larder(n), s); }
            System.out.printf("    (shop) bare cupboards, meals in the last day: none %d, one %d, two %d, three or more %d:%s%n", ate[0], ate[1], ate[2], ate[3], who); }
        System.out.println("    (shop) came in person because the player was looking: " + c.population.calledIn);
        System.out.println("    (shop) off the map, frames over a millisecond: " + c.elapsed.slow);
        int sent = 0, unfed = 0; for (int d = (int) (tr.diary.isEmpty() ? 0 : tr.diary.get(0).minute() / 1440); d <= end / 1440; d++) { Map<Long, Double> no = new HashMap<>(); Set<Long> ok = new HashSet<>(); for (var b : tr.diary) if ((int) (b.minute() / 1440) == d && b.minute() % 1440 >= 1080) { if (!b.fed()) no.putIfAbsent(b.who(), b.minute()); else if (no.containsKey(b.who())) ok.add(b.who()); } sent += no.size(); unfed += no.size() - ok.size(); }
        System.out.printf("    (shop) turned away after 18:00: %d people-evenings, %d of them never got fed that night%n", sent, unfed); tr.diary = null;
        for (var e : bites.entrySet()) System.out.println("    (shop) ate, " + e.getKey() + ": " + e.getValue());
        for (String k : new String[]{"store", "diner", "restaurant"}) { var s = c.stores.get(k); long van = 0, bill = 0; for (var o : c.stores.orders) if (o.store().equals(k)) { van += o.qty(); bill += o.cost(); } System.out.printf("    (shop) %s till: $%d, on the van %d for $%d, supplies so far $%d, takings $%d%n", k, c.ledger.balance(s.account), van, bill, s.importsCost, s.revenue); }
        if (watch) System.out.printf("    (shop) off the map: %d steps lived, the slowest frame of it %.3f ms%n", c.elapsed.unseenSteps, c.elapsed.unseenWorst);
        System.out.println("    (shop) what they did about a no: " + tr.next); int full = 0, bare = 0, all = 0; for (Npc n : locals()) if (n.alive && !c.military.enlisted(n.id)) { all++; int k = tr.larder(n); full += k; if (k == 0) bare++; }
        System.out.printf("    (shop) cupboards: %d portions between %d people, %d bare; starving hours %d of %d%n", full, all, bare, hungry, looked);
        Map<String, Integer> peckish = new TreeMap<>(); int idle = 0; for (Npc n : g.npcs) if (n.alive && !n.dummy) { if (n.routine == null) { idle++; continue; } if (n.hunger > .55f) peckish.merge((n.routine.visitor != null ? "visitor " : c.military.enlisted(n.id) ? "soldier " : "resident ") + n.goal + ": " + n.lastOutcome, 1, Integer::sum); }
        int[] hist = new int[11]; for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null) hist[(int) (n.hunger * 10)]++; System.out.println("    (shop) hunger in tenths: " + Arrays.toString(hist) + ", nobody home upstairs (no routine): " + idle);
        peckish.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(18).forEach(e -> System.out.println("    (shop)   hungry now: " + e.getValue() + " " + e.getKey()));
        int towns = 0, guests = 0, soldiers = 0; for (Npc n : g.npcs) if (n.alive && !n.dummy) { if (n.routine == null) continue; if (n.routine.visitor != null) guests++; else if (c.military.enlisted(n.id)) soldiers++; else towns++; } System.out.printf("    (shop) people: %d who live here, %d visitors, %d soldiers%n", towns, guests, soldiers);
        Map<String, Long> why = new TreeMap<>(); for (var e : c.ledger.log()) if (e.minute() > end - (to - from) * 60 - (days - 1) * 1440 && (door.containsKey(e.from()) || door.containsKey(e.to()))) why.merge((door.containsKey(e.from()) ? "in " + e.from() : "out " + e.to()) + " " + e.reason().replaceAll("\\d+ ", ""), e.amount(), Long::sum); why.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(16).forEach(e -> System.out.println("    (shop)   $" + e.getValue() + " " + e.getKey()));
        long in = 0, out = 0; for (var a : c.ledger.accounts()) if (a.external) { long[] had = door.getOrDefault(a.id, new long[2]); long i = c.ledger.externalOut(a.id) - had[0], o = c.ledger.externalIn(a.id) - had[1]; in += i; out += o; if (i != 0 || o != 0) System.out.printf("    (shop) door %s (%s): in $%d, out $%d%n", a.id, a.label, i, o); }
        System.out.println("    (split) end: " + split());
        System.out.printf("    (shop) restaurant sodas: %d on the shelf, %d sold to people in town%n", c.stores.get("restaurant").stock("soda"), tr.sales.stream().filter(x -> x.shop().equals("restaurant") && x.sku().equals("soda")).mapToInt(x -> x.qty()).sum());
        Map<Long, long[]> spent = new HashMap<>(); Map<Long, TreeMap<String, Integer>> bag = new HashMap<>(); var rich = dark.item.CityItems.NUTRITION;
        for (var s : tr.sales) if (!rich.containsKey(s.sku())) { spent.computeIfAbsent(s.who(), k -> new long[1])[0] += s.money(); bag.computeIfAbsent(s.who(), k -> new TreeMap<>()).merge(s.sku(), s.qty(), Integer::sum); }
        spent.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0])).limit(10).forEach(e -> { if (g.actor(e.getKey()) instanceof Npc n) { var b = bag.get(e.getKey()); System.out.printf("    (buyer) %s, %s, $%d not counting food, %d things, %d different: %s%n", n.name, n.routine == null ? "?" : n.routine.title, e.getValue()[0], b.values().stream().mapToInt(x -> x).sum(), b.size(), b); } });
        long now = c.ledger.internalTotal(); System.out.printf("    (shop) money in town $%d, came in $%d, went out $%d, now $%d%n", held, in, out, now);
        System.out.printf("    (shop) settled locals %d; most cupboards bare at once with food on sale %.0f%%, with none %.0f%%%n", c.population.settled().size(), worst[2] * 100, worst[0] * 100);
        t.need("no food shop out of food for over a day " + broke, broke.isEmpty()); t.need(String.format("never over half the cupboards bare with nothing on sale (%.0f%%)", worst[0] * 100), worst[0] <= .5);
        t.need("every dollar came or went by a door with a name", held + in - out == now && c.ledger.reconcile() == null); t.need("the shops sold something", sold > 0);
    }
    private static int splitDay = -1;
    /** Alex: whose money it is tonight. People, shops, the public purse and the gangs, and the lot. */
    private static Map<String, Long> split() {
        Map<String, Long> m = new TreeMap<>(); for (var a : c.ledger.accounts()) if (!a.external && c.ledger.balance(a.id) != 0) { String k = a.id.startsWith("res:") ? a.id.startsWith("res:" + c.me + ":") ? "player" : "people" : a.id.startsWith("biz:") ? "shops" : a.id.startsWith("gov:") || a.id.startsWith("pub:") ? "treasury" : a.id.startsWith("org:") ? "gangs" : "rest"; m.merge(k, c.ledger.balance(a.id), Long::sum); m.merge("total", c.ledger.balance(a.id), Long::sum); } return m;
    }
    /** What came in and went out of everybody's pockets, by the head. Reads the book as it goes: it forgets the oldest pages. */
    private static final class Purses {
        final Map<Long, long[]> of = new HashMap<>(); final Map<String, Map<String, Long>> tills = new TreeMap<>(); dark.econ.Ledger.Entry read = c.ledger.log().isEmpty() ? null : c.ledger.log().getLast(); final double from = g.state.minutes;
        void read() {
            var log = c.ledger.log(); int at = log.size(); while (at > 0 && log.get(at - 1) != read) at--; if (at == 0 && read != null) System.out.println("    (week) lost my place in the book");
            for (int i = at; i < log.size(); i++) { var e = log.get(i); long a = who(e.from()), b = who(e.to()); String y = e.reason();
                for (String shop : new String[]{"biz:store", "biz:diner", "biz:restaurant"}) { boolean in = e.to().equals(shop), out = e.from().equals(shop); if (in == out) continue; String why = in ? (a != 0 ? "sales" : "other in") : y.contains("wage") || y.contains("work") ? "wages" : y.contains("tax withheld") ? "wages" : y.contains("import order") ? "stock" : y.contains("owners") ? "owners" : y; tills.computeIfAbsent(shop, k -> new TreeMap<>()).merge(why, in ? e.amount() : -e.amount(), Long::sum); }
                if (a == b) continue;
                if (b != 0) of.computeIfAbsent(b, k -> new long[6])[a != 0 || y.contains("own cash") || y.contains("own savings") || y.contains("starting") ? 5 : 0] += e.amount();
                if (a != 0) of.computeIfAbsent(a, k -> new long[6])[e.to().equals("biz:landlord") ? 1 : Set.of("biz:store", "biz:diner", "biz:restaurant", "biz:vending").contains(e.to()) ? 2 : e.to().equals(dark.econ.Tax.TREASURY) ? 4 : 3] += e.amount(); }
            read = log.isEmpty() ? null : log.getLast();
        }
        static long who(String account) { if (!account.startsWith("res:")) return 0; return Long.parseLong(account.substring(4, account.indexOf(':', 4))); }
        static String kind(Npc n) {
            if (n.routine == null || n.routine.visitor != null) return "visitors"; if (c.military.enlisted(n.id)) return "army"; if (n.routine.key.startsWith("ems:")) return "medical";
            var r = c.roles.role(n.id); return switch (r) { case LAW_ENFORCEMENT -> "police"; case MEDICAL_RESPONDER -> "medical"; case MAFIA -> "family"; case DEMONIOS, KINFOLK, YAKUZA, INDEPENDENT_CRIMINAL -> "crews"; default -> n.routine.schedule == dark.ai.Routine.Schedule.IDLE ? "no job" : "working civilians"; };
        }
        void print() {
            read(); double weeks = (g.state.minutes - from) / 10080; Map<String, List<Long>> left = new TreeMap<>(); Map<String, long[]> sum = new TreeMap<>(); Map<String, Integer> heads = new TreeMap<>();
            for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null) { var p = of.getOrDefault(n.id, new long[6]); String k = kind(n); heads.merge(k, 1, Integer::sum); var s = sum.computeIfAbsent(k, x -> new long[6]); for (int i = 0; i < 6; i++) s[i] += p[i]; left.computeIfAbsent(k, x -> new ArrayList<>()).add(Math.round((p[0] - p[1] - p[2] - p[3] - p[4]) / weeks)); if (k.equals("working civilians")) System.out.printf("    (week) %s, %s: earned %.0f, rent %.0f, food %.0f, other %.0f, left %.0f a week%n", n.name, n.routine.title, p[0] / weeks, p[1] / weeks, p[2] / weeks, (p[3] + p[4]) / weeks, (p[0] - p[1] - p[2] - p[3] - p[4]) / weeks); }
            for (var e : sum.entrySet()) { var s = e.getValue(); int h = heads.get(e.getKey()); double d = h * weeks; var l = left.get(e.getKey()); Collections.sort(l); System.out.printf("    (week) %s, %d people, a head a week: earned $%.0f, rent $%.0f, food $%.0f, other $%.0f, sales tax $%.0f, left $%.0f (the middle one $%d); the lot of them over %.1f weeks: $%d%n", e.getKey(), h, s[0] / d, s[1] / d, s[2] / d, s[3] / d, s[4] / d, (s[0] - s[1] - s[2] - s[3] - s[4]) / d, l.get(l.size() / 2), weeks, s[0] - s[1] - s[2] - s[3] - s[4]); }
            for (var e : tills.entrySet()) { StringBuilder s = new StringBuilder(); long net = 0; for (var x : e.getValue().entrySet()) { net += x.getValue(); s.append(String.format(" %s %.0f,", x.getKey(), x.getValue() / weeks)); } System.out.printf("    (week) %s a week:%s all told %.0f%n", e.getKey(), s, net / weeks); }
            Map<String, Long> pots = new TreeMap<>(); for (var a : c.ledger.accounts()) if (!a.external) pots.merge(a.id.startsWith("res:") ? "in people's pockets and banks" : a.id, c.ledger.balance(a.id), Long::sum); System.out.println("    (week) where the town's money is: " + pots);
        }
    }
    /**
     * Alex: the averages said the town was fine. Averages don't go to bed hungry. This keeps an hour by hour record of everybody,
     * so the worst off get read out by name. FOLLOW="Dee Brooks|kind:army" tells one person's month day by day.
     */
    private static final class Folk {
        static final class One { double sum; int bad; int hours, starved, run, longest, nights, skint; long rentMost; int work, sleep, meals, home; String day = ""; float peak; }
        final Map<Long, One> of = new TreeMap<>(); final Map<Long, List<String>> days = new LinkedHashMap<>(); final Map<Long, TreeMap<String, Long>> cash = new HashMap<>(); final int from; int today, bites;
        dark.econ.Ledger.Entry read = c.ledger.log().isEmpty() ? null : c.ledger.log().getLast();
        /** Alex: the ten with the least on the first morning. Whatever we do to this town, they don't get hungrier. */
        final List<Npc> poor; long had;
        Folk(int day) {
            from = today = day; String who = System.getenv().getOrDefault("FOLLOW", ""); poor = new ArrayList<>(folk()); poor.sort(Comparator.comparingLong(CityChecksMonth::worth).thenComparingLong(n -> n.id)); poor.subList(10, poor.size()).clear(); for (Npc n : poor) had += worth(n);
            for (String w : who.isEmpty() ? new String[0] : who.split("\\|")) { Npc hit = null; for (Npc n : folk()) if (hit == null && (w.startsWith("kind:") ? Purses.kind(n).equals(w.substring(5)) : (n.name + ", " + n.routine.title).contains(w))) hit = n; t.need("somebody to follow for " + w, hit != null); if (hit != null) { days.put(hit.id, new ArrayList<>()); cash.put(hit.id, new TreeMap<>()); } }
        }
        static List<Npc> folk() { List<Npc> l = new ArrayList<>(); for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null && n.routine.visitor == null) l.add(n); return l; }
        void hour() {
            for (Npc n : folk()) { One o = of.computeIfAbsent(n.id, k -> new One()); o.hours++; o.sum += n.hunger; if (n.hunger >= .75f) o.bad++; o.peak = Math.max(o.peak, n.hunger); if (n.hunger > .9f) { o.starved++; o.longest = Math.max(o.longest, ++o.run); } else o.run = 0; }
            var log = c.ledger.log(); int at = log.size(); while (at > 0 && log.get(at - 1) != read) at--; for (int i = at; i < log.size(); i++) { var e = log.get(i); long a = Purses.who(e.from()), b = Purses.who(e.to()); if (a == b) continue; if (cash.containsKey(a)) cash.get(a).merge("-" + e.reason(), e.amount(), Long::sum); if (cash.containsKey(b)) cash.get(b).merge("+" + e.reason(), e.amount(), Long::sum); } read = log.isEmpty() ? null : log.getLast();
            int d = (int) (g.state.minutes / 1440); if (d == today) return;
            for (Npc n : folk()) { One o = of.get(n.id); o.nights++; if (worth(n) < 5) o.skint++; var r = c.households.rents.get(n.id); if (r != null) o.rentMost = Math.max(o.rentMost, r.owed);
                if (days.containsKey(n.id)) { var l = c.elapsed.lives.getOrDefault(n.id, new Elapsed.Life()); StringBuilder ate = new StringBuilder(); for (int i = bites; i < c.trade.diary.size(); i++) { var b = c.trade.diary.get(i); if (b.who() == n.id) ate.append(String.format(" %02d:%02d %s%s", (int) (b.minute() / 60) % 24, (int) b.minute() % 60, b.what(), b.fed() ? "" : " (nothing)")); }
                    days.get(n.id).add(String.format("day %d%s: worked %.1f h, slept %.1f h, hungriest %.2f, ate%s, cupboard %d, money %s, worth $%d", today, n.routine.rests(today) ? " (off)" : "", (l.work - o.work) / 60.0, (l.sleep - o.sleep) / 60.0, o.peak, ate.isEmpty() ? " nothing" : ate, c.trade.larder(n), cash.get(n.id), worth(n))); o.work = l.work; o.sleep = l.sleep; cash.get(n.id).clear(); } o.peak = n.hunger; }
            today = d; bites = c.trade.diary.size();
        }
        void print() {
            Map<String, int[]> kind = new TreeMap<>(); List<Npc> all = folk(); all.removeIf(n -> !of.containsKey(n.id)); int span = Math.max(1, today - from); t.need("somebody's life got written down", all.size() > 100);
            for (Npc n : all) { One o = of.get(n.id); var k = kind.computeIfAbsent(Purses.kind(n), x -> new int[3]); k[0]++; k[1] += o.hours; k[2] += o.starved; }
            for (var e : kind.entrySet()) System.out.printf("    (folk) %s: %d people, %.2f%% of their hours starving%n", e.getKey(), e.getValue()[0], 100.0 * e.getValue()[2] / Math.max(1, e.getValue()[1]));
            for (boolean ten : new boolean[]{true, false}) { int h = 0, bad = 0, dead = 0; double sum = 0; long now = 0; for (Npc n : ten ? poor : all) { One o = of.get(n.id); if (o == null) continue; h += o.hours; bad += o.bad; dead += o.starved; sum += o.sum; now += worth(n); } System.out.printf("    (folk) %s: %.2f%% of hours over 0.75, %.2f%% over 0.9, hunger %.2f on average, worth $%d%s%n", ten ? "the poorest ten" : "everybody", 100.0 * bad / Math.max(1, h), 100.0 * dead / Math.max(1, h), sum / Math.max(1, h), now, ten ? " (had $" + had + ")" : ""); }
            all.stream().sorted(Comparator.comparingInt(n -> -of.get(n.id).starved)).limit(12).forEach(n -> { One o = of.get(n.id); System.out.printf("    (folk) hungriest: %s, %s, %d h in all, %d h at a stretch, worth $%d%n", n.name, n.routine.title, o.starved, o.longest, worth(n)); });
            List<String> sleep = new ArrayList<>(), work = new ArrayList<>(), broke = new ArrayList<>(), rent = new ArrayList<>(); double slept = 0; int jobs = 0, went = 0, down = 0, owes = 0;
            for (Npc n : all) { var l = c.elapsed.lives.get(n.id); One o = of.get(n.id); if (l == null) { work.add(n.name + " did nothing at all"); continue; } double s = l.sleep / 60.0 / span; slept += s; if (s < 5.5) sleep.add(String.format("%s (%s) %.1f h", n.name, n.routine.title, s));
                if (n.routine.schedule != Routine.Schedule.IDLE) { int due = due(n.routine, from + 1, span - 1), did = 0; for (int d = from + 1; d < today; d++) if (l.worked.get(d)) did++; jobs++; down += due; went += Math.min(due, did); if (did < due * .9) work.add(n.name + " (" + n.routine.title + ") " + did + " of " + due); }
                if (o.skint > 0) broke.add(n.name + " (" + n.routine.title + ") " + o.skint + " nights"); if (o.rentMost > 0) { owes++; if (o.rentMost > 300) rent.add(n.name + " (" + n.routine.title + ") $" + o.rentMost); } }
            System.out.printf("    (folk) sleep: %.1f h a night on average; under 5.5 h: %s%n", slept / all.size(), sleep); System.out.printf("    (folk) work: %d people, %d of %d shifts worked; under nine in ten: %s%n", jobs, went, down, work);
            System.out.println("    (folk) under $5 at midnight: " + broke); long late = 0; for (var r : c.households.rents.values()) late += r.owed;
            System.out.printf("    (folk) rent: %d pay it, $%d paid so far, $%d behind tonight, %d were ever late, over a week late: %s; wages still owed $%d%n", c.households.rents.size(), c.households.rentPaid, late, owes, rent, owed());
            Map<String, Long> bank = new TreeMap<>(); for (Npc n : all) bank.merge(Purses.kind(n), worth(n), Long::sum); System.out.println("    (folk) who's holding the money: " + bank);
            for (var e : days.entrySet()) if (g.actor(e.getKey()) instanceof Npc n) { System.out.printf("    (life) %s, %s, home %s, trait %s%n", n.name, n.routine.title, n.routine.home, n.routine.trait); for (String s : e.getValue()) System.out.println("    (life)   " + s); }
        }
    }
    /** How many people that picture's really got in it. A nice blue sky isn't one. */
    private static int inShot(float[] v) {
        double dx = v[3] - v[0], dy = v[4] - v[1], dz = v[5] - v[2], l = Math.sqrt(dx * dx + dy * dy + dz * dz); int k = 0;
        for (Npc o : g.npcs) { if (!o.alive || !o.loaded) continue; double x = o.x - v[0], y = o.y + 1.2 - v[1], z = o.z - v[2], d = Math.sqrt(x * x + y * y + z * z); if (d < 12 && (x * dx + y * dy + z * dz) / (d * l) > .85 && g.vox.sight(v[0], v[1], v[2], o.x, o.y + 1.2f, o.z) && Math.hypot(g.player.x - v[0], g.player.z - v[2]) < 20) k++; }
        return k;
    }
    /** Somewhere in the same room with a clear look at them, from the front if there is one. The player goes there too: the town's only drawn round him. */
    private static float[] lens(Npc n) {
        for (float far : new float[]{2.6f, 2, 3.4f}) for (int q = 0; q < 16; q++) {
            double a = n.yaw + (q % 2 == 0 ? 1 : -1) * (q + 1) / 2 * Math.PI / 8; float x = n.x - (float) Math.sin(a) * far, z = n.z - (float) Math.cos(a) * far, y = n.y + 1.6f;
            if (g.vox.solid((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)) || g.vox.solid((int) Math.floor(x), (int) Math.floor(n.y + .2f), (int) Math.floor(z)) || !g.vox.sight(x, y, z, n.x, n.y + 1.2f, n.z)) continue;
            boolean junk = false; for (var f : g.objects.furniture) if (!f.removed && Math.abs(f.y - n.y) < 1.5) for (float u = .1f; u < .95f; u += .1f) if (Math.abs(f.x - (x + (n.x - x) * u)) < f.width() / 2 + .1f && Math.abs(f.z - (z + (n.z - z) * u)) < f.depth() / 2 + .1f) junk = true;
            if (junk) continue;
            if (Math.hypot(g.player.x - x, g.player.z - z) > 1.5) g.teleport(g.player, x, n.y, z);
            return new float[]{x, y, z, n.x, n.y + 1.1f, n.z};
        }
        return null;
    }
    /** Pictures of the board over the shop doors, and of somebody having a sandwich on the job. */
    static void shopFronts() {
        t.section("Howard's shop fronts"); g.advanceTime(Math.floorMod((int) (13 * 60 - g.state.minutes % 1440), 1440), "to lunch"); t.frames(30);
        for (String id : new String[]{"restaurant", "store", "diner"}) {
            var d = dark.world.CityFixtures.DOORS.entrySet().stream().filter(e -> e.getKey().startsWith(id + "/") && e.getValue().fascia != null).map(Map.Entry::getValue).findFirst().orElse(null); if (d == null) { t.need("a sign on the " + id, false); continue; }
            float s = (float) Math.sin(d.fascia.yaw()), k = (float) Math.cos(d.fascia.yaw()); System.out.printf("    (front) %s: %s%n", id, d.fascia.hours());
            g.teleport(g.player, d.x - s * 9, d.floor, d.z - k * 9); t.frames(40);
            g.reviewCam = new float[]{d.x - s * 7 - k * 1.5f, d.floor + 1.7f, d.z - k * 7 + s * 1.5f, d.x, d.floor + d.height + .9f, d.z}; t.shot("front-" + id); g.reviewCam = null;
            for (int j = 0; j < 4; j++) { for (Npc o : g.npcs) if (o.alive && o.loaded && Math.hypot(o.x - d.x, o.z - d.z) < 4) System.out.printf("    (door) %s %s: %s, %s at %.1f,%.1f from it, facing %.0f, %s, %s, post %s:%s%n", clock(), id, o.name, o.routine == null ? "-" : o.routine.title, o.x - d.x, o.z - d.z, Math.toDegrees(o.yaw), o.goal, o.lastOutcome, o.routine == null ? "" : o.routine.postPlace, o.routine == null ? "" : o.routine.postPoint); t.frames(150); }
            int blocked = 0; for (int j = 0; j < 40; j++) { t.frames(30); for (Npc o : g.npcs) if (o.alive && o.loaded && Math.hypot(o.vx, o.vz) < .1 && Math.hypot(o.x - d.x, o.z - d.z) < 1.6) { blocked++; System.out.printf("    (blocked) %s %s: %s, %s, %s%n", clock(), id, o.name, o.goal, o.lastOutcome); } }
            t.need("nobody stands about in the " + id + "'s doorway (" + blocked + " in 40 looks)", blocked <= 2);
            g.reviewCam = new float[]{d.x - s * 7 - k * 1.5f, d.floor + 1.7f, d.z - k * 7 + s * 1.5f, d.x, d.floor + 1.2f, d.z}; t.shot("door-" + id); g.reviewCam = null;
            t.need(id + " says when it's open", d.fascia.hours() != null);
        }
        Npc n = null; for (int m = 0; m < 480 && n == null; m++) { g.advanceTime(1, "waiting for a job"); t.frames(40); for (Npc o : locals()) if (o.alive && o.loaded && o.duty != null && c.compounds.of(o.id) != null && c.compounds.of(o.id).graft(o) && !o.duty.why.equals("working the station") && o.duty.arrived() && lens(o) != null) { n = o; break; } }
        t.need("somebody's on a job", n != null); if (n == null) return;
        for (int k = 0; k < 4 && c.trade.larder(n) == 0; k++) c.trade.stock(n, 2);
        n.hunger = .75f; System.out.printf("    (front) %s, %s, %s%n", n.name, n.routine.title, n.duty.why); boolean ate = false; int seen = 0;
        var core = g.ui.console.core; core.run("immortal", true); core.run("invisible", true); lens(n);
        for (int k = 0; k < 14; k++) { t.frames(30); float[] v = lens(n); if (v == null) continue; g.reviewCam = v; ate |= n.working != null && n.working.action.equals("eat"); if (k % 2 == 1) { t.shot("break-" + k); if (inShot(v) > 0) seen++; } }
        t.need("the camera could see them (" + seen + ")", seen >= 5);
        g.reviewCam = null; System.out.printf("    (front) ate %s, hunger %.2f, duty %s, goal %s%n", ate, n.hunger, n.duty == null ? "none" : n.duty.why, n.goal); t.need("had a sandwich where they stood", ate && n.hunger < .5f && n.duty != null);
        // and again, with a shot going off halfway through
        c.trade.stock(n, 2); boolean mid = false;
        for (int k = 0; k < 60 && !mid; k++) { if (n.hunger < .7f) n.hunger = .75f; t.frames(30); mid = n.working != null && n.working.action.equals("eat"); if (k % 5 == 0) lens(n); }
        t.need("eating again", mid); if (!mid) { core.run("invisible", true); core.run("immortal", true); return; } t.frames(60);
        Set<Long> had = new HashSet<>(); for (var o : new ArrayList<>(g.objects.all())) had.add(o.id); float yaw = n.yaw, px = n.x, py = n.y, pz = n.z; c.life.onlookers.shot(px, pz);
        float[] v = lens(n); t.need("and a camera on it", v != null); if (v != null) { v[4] = py + .7f; g.reviewCam = v; }
        int there = 0; for (int k = 0; k < 10; k++) { if (v != null && inShot(v) > 0) there++; t.shot("drop-" + k); t.frames(k < 7 ? 3 : 12); } t.need("somebody's in the picture (" + there + " of 10)", there >= 8);
        g.reviewCam = null; rpg.objects.GroundItem fell = null; for (var o : new ArrayList<>(g.objects.all())) if (!had.contains(o.id) && o instanceof rpg.objects.GroundItem it && it.stack.def == dark.item.CityItems.SANDWICH) fell = it;
        t.need("a shot: it's on the floor, hands empty", fell != null && (n.working == null || !n.working.action.equals("eat"))); if (fell != null) System.out.printf("    (front) the sandwich is %.2f m off the floor, %.2f m from their feet%n", fell.y - py, Math.hypot(fell.x - px, fell.z - pz));
        core.run("invisible", true); core.run("immortal", true);
    }
    /** One of the crew goes out for food: followed the whole way, there and back. FOOD_FOR=yakuza,demonios,kinfolk */
    static void crewFood() {
        var core = g.ui.console.core; String want = System.getenv().getOrDefault("FOOD_FOR", "kinfolk");
        g.advanceTime(Math.floorMod((int) (14 * 60 - g.state.minutes % 1440), 1440), "to the afternoon"); core.run("immortal", true); core.run("invisible", true); int went = 0;
        // Hoodie: the clubs open a moment after the town does. Looking before that finds nobody, and used to pass
        for (int k = 0; k < 1200 && c.compounds.sites.stream().noneMatch(s -> s.op != null && s.op.operator != null && want.contains(s.op.operator.name().toLowerCase())); k++) t.frames(1);
        for (var s : c.compounds.sites) {
            if (s.op == null || s.op.operator == null || !want.contains(s.op.operator.name().toLowerCase())) continue;
            went++; t.section("Howard's crew dinner: " + s.op.operator); String pot = "org:" + s.op.operator.name().toLowerCase();
            for (var q : s.stores) for (var d : List.of(dark.item.CityItems.SANDWICH)) if (q.contents.count(d) > 0) { int k = q.contents.count(d); q.contents.remove(d, k); g.state.burn(d, k); }
            g.teleport(g.player, s.cx(), s.floor, s.cz()); long had = c.ledger.balance(pot); int home = c.grub.home; Npc n = null; int in = 0;
            for (int k = 0; k < 1200 && n == null; k++) { t.frames(5); for (long id : s.op.staff) if (c.grub.running(id) && g.actor(id) instanceof Npc r) n = r; }
            for (long id : s.op.staff) if (g.actor(id) instanceof Npc o && o.alive && s.holds(o.x, o.z)) in++;
            t.need("somebody goes out for food, and " + (in - 1) + " mind the place", n != null && in >= 2); if (n == null) continue;
            System.out.printf("    (dinner) %s (%s) sets off at %s with $%d of the club's%n", n.name, n.routine.title, clock(), had - c.ledger.balance(pot));
            int shots = 0; float far = 0, slow = 0; float lx = n.x, lz = n.z; boolean carried = false; double t0 = g.time;
            while (c.grub.running(n.id) && g.time - t0 < 520) {
                t.frames(30); if (Math.hypot(n.x - lx, n.z - lz) < .25) slow++; far += (float) Math.hypot(n.x - lx, n.z - lz); lx = n.x; lz = n.z;
                if (Math.hypot(n.x - g.player.x, n.z - g.player.z) > 14) g.teleport(g.player, n.x, n.y, n.z);
                int got = n.inv.count(dark.item.CityItems.SANDWICH); if (got > 0 && !carried) { carried = true; System.out.printf("    (dinner) bought %d at %s, %.0f s in%n", got, clock(), g.time - t0); }
                if (((int) (g.time - t0)) / 12 > shots) { shots++; float[] v = lens(n); if (v != null) { g.reviewCam = v; t.shot(String.format("dinner-%s-%02d%s", s.op.operator.name().toLowerCase(), shots, carried ? "-carrying" : "")); g.reviewCam = null; } }
            }
            System.out.printf("    (dinner) %s: %.0f s, %.0f m, stood still %.0f s; shelf %d; %s; pot $%d to $%d%n", n.name, g.time - t0, far, slow, c.grub.left(s.op), c.grub.told, had, c.ledger.balance(pot));
            Npc mate = null; int shelf = c.grub.left(s.op); for (long id : s.op.staff) if (id != n.id && g.actor(id) instanceof Npc o && o.alive && s.holds(o.x, o.z) && s.op.graft(o) && lens(o) != null) mate = o;
            if (mate != null) {
                mate.hunger = .75f; boolean ate = false; double t1 = g.time;
                while (!ate && g.time - t1 < 90) { t.frames(10); ate = c.grub.left(s.op) < shelf; }
                if (ate) for (int j = 0; j < 4; j++) { t.frames(40); float[] v = lens(mate); if (v != null) { g.reviewCam = v; t.shot("mate-" + s.op.operator.name().toLowerCase() + "-" + j); g.reviewCam = null; } }
                System.out.printf("    (dinner) %s ate from the crate: %s, shelf %d to %d%n", mate.name, ate, shelf, c.grub.left(s.op)); t.need("somebody else eats from it", ate);
            } else t.need("somebody else about to eat from it", false);
            t.need("bought it and carried it", carried); t.need("back, and it's in the crate", c.grub.home > home && c.grub.left(s.op) >= 2); t.need("the club paid", c.ledger.balance(pot) < had); t.need("the books balance", c.ledger.reconcile() == null);
        }
        t.need("there's a club to follow (" + want + ")", went > 0);
        core.run("invisible", true); core.run("immortal", true);
    }
    /** Saves from before the shops took people on: who had to move away for them, and had the player ever heard of them? */
    @SuppressWarnings("unchecked") static void oldTown() {
        for (String f : System.getenv().getOrDefault("OLD_SAVES", "build/rebuild.json").split(",")) {
            t.section("Howard's old town: " + f); var file = java.nio.file.Path.of(f); Map<String, Object> root; String raw;
            try { raw = java.nio.file.Files.readString(file); root = (Map<String, Object>) astratto.util.Json.parse(raw); } catch (Exception e) { t.need("it reads: " + e, false); continue; }
            t.need("it loads", new rpg.SaveSystem(g).load(file)); var P = c.population;
            System.out.printf("    (old) %d residents by name, %d living, %d free, moved away %d, not taken on %s%n", dark.ai.Residents.IDS.size(), P.living(), P.vacancies(), P.movedAway.size(), P.notTakenOn);
            // the shelves are his, not a new town's. Only a save from before people did their own shopping gets any help
            if (((Map<String, Object>) root.get("city")).containsKey("trade")) { int off = 0; for (var e : ((Map<String, Object>) ((Map<String, Object>) ((Map<String, Object>) root.get("city")).get("stores")).get("stores")).entrySet()) if (c.stores.get(e.getKey()) != null) for (var q : ((Map<String, Object>) ((Map<String, Object>) e.getValue()).get("qty")).entrySet()) if (c.stores.get(e.getKey()).stock(q.getKey()) != ((Number) q.getValue()).intValue()) off++; System.out.println("    (old) shelves on loading: " + shelves()); t.need("the shelves are the way he left them (" + off + " lines off)", off == 0); }
            t.need("five hundred, no more", P.living() + P.vacancies() == P.capacity && P.living() <= P.capacity);
            var city = (Map<String, Object>) root.get("city"); int named = 0;
            for (long id : P.movedAway) { var v = P.visitors.get(id); StringBuilder in = new StringBuilder(); for (var e : city.entrySet()) if (astratto.util.Json.write(e.getValue()).contains("" + id)) in.append(' ').append(e.getKey()); for (var e : root.entrySet()) if (!e.getKey().equals("city") && astratto.util.Json.write(e.getValue()).contains("" + id)) in.append(" /").append(e.getKey());
                boolean fine = !g.rememberedNames.containsKey(id) && !c.relations.dealtWith(id, c.me); for (String s : new String[]{"relations", "phone", "contracts", "tasks", "law", "enforcement", "leads", "forensics", "recovery", "remains", "social", "profile", "leases"}) if (in.toString().contains(" " + s + " ") || in.toString().endsWith(" " + s)) fine = false; for (var e : c.ledger.log()) { String both = e.from() + "|" + e.to(); if (both.contains("res:" + id + ":") && both.contains("res:" + c.me + ":")) fine = false; } var card = c.roles.member(id); if (!card.records.isEmpty() || !card.approval.isEmpty()) fine = false; for (Object o : (List<Object>) ((Map<String, Object>) root.get("state")).getOrDefault("log", List.of())) { var e = (Map<String, Object>) o; long a = ((Number) e.get("actor")).longValue(), b = ((Number) e.get("subject")).longValue(); if (a == id && b == c.me || a == c.me && b == id) fine = false; } if (!fine) named++;
                System.out.printf("    (old) %s (%s) moved away; the save mentions them in:%s; id %d%n", v.name, v.category, in, id); }
            t.need("nobody who left was anybody to the player", named == 0); t.need("nobody who left lived here", P.movedAway.stream().noneMatch(id -> P.visitors.get(id).category == dark.ai.Population.Category.LOCAL)); t.need("everybody who works here still does", P.notTakenOn.isEmpty() && dark.ai.Residents.IDS.size() == 88);
            Map<String, Long> bed = new HashMap<>(); int shared = 0, poor = 0; for (var e : dark.ai.Residents.IDS.entrySet()) if (g.actor(e.getValue()) instanceof Npc n && n.routine != null) { if (n.routine.home != null && bed.put(n.routine.home + n.routine.bedName, n.id) != null) shared++; if (!c.ledger.has(dark.econ.Money.pocket(n.id))) poor++; }
            for (var v : P.visitors.values()) if (!v.archived && g.actor(v.id) instanceof Npc n && n.routine != null && n.routine.home != null && bed.put(n.routine.home + n.routine.bedName, n.id) != null) shared++;
            int odd = 0; for (var p : dark.Data.list(dark.Data.root(), "residents")) { Long id = dark.ai.Residents.IDS.get(dark.Data.str(p, "key", "")); var r = dark.role.Roles.Role.parse(dark.Data.str(p, "role", "CIVILIAN")); if (id != null && r != null && r != dark.role.Roles.Role.CIVILIAN && c.roles.record(id, r) == null) { odd++; System.out.println("    (old) " + p.get("name") + " isn't " + r + " any more"); } }
            t.need("everybody still is what they are (" + odd + " aren't)", odd == 0);
            t.need("a bed each (" + shared + " shared)", shared == 0); t.need("and somewhere to keep their money (" + poor + " without)", poor == 0); t.need("the money still adds up", c.ledger.reconcile() == null);
            Set<Long> before = new TreeSet<>(); for (Npc n : g.npcs) before.add(n.id); long money = c.ledger.internalTotal(); var again = java.nio.file.Path.of("build", "old-town-again.json");
            t.need("saved and loaded again", new rpg.SaveSystem(g).save(again) && new rpg.SaveSystem(g).load(again)); Set<Long> after = new TreeSet<>(); for (Npc n : g.npcs) after.add(n.id);
            t.need("same people, same money, nobody else leaves (" + before.size() + ", " + after.size() + ")", before.equals(after) && money == c.ledger.internalTotal() && P.movedAway.isEmpty()); t.frames(60);
        }
        if (!"1".equals(System.getenv("OLD_KNOWN"))) return;
        t.section("Howard's old town: the player knows every last one of them");
        try { var root = (Map<String, Object>) astratto.util.Json.parse(java.nio.file.Files.readString(java.nio.file.Path.of(System.getenv("OLD_SAVES").split(",")[0]))); List<Object> all = new ArrayList<>(c.population.visitors.keySet()); for (Object row : (List<Object>) ((Map<String, Object>) ((Map<String, Object>) root.get("city")).get("population")).get("visitors")) all.add(((List<Object>) row).get(0)); root.put("probe", all);
            var file = java.nio.file.Path.of("build", "old-town-known.json"); java.nio.file.Files.writeString(file, astratto.util.Json.write(root)); t.need("it loads", new rpg.SaveSystem(g).load(file)); } catch (Exception e) { t.need("it reads: " + e, false); }
        System.out.println("    (old) moved away " + c.population.movedAway.size() + ", not taken on " + c.population.notTakenOn); t.need("then nobody leaves and nobody's taken on", c.population.movedAway.isEmpty() && c.population.notTakenOn.size() == 8 && dark.ai.Residents.IDS.size() == 80 && c.population.living() <= c.population.capacity && dark.ai.Residents.IDS.containsKey("teller"));
        t.need("and an ordinary save after that has all of them back", new rpg.SaveSystem(g).load(java.nio.file.Path.of(System.getenv("OLD_SAVES").split(",")[0])) && dark.ai.Residents.IDS.size() == 88 && c.population.notTakenOn.isEmpty() && g.actor(dark.ai.Residents.id("cook4")) instanceof Npc k && k.routine != null);
    }
    private static final Map<Long, Integer> nights = new HashMap<>(), bareNights = new HashMap<>();
    private static Set<Long> lastOut = new HashSet<>();
    /** The whole census: who there is, what they're down as, where, and whether anybody's living their day for them. */
    static void whoLives() {
        t.section("Howard's census"); Map<String, int[]> kind = new TreeMap<>(), where = new TreeMap<>(), work = new TreeMap<>(); int all = 0, housed = 0, bedless = 0; long cash = 0;
        for (double h : new double[]{8, 13, 19}) { CityChecksEvents.hour(h); t.frames(30); Map<String, Integer> out = new TreeMap<>(); for (var v : c.population.visitors.values()) if (!v.archived && v.active) out.merge(v.category.name(), 1, Integer::sum); Set<Long> here = new HashSet<>(); for (var v : c.population.visitors.values()) if (!v.archived && v.active) here.add(v.id); int same = 0; for (long id : here) if (lastOut.contains(id)) same++; System.out.printf("    (who) at %.0f:00 out and about: %s, wanted %d, %d of them were out last time too%n", h, out, c.population.lastTarget, same); lastOut = here; }
        for (var v : c.population.visitors.values()) {
            if (v.archived || !(g.actor(v.id) instanceof Npc n) || !n.alive) continue; all++; int on = v.active ? 0 : 1; cash += worth(n);
            kind.computeIfAbsent(v.category.name(), k -> new int[2])[on]++; var p = DevCity.placeOrNull(v.zone); where.computeIfAbsent(v.category + " " + (p == null ? v.zone : p.use.name().toLowerCase()), k -> new int[2])[on]++;
            if (v.category == dark.ai.Population.Category.LOCAL) { if (n.routine == null) bedless++; else { if (n.routine.home != null) housed++; var j = DevCity.placeOrNull(n.routine.postPlace); work.computeIfAbsent(n.routine.title + " at a " + (j == null ? "?" : j.use.name().toLowerCase()), k -> new int[2])[on]++; } }
        }
        System.out.printf("    (who) named residents %d, soldiers %d, ambulance %d, the rest %d; everybody %d%n", dark.ai.Residents.IDS.size(), c.military.size(), c.ems.hired(), all, c.population.living());
        for (var e : kind.entrySet()) System.out.printf("    (who) %s: %d out now, %d not%n", e.getKey(), e.getValue()[0], e.getValue()[1]); for (var e : where.entrySet()) System.out.printf("    (who)   %s: %d out, %d not%n", e.getKey(), e.getValue()[0], e.getValue()[1]);
        for (var e : work.entrySet()) System.out.printf("    (who)   works as %s: %d%n", e.getKey(), e.getValue()[0]); System.out.printf("    (who) locals out with a home %d, locals in with no routine %d; they hold $%d between them%n", housed, bedless, cash);
        t.need("everybody's counted", all > 100);
    }
    private static String clock() { double h = g.state.hourOfDay(); return String.format("%02d:%02d", (int) h, (int) (h % 1 * 60)); }
    private static String byHour(int[] h) { StringBuilder s = new StringBuilder("["); for (int i = 0; i < 24; i++) if (h[i] > 0) s.append(s.length() > 1 ? " " : "").append(i).append("h:").append(h[i]); return s.append("]").toString(); }
    private static String shelves() { StringBuilder s = new StringBuilder(); for (String k : new String[]{"store", "diner", "restaurant"}) { var st = c.stores.get(k); s.append(k).append(" ["); for (var l : st.lines.values()) if (dark.item.CityItems.NUTRITION.containsKey(l.sku)) s.append(l.sku).append(' ').append(l.qty).append("  "); s.append("] "); } return s.toString(); }
    /** Stood in doorways and on corners watching the lot of them, every frame. Doesn't ask the nudge whether it nudged. */
    static void noJumps() {
        t.section("Howard's jumps: WATCHED LIVE"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); rpg.ai.Brain.NUDGED.clear();
        double by = ((7.2 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); t.frames(60);
        Map<Long, float[]> last = new HashMap<>(); List<String> seen = new ArrayList<>(); int unseen = 0, watched = 0, frames = 0; long wall = System.nanoTime();
        for (String at : new String[]{"diner", "store", "plaza", "restaurant", "police"}) {
            var p = DevCity.placeOrNull(at); if (p == null) continue; float[] d = p.has("door") ? p.point("door") : new float[]{p.cx(), g.player.y, p.cz()};
            t.at(d[0], d[1], d[2], 0); t.frames(20); last.clear(); Set<Long> who = new HashSet<>();
            for (int f = 0; f < 720 && (System.nanoTime() - wall) / 1e9 < 85; f++) {
                g.controller.camYaw = (float) (f / 720.0 * Math.PI * 2); t.frames(1); frames++;
                for (Npc n : g.npcs) {
                    if (!n.alive || !n.loaded || n.offstage || n.dummy || n.riding != 0 || n.carriedBy != 0 || n.ragdoll != 0 || n.reacting) { last.remove(n.id); continue; }
                    float[] l = last.put(n.id, new float[]{n.x, n.y, n.z}); if (l == null) continue; boolean now = eyes(n.x, n.y, n.z); if (now) who.add(n.id);
                    if (Math.hypot(n.x - l[0], n.z - l[2]) < .35 && Math.abs(n.y - l[1]) < .9) continue;
                    if (now || eyes(l[0], l[1], l[2])) seen.add(String.format("%s %.2f m at %.0f,%.0f near the %s, %.0f m off, %s", n.name, Math.hypot(n.x - l[0], n.z - l[2]), l[0], l[2], at, Math.hypot(n.x - g.player.x, n.z - g.player.z), n.lastOutcome)); else unseen++;
                }
            }
            watched += who.size();
        }
        for (String s : seen) System.out.println("    (jump) in sight: " + s);
        rpg.ai.Brain.NUDGED.entrySet().stream().sorted((a, b) -> b.getValue()[0] + b.getValue()[1] - a.getValue()[0] - a.getValue()[1]).limit(25).forEach(e -> System.out.printf("    (jump) %s: moved unseen %d, stepped back instead %d%n", e.getKey(), e.getValue()[0], e.getValue()[1]));
        System.out.printf("    (jump) %d frames, %d people in view, %d jumps in sight, %d out of it, %.0f ms a frame%n", frames, watched, seen.size(), unseen, (System.nanoTime() - wall) / 1e6 / Math.max(1, frames));
        t.need("there were people to watch (" + watched + ")", watched > 20 && frames > 2400); t.need("nobody jumps where you can see it (" + seen.size() + ")", seen.isEmpty());
    }
    private static boolean eyes(float x, float y, float z) {
        var p = g.player; double dx = x - p.x, dz = z - p.z, d = Math.hypot(dx, dz); if (d > 100 || d > 3 && (-Math.sin(g.controller.camYaw) * dx - Math.cos(g.controller.camYaw) * dz) / d < .35) return false;
        return g.vox.sight(p.x, p.eyeY(), p.z, x, y + 1.5f, z) || g.vox.sight(p.x, p.eyeY(), p.z, x, y + .8f, z);
    }
    static void liveRoad() {
        t.section("Howard's roads: WATCHED LIVE"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        double by = ((6.9 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); Set<Long> no = new HashSet<>(); long wall = System.nanoTime(); t.frames(120); System.out.printf("    (road) %.0f ms a frame%n", (System.nanoTime() - wall) / 120e6);
        for (String what : new String[]{"along the street", "over the road"}) {
            Npc n = null; for (int k = 0; k < 30 && n == null; k++) { t.frames(20); for (Npc o : locals()) if (!no.contains(o.id) && o.alive && !o.offstage && o.goal == rpg.ai.Brain.Goal.CITY && o.real > 1 && (what.startsWith("over") ? ahead(o) : paved(o))) { n = o; break; } }
            t.need("somebody was going " + what, n != null); if (n == null) continue; no.add(n.id); int on = 0, walk = 0, roof = 0, nudged = n.nudges; CityChecksReel.film(what, astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, List.of(n), List.of());
            for (int f = 0; f < 660; f += 10) { t.frames(10); if (g.vox.navigation.roadAt((int) Math.floor(n.x), Math.round(n.y), (int) Math.floor(n.z))) on++; if (under(n) == rpg.world.Blocks.SIDEWALK) walk++; if (roofed(n)) roof++;
                if (n.nudges != nudged) { t.reel.mark("nudged"); System.out.printf("    (road) %s was nudged on at %.1f s%n", n.name, f / 60.0); nudged = n.nudges; } }
            t.cut(); System.out.printf("    (road) %s: %s, %.1f s of 11 in the road, %.1f on the pavement, %.1f under a roof%n", what, n.name, on / 6.0, walk / 6.0, roof / 6.0); t.need("out of doors the whole way", roof == 0); if (what.startsWith("along")) t.need("on the pavement, not in a bedroom", walk > 50);
        }
        g.reviewCam = null;
    }
    private static int under(Npc n) { return g.vox.block((int) Math.floor(n.x), Math.round(n.y) - 1, (int) Math.floor(n.z)); }
    private static boolean roofed(Npc n) { for (int y = Math.round(n.y) + 2; y < g.vox.sizeY(); y++) if (g.vox.solid((int) Math.floor(n.x), y, (int) Math.floor(n.z))) return true; return false; }
    /** Out on the pavement with forty metres of street to go. */
    private static boolean paved(Npc n) {
        if (n.legs == null || under(n) != rpg.world.Blocks.SIDEWALK || roofed(n)) return false; float x = n.x, z = n.z; int all = 0, on = 0;
        for (int k = Math.max(0, n.legAt); k < n.legs.length && all < 40; k++) { float[] q = rpg.ai.RuntimeNavigation.point(n.legs[k]); double d = Math.hypot(q[0] - x, q[1] - z); int s = Math.max(1, (int) d); for (int i = 0; i < s && all < 40; i++) { all++; int b = g.vox.block((int) Math.floor(x + (q[0] - x) * i / s), Math.round(q[2]) - 1, (int) Math.floor(z + (q[1] - z) * i / s)); if (b == rpg.world.Blocks.SIDEWALK || b == rpg.world.Blocks.CROSSWALK) on++; } x = q[0]; z = q[1]; }
        return all >= 40 && on >= 36;
    }
    /** From where somebody steps into the road, how far to a crosswalk (99: none about). */
    private static int crossing(float x, float y, float z) { int by = Math.round(y) - 1; for (int d = 0; d < 30; d++) for (int i = -d; i <= d; i++) for (int[] c : new int[][]{{i, d}, {i, -d}, {d, i}, {-d, i}}) if (g.vox.block((int) Math.floor(x) + c[0], by, (int) Math.floor(z) + c[1]) == rpg.world.Blocks.CROSSWALK) return d; return 99; }
    /** A road to cross in the next dozen metres of their way. */
    private static boolean ahead(Npc n) {
        if (n.legs == null) return false; float x = n.x, z = n.z; double gone = 0;
        for (int h : n.legs) { float[] q = rpg.ai.RuntimeNavigation.point(h); double d = Math.hypot(q[0] - x, q[1] - z); if (d > 12) continue; int s = Math.max(1, (int) d); for (int i = 0; i < s; i++) { int bx = (int) Math.floor(x + (q[0] - x) * i / s), bz = (int) Math.floor(z + (q[1] - z) * i / s), by = Math.round(q[2]); if (g.vox.navigation.roadAt(bx, by, bz) || g.vox.block(bx, by - 1, bz) == rpg.world.Blocks.CROSSWALK) return true; } gone += d; if (gone > 12) return false; x = q[0]; z = q[1]; }
        return false;
    }
    /** Todd's raid: Joseph loses ten seconds by one waypoint. Is it the wall, the man stood there, or me? */
    static void tightSpot() {
        t.section("Howard's tight spot: the wall or the man"); g.ui.console.core.set("ai_ignore_player", "1"); double by = ((15 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by, "a wait");
        Npc n = null, man = null; for (Npc o : g.npcs) { if (o.name.equals("Joseph Brown")) n = o; if (o.name.equals("Michael Harris")) man = o; } t.need("Joseph and Michael are about", n != null && man != null); if (n == null || man == null) return;
        System.out.println("    (tight) ground from 250,384: # solid at the feet, o at the head only, r road, . pavement and the rest");
        for (int z = 384; z < 403; z++) { StringBuilder b = new StringBuilder("      " + z + " "); for (int x = 250; x < 270; x++) b.append(g.vox.solid(x, 4, z) ? '#' : g.vox.solid(x, 5, z) ? 'o' : g.vox.navigation.roadAt(x, 4, z) ? 'r' : '.'); System.out.println(b); }
        for (var o : g.objects.all()) if (Math.hypot(o.x - 258, o.z - 392) < 11) System.out.printf("      %s %s at %.2f,%.2f%n", o.getClass().getSimpleName(), o instanceof rpg.objects.Furniture q ? q.kind.title : "", o.x, o.z);
        double[] took = new double[3];
        for (int run = 0; run < 3; run++) {
            g.teleport(n, 252.5f, 4, 386.5f); g.teleport(man, run == 0 ? 300 : 258.1f, 4, run == 0 ? 440 : 391.7f); n.legs = null; n.hasGoalPos = false; n.routeBook.routes.clear(); n.held = 0; n.goalRest.clear(); n.roundAt = run == 2 ? 1e9 : 0;
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, 285.4f, 421.8f, Float.NaN, true, g.time + 60, "sent"); n.duty.y = 4; n.nextThink = 0; double from = g.time, slow = 0, far = 0; int f = 0; rpg.ai.Brain.lookNs = rpg.ai.Brain.looks = 0; String way = ""; StringBuilder b = new StringBuilder();
            for (; f < 1500 && Math.hypot(n.x - 285.4, n.z - 421.8) > 1.6; f++) {
                if (run > 0) g.teleport(man, 258.1f, 4, 391.7f); float wx = n.x, wz = n.z; t.frames(1); far += Math.hypot(n.x - wx, n.z - wz); if (n.real < 1) slow += 1 / 60.0;
                if (f > 40 && f < 900 && f % 9 == 0 && n.real < 2.5) System.out.printf("      %.1f s %.2f,%.2f going %.1f wants %.1f held %.1f heading for %.1f,%.1f leg %d stuck %b stalls %d nudges %d \"%s\"%n", f / 60.0, n.x, n.z, n.real, n.told, n.held, n.gx, n.gz, n.legAt, n.stuck, n.stalls, n.nudges, n.lastOutcome);
                if (f == 40 && n.legs != null) { StringBuilder w = new StringBuilder(); for (int h : n.legs) { float[] q = rpg.ai.RuntimeNavigation.point(h); w.append(String.format(" %.1f,%.1f", q[0], q[1])); } way = w.toString(); }
                if (f % 60 == 0 && f < 900) b.append(String.format(" %.1f,%.1f(%.1f)", n.x, n.z, n.real));
            }
            took[run] = g.time - from; System.out.printf("    (tight) covered %.1f m, %.2f m/s; the whole town's looking ahead costs %.3f ms a frame, %.1f looks%n", far, far / took[run], rpg.ai.Brain.lookNs / 1e6 / f, rpg.ai.Brain.looks / (double) f); System.out.printf("    (tight) %s: %.1f s, %.1f s of it under 1 m/s, ended %.1f m off, \"%s\"%n      way%s%n      went%s%n", run == 0 ? "nobody there" : run == 1 ? "Michael there" : "Michael there, no stepping round", took[run], slow, Math.hypot(n.x - 285.4, n.z - 421.8), n.lastOutcome, way, b);
            n.duty = null; t.frames(5);
        }
        n.roundAt = 0; t.need("a man stood there costs him under two seconds", took[1] < took[0] + 2);
    }
    /** Knock somebody off a chair. The chair doesn't get to stay his. */
    static void seatFreed() {
        t.section("Howard's benches: knocked off it, somebody else can have it"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        Npc n = null; int tried = 0;
        for (var q : g.objects.furniture) { if (n != null || tried > 12) break; if (q.kind != rpg.objects.Furniture.Kind.CHAIR || q.sitter != 0 || !q.exists()) continue; tried++;
            Npc o = null; for (Npc p : locals()) if (p.alive && p.loaded && !p.offstage && !p.seated && !p.reacting && p.riseSince < 0 && p.duty == null && (o == null || Math.hypot(p.x - q.x, p.z - q.z) < Math.hypot(o.x - q.x, o.z - q.z))) o = p;
            if (o == null) break; float[] by = g.ai.brain.seating.beside(q); if (by == null) continue;
            for (int k = 0; k < 300; k++) { if (!o.seated) g.teleport(o, by[0], q.floor, by[1]); if (g.ai.brain.seating.sitOn(o, q) && o.seatDown && g.time - o.seatSince > 2.5) { n = o; break; } t.frames(1); } }
        t.need("somebody was sat on a chair", n != null); if (n == null) return;
        var f = (rpg.objects.Furniture) g.objects.get(n.seatFurniture); float sx = n.standX, sz = n.standZ, sy = n.seatY;
        g.reactions.knockDown(n, (float) Math.cos(n.yaw), (float) -Math.sin(n.yaw), 110, n.x, n.y + 1.1f, n.z); t.frames(20);
        t.need("he's in Jon's hands (" + n.name + ")", n.reacting && n.ragdoll != 0); t.need("he's let go of it", !n.seated && n.seatFurniture == 0);
        t.frames(60); t.need("the chair's nobody's", f.sitter == 0);
        Npc o = null; for (Npc p : locals()) if (p != n && p.alive && p.loaded && !p.offstage && !p.seated && !p.reacting && p.riseSince < 0 && p.duty == null && (o == null || p.distTo(n) < o.distTo(n))) o = p;
        t.need("somebody else about", o != null); if (o == null) return; boolean in = false;
        for (int k = 0; k < 240 && !in; k++) { if (!o.seated) g.teleport(o, sx, sy, sz); in = g.ai.brain.seating.sitOn(o, f) && o.seated; t.frames(1); }
        t.need(o.name + " takes the chair", in && f.sitter == o.id); int stuck = 0;
        for (var q : g.objects.all()) if (q instanceof rpg.objects.Furniture s) for (long who : s.holders()) if (!(who == g.player.id && c.smart.sitting.on() == s) && !(g.actor(who) instanceof Npc w && w.alive && (w.seatFurniture == s.id || s.pull < .99f && s.kind == rpg.objects.Furniture.Kind.CHAIR))) { stuck++; System.out.printf("    (seat) %s %d is held by %s, who isn't on it%n", s.kind, s.id, g.actor(s.sitter) instanceof Npc w ? w.name + (w.alive ? "" : ", dead") : "nobody"); }
        t.need("no seat's held by somebody who isn't on it", stuck == 0);
    }
    /** A stool in the diner, a bench, a chair: walks up, sits, eats, gets up, leaves. He's given his dinner and left to it. */
    static void sitFilm() {
        t.section("Howard's benches: sitting down and getting up, ON FILM"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        double by = ((12.5 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); t.frames(60);
        for (var kind : new rpg.objects.Furniture.Kind[]{rpg.objects.Furniture.Kind.STOOL, rpg.objects.Furniture.Kind.BENCH, rpg.objects.Furniture.Kind.CHAIR}) {
            Npc n = null; rpg.objects.Furniture f = null; int tried = 0;
            for (var q : List.copyOf(g.objects.furniture)) {
                if (n != null || tried > 10) break; if (q.kind != kind || q.seatedOn(g) != 0 || !q.exists() || kind == rpg.objects.Furniture.Kind.STOOL && !DevCity.place("diner").inside(q.x, q.z)) continue; float[] in = g.ai.brain.seating.beside(q); if (in == null) continue;
                float[] from = null; for (int k = 0; k < 16 && from == null; k++) { float x = in[0] + (float) Math.sin(k * .3927) * 3.5f, z = in[1] + (float) Math.cos(k * .3927) * 3.5f, y = g.vox.navigation.standY(x, q.floor, z); if (Float.isFinite(y) && Math.abs(y - q.floor) < .1f && g.vox.navigation.validLeg(x, y, z, in[0], y, in[1], d -> true)) from = new float[]{x, y, z}; }
                if (from == null) continue; tried++; t.at(from[0] + 5, from[1], from[2] + 5, 0); t.frames(20);
                Npc o = null; for (Npc p : locals()) if (p.alive && p.loaded && !p.offstage && !p.seated && !p.reacting && p.riseSince < 0 && p.duty == null && p.routine.schedule != Routine.Schedule.PATROL && (o == null || Math.hypot(p.x - q.x, p.z - q.z) < Math.hypot(o.x - q.x, o.z - q.z))) o = p;
                if (o == null) break; g.teleport(o, from[0], from[1], from[2]); o.hunger = .2f; n = o; f = q;
            }
            String what = "a " + kind.name().toLowerCase(); t.need("somebody and " + what + " to sit on", n != null); if (n == null) continue;
            CityChecksReel.film("sits on " + what, astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, List.of(n), List.of());
            n.routine.beatSeat = f.id; n.routine.beatX = Float.NaN; n.routine.eatingUntil = g.time + 14; n.nextThink = 0; boolean sat = false, down = false, up = false; float lx = n.x, lz = n.z; double most = 0; int at = 0;
            for (int k = 0; k < 1500 && !(up && k > at + 90); k++) {
                t.frames(1); double v = Math.hypot(n.x - lx, n.z - lz) * 60; lx = n.x; lz = n.z; if (n.seated || n.riseSince >= 0) most = Math.max(most, v);
                if (n.seated && !sat) { sat = true; t.reel.mark("starts to sit"); } if (n.seatDown && !down) { down = true; t.reel.mark("sat"); System.out.printf("    (sit) %s down %.1f s in%n", n.name, k / 60.0); }
                if (sat && !n.seated && n.riseSince < 0 && !up) { up = true; at = k; t.reel.mark("up"); System.out.printf("    (sit) %s up %.1f s in%n", n.name, k / 60.0); }
            }
            t.cut(); t.need(n.name + " sat on " + what + " and got up again" + (down ? "" : ": " + n.lastOutcome), down && up); t.need(String.format("no faster than a walk (%.1f m/s at most)", most), most < 2.2);
        }
        g.reviewCam = null;
    }
    /** Everybody who sits down or gets up while we watch: how far off the seat they were when they started. */
    static void seatStarts() {
        t.section("Howard's benches: who's let sit, and from how far"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        Map<Long, float[]> was = new HashMap<>(); Map<Long, Boolean> sat = new HashMap<>(); Map<Long, float[]> last = new HashMap<>(); Map<Long, String> slid = new TreeMap<>(); int sits = 0, far = 0, rises = 0, farUp = 0; float worst = 0; rpg.ai.Seating.trace = true; long wall = System.nanoTime();
        for (int f = 0; f < 2400; f++) {
            t.frames(1);
            for (Npc n : g.npcs) {
                if (n.offstage || !n.alive || !n.loaded) { sat.remove(n.id); last.remove(n.id); continue; }
                float[] l = last.put(n.id, new float[]{n.x, n.z}); double v = l == null || !n.seated && n.riseSince < 0 ? 0 : Math.hypot(n.x - l[0], n.z - l[1]) * (g.ai.farAway(n) ? 15 : 60);   // far off they move every fourth frame, four frames' worth
                if (v > 2.2) slid.merge(n.id, String.format("%s %.1f m/s at %.1f s, %s", n.name, v, f / 60.0, n.seated ? "sitting down" : "getting up"), (p, q) -> p);
                Boolean b = sat.put(n.id, n.seated); if (b == null || b == n.seated) { was.put(n.id, new float[]{n.x, n.z}); continue; }
                float[] p = was.getOrDefault(n.id, new float[]{n.x, n.z}); was.put(n.id, new float[]{n.x, n.z}); boolean down = n.seated;
                double d = down ? Math.hypot(n.standX - n.seatX, n.standZ - n.seatZ) : Math.hypot(n.standX - n.riseFromX, n.standZ - n.riseFromZ); if (!Double.isFinite(d)) continue;
                var s = down ? g.objects.get(n.seatFurniture) : null; if (down) { sits++; if (d > 1.6) far++; } else { rises++; if (d > 1.6) farUp++; } worst = Math.max(worst, (float) d);
                if (d > 1.2) System.out.printf("    (seat) %.1f s %s %s %.2f m%s, %s, \"%s\", at %.1f %.1f%n", f / 60.0, n.name, down ? "sat from" : "got up to", d, s instanceof rpg.objects.Furniture q ? " " + q.kind : "", n.routine == null ? n.goal : n.routine.doing, n.lastOutcome, p[0], p[1]);
            }
        }
        rpg.ai.Seating.trace = false;
        System.out.printf("    (seat) %d sat, %d of them from over 1.6 m; %d got up, %d of them over 1.6 m; worst %.2f m; %.0f ms a frame%n", sits, far, rises, farUp, worst, (System.nanoTime() - wall) / 2400e6);
        t.need("enough of them sat down to judge", sits >= 5); for (String w : slid.values()) System.out.println("    (seat) slid: " + w); t.need("nobody starts from across the street", far == 0 && farUp == 0); t.need("nobody goes on or off a seat faster than a walk", slid.isEmpty());
    }
    /** Somebody out of doors with a way to go. */
    private static Npc commuter(Set<Long> no) {
        Npc n = null;
        for (int k = 0; k < 40 && n == null; k++) {
            t.frames(30); Npc o = null; for (Npc q : locals()) if (!no.contains(q.id) && q.alive && !q.offstage && q.goal == rpg.ai.Brain.Goal.CITY && q.real > 1 && off(q, want(q)) > 40 && !roofed(q)) { o = q; break; }
            if (o == null) continue; no.add(o.id); t.at(o.x + 9, o.y, o.z + 9, 0); t.frames(40); if (o.real > 1 && off(o, want(o)) > 25 && !roofed(o)) n = o; else System.out.println("    (walk) lost " + o.name + ": " + o.lastOutcome);
        }
        return n;
    }
    /** A body in the way, then pulling up, then setting off. All of it on film. */
    static void liveRound() {
        t.section("Howard's walk: round somebody, stopping, starting"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        double by = ((6.9 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); Npc n = commuter(new HashSet<>());
        t.need("somebody was on their way", n != null); if (n == null) return;
        dark.ai.CityLifeAccess.pace(1); n.pace = 1; Npc wall = null; for (Npc o : locals()) if (o != n && o.alive && o.loaded && o.duty == null && o.seatFurniture == 0 && o.distTo(n) > 12 && (wall == null || o.distTo(n) < wall.distTo(n))) wall = o;
        if (wall != null) {
            float wx = n.x - (float) Math.sin(n.yaw) * 2.2f, wz = n.z - (float) Math.cos(n.yaw) * 2.2f; double most = 0, x = n.x, z = n.z; g.teleport(wall, wx, n.y, wz);
            CityChecksReel.film("round", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, List.of(n), List.of(wall));
            for (int f = 0; f < 360; f++) { g.teleport(wall, wx, n.y, wz); t.frames(1); most = Math.max(most, n.held); }
            double on = Math.hypot(n.x - x, n.z - z); t.need(String.format("somebody stood in the way gets walked round (%.1f m on, held up %.1f s)", on, most), on > 5);
        }
        CityChecksReel.film("stop and start", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, List.of(n), List.of()); t.frames(60);
        System.out.println("    (walk) before " + pull(n, 6)); dark.ai.CityLifeAccess.pace(.02f); n.pace = .02f; t.reel.mark("pulls up"); System.out.println("    (walk) stop " + pull(n, 24)); t.frames(30);
        dark.ai.CityLifeAccess.pace(1); n.pace = 1; t.reel.mark("sets off"); System.out.println("    (walk) start " + pull(n, 30)); t.frames(40); t.cut(); dark.ai.CityLifeAccess.pace(Float.NaN); g.reviewCam = null;
    }
    /** Speed every third frame, and the sharpest change in it. */
    private static String pull(Npc n, int frames) {
        StringBuilder b = new StringBuilder(); double was = n.told, hard = 0;
        for (int f = 0; f < frames; f += 3) { double s = g.time; t.frames(3); hard = Math.max(hard, Math.abs(n.told - was) / Math.max(1e-3, g.time - s)); was = n.told; b.append(String.format(" %.2f", n.told)); }
        return n.name + b + String.format(" | sharpest %.1f m/s2", hard);
    }
    /** One commuter, side on: the old pace, their own, walked into somebody's back both ways round, pulling up, setting off. */
    static void liveWalk() {
        t.section("Howard's walk: one person, side on, WATCHED LIVE"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        double by = ((6.9 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); Npc n = null; Set<Long> no = new HashSet<>();
        double[] far = locals().stream().mapToDouble(o -> o.routine.walk * 60).sorted().toArray(); System.out.printf("    (walk) minutes to work: middle %.0f, nine in ten under %.0f, longest %.0f%n", far[far.length / 2], far[far.length * 9 / 10], far[far.length - 1]);
        n = commuter(no);
        t.need("somebody was on their way to work", n != null); if (n == null) return;
        dark.ai.CityLifeAccess.pace(g.cfg.walkSpeed / g.cfg.npcWalk); n.pace = g.cfg.walkSpeed / g.cfg.npcWalk; t.frames(20); int fast = strip("old", n, 9);
        dark.ai.CityLifeAccess.pace(1); n.pace = 1; t.frames(20); int own = strip("own", n, 9); float slid = worst;
        t.need(String.format("feet stay where they're put (%.0f cm)", slid * 100), slid < .06); dark.ai.CityLifeAccess.pace(Float.NaN);
        g.reviewCam = null; t.need("they were really walking in it (" + fast + ", " + own + " of 9)", fast >= 8 && own >= 8);
    }
    private static Npc spot(java.util.function.Predicate<Npc> like, Set<Long> had) {
        Npc best = null; double bd = 1e9;
        for (Npc n : g.npcs) if (n.alive && n.loaded && !n.offstage && !had.contains(n.id) && n.routine != null && like.test(n) && n.distTo(g.player) < bd && seatFor(n, 4.2f) != null) { bd = n.distTo(g.player); best = n; }
        if (best != null) had.add(best.id); return best;
    }
    /** Noon on a bench. A walker, a chat, somebody sat down, a shop, a crew in their yard. */
    static void liveWatch() {
        t.section("Howard's bench: WATCHED LIVE at eye height, every frame drawn"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        double by = ((12.2 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); float[] p = DevCity.place("plaza").point("gather"); t.at(p[0], p[1], p[2], 0); t.frames(600);
        Set<Long> had = new HashSet<>(); int got = 0;
        record Look(String what, java.util.function.Predicate<Npc> who) {}
        for (Look k : List.of(new Look("walker", n -> Math.hypot(n.vx, n.vz) > 1 && n.goal == rpg.ai.Brain.Goal.CITY), new Look("walker2", n -> Math.hypot(n.vx, n.vz) > 1 && n.routine.visitor != null),
                new Look("chat", n -> n.socialPartner != 0 || n.routine.doing != null && n.routine.doing.startsWith("talking with")), new Look("sat", n -> n.seatFurniture != 0),
                new Look("work", CityChecksMonth::working), new Look("yard", n -> c.compounds.of(n.id) != null))) {
            Npc n = spot(k.who, had); if (n == null) { System.out.println("    (watch) nobody to see for " + k.what); continue; }
            if (film(k.what, n, 9)) got++; t.frames(60);
        }
        t.need("something of everything was filmed (" + got + " of 6)", got == 6);
    }
    /** One turf fight, start to finish, from across the street. */
    static void liveTurf() {
        t.section("Howard's turf fight: WATCHED LIVE at eye height"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        double by = ((18.9 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); c.factionOps.skirmishDay = -1;
        Npc mark = (Npc) g.actor(dark.ai.Residents.id("gangLeader")); t.at(mark.x + 6, mark.y, mark.z + 6, 0);
        double t0 = g.time; var live = c.factionOps.live; Set<String> filmed = new HashSet<>(); Map<Long, String> last = new HashMap<>(); double over = -1;
        while (g.time - t0 < 170 && (over < 0 || g.time - over < 8)) {
            t.frames(15); var now = c.factionOps.live; if (now != null) live = now; if (live == null) continue;
            List<Long> all = new ArrayList<>(live.crew); all.addAll(live.opponents); Npc lead = (Npc) g.actor(live.crew.get(0)), them = (Npc) g.actor(live.opponents.get(0));
            for (long id : all) if (g.actor(id) instanceof Npc n) { String a = n.goal + " | " + n.lastOutcome + (n.fightTarget != 0 ? " | fighting " + g.nameOf(n.fightTarget) : "") + (n.speech == null ? "" : " | says \"" + n.speech + "\""); if (!a.equals(last.put(id, a))) System.out.printf("    (turf) %5.1f %s at %.0f,%.0f hp %.0f, %.0f m from %s: %s%n", g.time - t0, n.name, n.x, n.z, (double) n.hp, n.distTo(live.crew.contains(id) ? them : lead), live.crew.contains(id) ? them.name : lead.name, a); }
            if (now == null && over < 0) { over = g.time; System.out.printf("    (turf) %5.1f over: %s%n", g.time - t0, c.factionOps.log.get(c.factionOps.log.size() - 1)); if (filmed.add("after")) film("turf-after", lead, 9); continue; }
            double d = lead.distTo(them);
            if (d < 60 && d > 14 && filmed.add("walk")) film("turf-walk", lead, 9);
            if (lead.fightTarget != 0 && filmed.add("words")) film("turf-words", lead, 12);
            else if (lead.fightTarget != 0 && filmed.contains("words") && filmed.add("fight")) film("turf-fight", lead, 18);
            if (lead.fightTarget != 0 && filmed.contains("fight") && !filmed.contains("crowd")) { Npc by2 = null; for (Npc o : g.npcs) if (o.alive && o.loaded && !all.contains(o.id) && o.distTo(lead) < 22 && (by2 == null || o.distTo(lead) < by2.distTo(lead)) && seatFor(o, 4.2f) != null) by2 = o; if (by2 != null && filmed.add("crowd")) film("turf-bystander", by2, 9); }
        }
        t.need("there was a turf fight to watch " + filmed, live != null && filmed.contains("words")); t.need("nobody above a soldier turned up for it", live == null || live.crew.stream().allMatch(id -> c.roles.record(id, dark.role.Roles.Role.MAFIA) == null || c.roles.record(id, dark.role.Roles.Role.MAFIA).rank <= 1));
    }

    /** The same stretch of two days: one with everybody walking about, one skipped. They'd better come out alike. */
    static void sameDay() {
        List<Watch> a = live("Same hours, first day", 11.5, 110); double m = (g.state.hourOfDay() - 11.5) * 60;
        double hungerLive = 0, moneyLive = 0; Map<Long, String> place = new HashMap<>(); int n0 = 0;
        for (Watch w : a) { hungerLive += w.n.hunger; moneyLive += worth(w.n) - w.cash; place.put(w.n.id, where(w.n)); n0++; }
        double by = ((11.5 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by, "a night of it"); t.frames(3);
        Map<Long, Long> cash = new HashMap<>(); for (Watch w : a) cash.put(w.n.id, worth(w.n)); g.advanceTime(m, "a night of it"); t.frames(3);
        double hunger = 0, money = 0; int same = 0, dueLive = 0, dueFast = 0; for (Watch w : a) { hunger += w.n.hunger; money += worth(w.n) - cash.get(w.n.id); if (where(w.n).equals(place.get(w.n.id))) same++; if (place.get(w.n.id).equals("where they should be")) dueLive++; if (where(w.n).equals("where they should be")) dueFast++; }
        System.out.printf("    (month) %.0f minutes, live then skipped: hunger %.2f / %.2f, money each $%.0f / $%.0f, at their post %d / %d of %d, same place %d%n", m, hungerLive / n0, hunger / n0, moneyLive / n0, money / n0, dueLive, dueFast, n0, same);
        t.need("skipped or lived, they're about as hungry", Math.abs(hungerLive - hunger) / n0 < .15); t.need("skipped or lived, they're about as well off", Math.abs(moneyLive - money) / n0 < 25);
        t.need("skipped or lived, they end up in the same sort of place (" + same + " of " + n0 + ")", same >= n0 * .85);
    }
    private static String where(Npc n) { float[] w = want(n); return w == null ? "out" : off(n, w) < 12 ? "where they should be" : "somewhere else"; }
    private static int due(Routine r, int from, int days) { int k = 0; for (int d = 0; d < days; d++) if (!r.rests(from + d)) k++; return k; }
    private static void trace(Map<Long, Map<String, Long>> why, String account, String reason, long amount) {
        if (!account.matches(".*:\\d{3,}(:.*)?")) return;
        var m = java.util.regex.Pattern.compile("(\\d{3,})").matcher(account); if (!m.find()) return;
        String k = reason.startsWith("sale") || reason.startsWith("sales tax") ? "meals and shopping" : reason.startsWith("purchase") ? (reason.contains("groceries") ? "groceries" : reason.contains("dinner") ? "dinners" : "clothes") : reason; if (k.equals("cash from the bank")) return;
        why.computeIfAbsent(Long.parseLong(m.group(1)), q -> new TreeMap<>()).merge(k, amount, Long::sum);
    }
    private static long ext(String id) { return c.ledger.externalOut(id); }
    private static String first(List<String> l) { return l.size() + (l.isEmpty() ? "" : " " + l.subList(0, Math.min(8, l.size()))); }
}
