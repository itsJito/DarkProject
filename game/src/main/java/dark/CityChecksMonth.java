package dark;

import static dark.CityChecks.*;

import dark.ai.Elapsed;
import dark.ai.Routine;
import dark.econ.Money;
import dark.econ.Tax;
import dark.world.DevCity;
import java.util.*;
import rpg.ai.Npc;

/** Does anybody in this town have a life. CITY_ONLY=cityMonth,liveMorning,liveNine,liveLunch,liveEvening,liveNight,liveWatch,liveWalk,liveTurf,sameDay */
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
        System.out.printf("    (month) groceries $%d (%d went without), wages $%d, rent $%d, spent out $%d, crews and club took $%d, overheads $%d, arrears $%d%n", hh.groceries, hh.wentWithout, hh.wages, hh.rentPaid, hh.spent, hh.takings, hh.overheads, arrears);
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
    /** Side on, along with them, every third frame, with how fast they were really going on each one. */
    private static int strip(String what, Npc n, int shots) {
        double yx = Math.cos(n.yaw), yz = -Math.sin(n.yaw); int side = masked(n, n.x + (float) yx * 4.2f, n.z + (float) yz * 4.2f) || !g.vox.sight(n.x + (float) yx * 4.2f, n.y + 1.5f, n.z + (float) yz * 4.2f, n.x, n.y + 1, n.z) ? -1 : 1, mid = 0;
        float dx = (float) yx * 4.2f * side, dz = (float) yz * 4.2f * side; StringBuilder b = new StringBuilder(); double was = Math.hypot(n.vx, n.vz), at = g.time;
        for (int k = 0; k < shots; k++) {
            g.reviewCam = new float[]{n.x + dx, n.y + 1.65f, n.z + dz, n.x, n.y + 1, n.z}; t.shot(String.format("walk-%s-%02d", what, k)); t.frames(3);
            double v = Math.hypot(n.vx, n.vz); b.append(String.format(" %.2f(%+.0f)", v, (v - was) / Math.max(1e-3, g.time - at))); was = v; at = g.time; if (v > 1) mid++;
        }
        System.out.printf("    (walk) %s: %s, %s, speed(change/s)%s%n", what, n.name, n.routine.doing, b); return mid;
    }
    /** One commuter, side on: the old pace, their own pace, pulling up, setting off. */
    static void liveWalk() {
        t.section("Howard's walk: one person, side on, WATCHED LIVE"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1");
        double by = ((6.5 - g.state.hourOfDay()) % 24 + 24) % 24 * 60; g.advanceTime(by < 60 ? by + 1440 : by, "a night of it"); Npc n = null;
        for (int k = 0; k < 60 && n == null; k++) { t.frames(30); for (Npc o : locals()) if (o.alive && !o.offstage && o.goal == rpg.ai.Brain.Goal.CITY && Math.hypot(o.vx, o.vz) > 1 && off(o, want(o)) > 60 && seatFor(o, 4.2f) != null) { n = o; break; } }
        t.need("somebody was on their way to work", n != null); if (n == null) return;
        float[] eye = seatFor(n, 4.2f); t.at(eye[0] + (eye[0] - n.x), n.y, eye[2] + (eye[2] - n.z), 0); t.drawAll = true;
        n.pace = g.cfg.walkSpeed / g.cfg.npcWalk; t.frames(60); int fast = strip("old", n, 18);
        n.pace = 1; t.frames(60); int own = strip("own", n, 18);
        n.pace = .02f; strip("stop", n, 9); t.frames(40); n.pace = 1; strip("start", n, 9);
        t.drawAll = false; g.reviewCam = null; t.need("they were really walking in it (" + fast + ", " + own + " of 18)", fast >= 16 && own >= 16);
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
