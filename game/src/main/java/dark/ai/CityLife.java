package dark.ai;

import dark.City;
import dark.econ.Money;
import dark.econ.Stores;
import dark.econ.Trade;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.List;
import rpg.Rpg;
import rpg.ai.AiSystem;
import rpg.ai.Brain;
import rpg.ai.Npc;

/**
 * How DevCity's residents spend the parts of the day the brain's reactive layer leaves free: at their post on
 * their shift, buying a meal from a real shop's stock when hungry (paid from their own Pocket Cash; no food or money is
 * conjured), out at the square or a park of an evening, at home in bed at night. The police walk their patrol on shift.
 * Wages for a shift are paid from the employer's account into the worker's Checking; an employer that cannot pay owes it.
 */
public final class CityLife {
    private final Rpg g;
    private final City city;
    public long mealsBought, mealsRefused, wagesPaid, wagesOwed;

    public final Scenarios scenarios;
    public final PublicWorks works = new PublicWorks();
    /** The street stopping to stare at a body, an arrest, the police at work. */
    public final Onlookers onlookers;
    public CityLife(Rpg g, City city) { this.g = g; this.city = city; scenarios = new Scenarios(g,this); onlookers = new Onlookers(g); habits = new Habits(g); motives = new Motives(g); flight = new Flight(g); space = new PersonalSpace(g, city); drives = new Drives(g); wary = new Wary(g, city); quarrels = new Quarrels(g, city); aid = new Aid(g, city); lost = new LostProperty(g, city); belongings = new Belongings(g, city); reactions = new Reactions(g, city); }
    /** What people do with themselves while they stand about. */
    public final Habits habits;
    /** How scared everybody is, and what they do about it. */
    public final Flight flight;
    public final Motives motives;
    /** Fun, company or peace and quiet: what their spare time goes on. */
    public final Drives drives;
    /** Who's giving who a funny look, and why. */
    public final Wary wary;
    /** Who's had enough of the player standing on their toes. */
    public final PersonalSpace space;
    /** Who's having it out with who, and how that's going. */
    public final Quarrels quarrels;
    /** Who's on their knees next to somebody bleeding, and hasn't legged it yet. */
    public final Aid aid;
    /** Whose money's on the pavement, and who's just seen it. */
    public final LostProperty lost;
    /** The small stuff: a pane goes, somebody sprints past, it starts pissing down. */
    public final Reactions reactions;
    /** What they own and which box it's in. */
    public final Belongings belongings;

    /** The routine's goals, scored beside the brain's reactive ones (a threat, a crime to report and so on outweigh them). */
    public void score(Npc n, List<Brain.Score> s, rpg.actor.Actor threat) {
        Routine r = n.routine;
        double hour = g.state.hourOfDay();
        r.walk = Math.hypot(n.homeX - r.postX, n.homeZ - r.postZ) * ROUND / g.cfg.npcWalk * g.minuteRate() / 60;
        n.pace = pace(n, r, hour) * reactions.pace(n);
        // tiredness shows in the walk (past half-worn, a heavier carriage)
        n.weary += (Math.max(0, Math.min(1, (n.fatigue - 0.5f) * 2)) - n.weary) * 0.2f;
        if (threat != null) { r.eatingUntil = -1; return; }
        if (quarrels.in(n)) { s.add(new Brain.Score(Brain.Goal.CITY, 0.86f, "in the middle of a row")); return; }   // Simon: lunch can wait, he's not finished shouting
        if (g.time < r.eatingUntil) { s.add(new Brain.Score(Brain.Goal.CITY, 0.75f, "eating")); return; }
        // a visitor keeps no hours and no home: out and about where they came for, a meal when hungry
        if (r.visitor != null && r.schedule == Routine.Schedule.IDLE) {
            if (n.hunger > 0.55f && nextMeal(n) != null) s.add(new Brain.Score(Brain.Goal.CITY, 0.35f + n.hunger * 0.5f, "hungry: " + mealWords(n)));
            s.add(new Brain.Score(Brain.Goal.CITY, 0.3f, "visiting the " + DevCity.place(r.postPlace).name));
            if (n.social > 0.6f && g.ai.partnerFor(n) != null) s.add(new Brain.Score(Brain.Goal.SOCIALIZE, 0.25f + n.social * 0.4f, "company: " + g.ai.partnerFor(n).name));
            return;
        }
        // police on shift walk their round; the sergeant keeps the station
        boolean shift = r.onShift(hour);
        if (r.bedtime(hour)) { s.add(new Brain.Score(Brain.Goal.SLEEP, 0.7f, "bedtime (" + clock(hour) + ")")); return; }
        // someone keeping an eye on a suspect (an officer mid-warning) puts the meal off until the watch is over
        boolean watching = n.watchTarget != 0 && g.time < n.watchUntil;
        if (snackReady(n)) s.add(new Brain.Score(Brain.Goal.CITY,0.87f,"taking a snack break"));
        if (city.trade.peckish(n) && !watching && nextMeal(n) != null) s.add(new Brain.Score(Brain.Goal.CITY, 0.35f + n.hunger * 0.5f, String.format("hungry (%.0f%%): %s", n.hunger * 100, mealWords(n))));
        if (shift && r.schedule == Routine.Schedule.PATROL && city.law.patrolAllowed(n)) s.add(new Brain.Score(Brain.Goal.PATROL, 0.55f, "on patrol (" + r.title + ")"));
        else if (shift) s.add(new Brain.Score(Brain.Goal.CITY, 0.52f, "at work: " + r.title.toLowerCase() + " at the " + DevCity.place(r.postPlace).name));
        else s.add(new Brain.Score(Brain.Goal.CITY, 0.3f, "free time: " + leisureName(n)));
        // seen enough for one day. work can wait, and the park certainly can
        if (r.home != null && !n.combatant() && motives.stress(n) >= Drives.HAD_ENOUGH) s.add(new Brain.Score(Brain.Goal.HOME, 0.33f + motives.stress(n) * 0.35f, "shaken up: going home"));
        if (petty(n, hour)) s.add(new Brain.Score(Brain.Goal.CITY, 0.6f, "looking for something to pocket at the store"));
        if (n.fatigue > 0.85f) s.add(new Brain.Score(Brain.Goal.SLEEP, 0.56f, String.format("worn out (%.0f%%)", n.fatigue * 100)));
        if (n.social > 0.6f && !shift && g.ai.partnerFor(n) != null) s.add(new Brain.Score(Brain.Goal.SOCIALIZE, 0.25f + n.social * 0.4f, "company: " + g.ai.partnerFor(n).name));
    }

    /** Streets don't go as the crow flies. */
    private static final double ROUND = 1.3;
    /** For the checks: everybody at this (NaN: their own). */
    static float allAt = Float.NaN;
    /** Ours, not the design's: how brisk each one is, slower tired or strolling, quicker late. */
    private float pace(Npc n, Routine r, double hour) {
        if (!Float.isNaN(allAt)) return allAt;
        float own = .92f + .16f * (float) (Math.floorMod(n.id * 0x9E3779B97F4A7C15L >>> 21, 1000L) / 999.0);
        own *= switch (rpg.actor.Gait.Variant.of(n.id)) { case BRISK -> 1.05f; case HEAVY -> .94f; case LOOSE -> .97f; default -> 1; };
        own *= 1 - .12f * n.weary;
        boolean work = r.onShift(hour), late = work && r.schedule != Routine.Schedule.IDLE && r.workedMinutes < 5 && hour > r.hours()[0] && hour < r.hours()[0] + 4 && Math.hypot(n.x - r.postX, n.z - r.postZ) > 14;
        return Math.clamp(late ? own * 1.2f : work ? own : own * .9f, .75f, 1.3f);
    }

    /** For the checks: what's got in the way of somebody's evening, and when he last got round to it. */
    private final java.util.Map<Long, String> kept = new java.util.HashMap<>(); private final java.util.Map<Long, Double> acted = new java.util.HashMap<>();
    private void kept(Npc n, String by) { kept.put(n.id, by); }
    public String keeping(Npc n) { return String.format(java.util.Locale.ROOT, "kept by %s, his own business %.1f s ago, thinks in %.1f s", kept.getOrDefault(n.id, "nobody"), g.time - acted.getOrDefault(n.id, -1.0), n.nextThink - g.time); }
    /** The routine's own errands, done: the walk to work and the post kept, a meal bought and eaten, an evening out. */
    public void act(Npc n, float dt) { acted.put(n.id, g.time);
        Routine r = n.routine;
        if (r == null) { g.ai.desire(n, AiSystem.A_IDLE); return; }
        kept.remove(n.id); if (city.raids.keptBack(n)) { kept(n, "a raid"); return; }   // there's a raid on. Work can wait
        if (city.alarm.shock.after(n)) { kept(n, "shock"); return; }
        if (quarrels.hold(n, dt)) { kept(n, "a row"); return; }
        if (onlookers.hold(n)) { kept(n, "gawping at something"); return; }
        double hour = g.state.hourOfDay();
        if (snackReady(n)) {
            var donut=dark.item.CityItems.DONUT;
            r.doing="having a strawberry donut";
            if (g.interact.of(n)==null && Math.hypot(n.vx,n.vz)<0.2f) g.items.perform(n,n.inv.first(donut),"eat");
            g.ai.desire(n,AiSystem.A_IDLE);
            return;
        }
        if (g.time < r.eatingUntil) { chew(n, r); return; }
        if (petty(n, hour)) { pocket(n, r); return; }
        // Jim: his hand's nearly on the snack machine. He finishes that before he thinks about a proper dinner
        var on = scenarios.using(n); if (on != null && scenarios.play(n, on)) { n.lastOutcome = r.doing + " at " + on.name; return; }
        if (city.nightlife.out(n) && city.nightlife.tend(n, r)) return;   // Simon: he's got a drink in his hand, dinner can wait
        String at = city.trade.peckish(n) && !city.smart.counters.wanted(n) ? nextMeal(n) : null;
        if (at != null && r.standing()) at = Trade.HOME;   // Alex: Carl got hungry at two and walked off the gate to buy lunch. You eat what you brought, stood there
        if (at != null && !at.equals(Trade.HOME)) { eat(n, r, city.stores.get(at)); return; }
        if (at != null && eatIn(n, r, hour)) return;
        r.mealStore = null;
        if (r.visitor != null && r.schedule == Routine.Schedule.IDLE) { visit(n, r); return; }
        // out on a Union stoppage: no work, no shift's pay; they picket outside the door instead
        if (city.roles.striking(n.id) && r.onShift(hour)) { picket(n, r); return; }
        if (r.standing()) {
            // Alex: on the gate you're on the gate. No wandering off for a look at the lockers
            r.activity = Routine.Activity.WORK; if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            boolean gate = !"patrol".equals(city.military.activity.get(n.id));
            if (travel(n, n.postX, n.postY, n.postZ, gate ? .5f : 1.2f)) { g.ai.desire(n, AiSystem.A_HOLD); if (gate) n.wantYaw = (float) Math.PI / 2; }
            r.doing = gate ? "on the gate" : "walking the fence"; n.lastOutcome = r.doing; r.workedMinutes += dt * g.minuteRate(); return;
        }
        if (r.onShift(hour)) {
            if (tellyOff(n) || belongings.tend(n, r, true)) return;
            if (r.schedule==Routine.Schedule.CONSTRUCTION && works.act(g,n,this)) return;
            work(n, r, dt); return;
        }
        if (r.visitor == null && city.smart.rubbish.out(n, r)) return;   // on the way out anyway, so the bag goes first
        if (city.nightlife.tend(n, r)) return;
        if (errand(n, r)) return;
        // done in town? back through the gate. they don't get the run of the parks
        if (r.key.startsWith("military:")) { r.activity = Routine.Activity.LEISURE; r.doing = travel(n, n.postX, n.postY, n.postZ, 1.5f) ? "off duty" : "back to base"; n.lastOutcome = r.doing; return; }
        if (belongings.tend(n, r, false) || r.visitor == null && (eveningIn(n, r, hour) || tellyOff(n)) || belongings.tend(n, r, true)) return;
        leisure(n, r);
    }
    /** How many evenings somebody with a telly stays in with it (0 to 1). */
    private static final float EVENINGS_IN = rpg.Tuning.f("ai.eveningsIn", .3f);
    /** Jim: nobody ever used their own telly. Off shift they walked straight out to a park, whatever they'd started at home. Some evenings they stay in now. */
    private boolean eveningIn(Npc n, Routine r, double hour) {
        var on = scenarios.using(n);
        if (on != null) { if (scenarios.play(n, on)) { n.lastOutcome = r.doing + " at " + on.name; return true; } return false; }
        if (hour < 18 || hour >= 22 || !Float.isFinite(n.homeX) || g.roll(n.id, (long) (g.state.minutes / 1440) * 31 + 7) > EVENINGS_IN) return false;
        var p = DevCity.placeAt(n.homeX, n.homeZ);
        rpg.objects.Furniture tv = p == null ? null : telly(n, p); if (tv == null) return false;
        if (!p.inside(n.x, n.z) || Math.abs(n.y - n.homeY) > 1.5f) {
            if (n.failStreak >= 2) return false;
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            r.beat = ""; r.beatUntil = -1; r.activity = Routine.Activity.LEISURE;
            if (!travel(n, n.homeX, n.homeY, n.homeZ, 2.5f)) { r.doing = "going home for the evening"; n.lastOutcome = r.doing; return true; }
        }
        r.activity = Routine.Activity.HOME;
        if (scenarios.play(n, p)) { n.lastOutcome = r.doing + " at home"; return true; }
        if (g.time >= r.beatUntil || Float.isNaN(r.beatX)) {
            // Jim: Rosa sat there all evening looking at a black screen. It goes on first
            if (tv.state == 0 && n.failStreak < 2 && FixtureActivity.of(g, n, tv) == FixtureActivity.WATCH && scenarios.available(tv, n)) {
                if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
                if (Math.hypot(n.x - tv.x, n.z - tv.z) > 6 && !travel(n, tv.x + tv.front()[0], tv.floor, tv.z + tv.front()[1], 1.2f)) { r.doing = "putting the telly on"; n.lastOutcome = r.doing; return true; }
                if (scenarios.send(n, p, tv) && scenarios.play(n, p)) { n.lastOutcome = r.doing + " at home"; return true; }
            }
            var seat = tv.state == 1 ? city.smart.seatFor(n, tv) : null; if (seat == null) seat = g.ai.brain().seatNear(n, n.homeX, n.homeY, n.homeZ, 8, false);
            if (seat == null) { if (n.seatFurniture != 0) g.ai.brain().seating.stand(n); return false; }
            // sat in it already? Then she stays sat
            if (n.seatFurniture != 0 && n.seatFurniture != seat.id) g.ai.brain().seating.stand(n);
            r.beatSeat = seat.id;
            setBeat(n, r, "having a quiet night in", seat.x, seat.z, beatLength(n, r) * 1.4); r.beatSeat = seat.id;
        }
        doBeat(n, r); n.lastOutcome = r.doing; return true;
    }
    private rpg.objects.Furniture telly(Npc n, DevCity.Place p) {
        for (var f : g.objects.furniture) if (f.interior == rpg.render.InteriorModel.TV && f.exists() && Math.abs(f.floor - n.homeY) < 1 && p.inside(f.x, f.z)) return f;
        return null;
    }
    private final java.util.Map<Npc, Double> offSince = new java.util.WeakHashMap<>();
    /** Off to bed or off out, and it's still on: that gets turned off on the way. Not while somebody else is sat watching it. */
    public boolean tellyOff(Npc n) {
        if (n.routine == null || n.routine.visitor != null || !n.loaded || n.asleep() || !Float.isFinite(n.homeX)) return false;
        var p = DevCity.placeAt(n.homeX, n.homeZ); var tv = p == null || !p.inside(n.x, n.z) || Math.abs(n.y - n.homeY) > 1.5f ? null : telly(n, p);
        if (tv == null || tv.state != 1 || n.failStreak >= 2 || Math.hypot(g.player.x - tv.x, g.player.z - tv.z) < 5) { offSince.remove(n); return false; }
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && !o.asleep() && city.smart.watching(o) == tv) return false;
        if (g.time - offSince.computeIfAbsent(n, k -> g.time) > 20) return false;   // can't get to it. It goes off by itself in a bit
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        n.routine.doing = n.lastOutcome = "turning the telly off";
        if (n.using(g.time) > 0) { g.ai.desire(n, AiSystem.A_HOLD); return true; }
        if (travel(n, tv.x + tv.front()[0] * 1.05f, tv.floor, tv.z + tv.front()[1] * 1.05f, .5f)) { g.ai.desire(n, AiSystem.A_HOLD); city.smart.press(n, tv, () -> city.smart.telly(tv, false)); }
        return true;
    }
    /** Something out of the cupboard: at home, or at work out of the box they brought. True while they're off home for it. */
    private boolean eatIn(Npc n, Routine r, double hour) {
        r.activity = Routine.Activity.EAT;
        var chair = messChair(n, r);
        if (chair != null && city.trade.eatIn(n)) {
            r.mealAsk = 0; r.beatX = Float.NaN; r.beatSeat = chair.id; r.messBy = g.time + 90; r.eatingUntil = g.time + 20;
            g.state.commit("NpcAteIn", n.id, 0, DevCity.CITY, 0, n.name + " ate in the mess");
            return true;
        }
        // home already, and on the way to the cooker or the fridge. That can be further from the bed than the front door is
        boolean about = r.fridgeFrom >= 0 && g.time - r.fridgeFrom < 30 || r.cookFrom >= 0 && g.time - r.cookFrom < 30;
        if (!about && r.visitor == null && !r.working(hour) && !r.standing() && n.failStreak < 2 && Float.isFinite(n.homeX)) {
            if (n.seatFurniture != 0 && Math.hypot(n.x - n.homeX, n.z - n.homeZ) > 8) g.ai.brain().seating.stand(n);
            if (!travel(n, n.homeX, n.homeY, n.homeZ, r.key.startsWith("military:") ? 1f : 3f)) { r.doing = "going home to eat"; n.lastOutcome = r.doing; return true; }
        }
        // Jim: at home it goes through a pan first, if there's a cooker and it's free
        if (r.visitor == null && !r.working(hour) && !r.standing() && city.trade.larder(n) > 0 && kitchen(n, r)) return true;
        // then the fridge, if there is one. Nothing comes off what they've got in till the hand's in there
        if (r.visitor == null && !r.working(hour) && city.trade.larder(n) > 0 && fridge(n, r)) return true;
        return plate(n, r, hour);
    }
    private boolean plate(Npc n, Routine r, double hour) {
        r.fridgeFrom = -1; r.mealAsk = 0; if (!city.trade.eatIn(n)) return false;
        if (r.visitor == null && !r.working(hour)) city.smart.rubbish.scraps(n);
        r.beatX = Float.NaN;
        var seat = r.standing() ? null : g.ai.brain().seatNear(n, n.x, n.y, n.z, 8, true);   // a sandwich at the desk still deserves a chair
        r.beatSeat = seat == null ? 0 : seat.id;
        r.eatingUntil = g.time + 9 + (seat == null ? 0 : Math.hypot(seat.x - n.x, seat.z - n.z) / 1.2);
        g.state.commit("NpcAteIn", n.id, 0, DevCity.CITY, 0, n.name + " ate " + (r.working(hour) ? "what they brought" : "at home"));
        return true;
    }
    /** Over to the fridge and a hand in it. False: hasn't got one, just cooked, or can't get to it, so it's out of the cupboard like before. */
    private boolean fridge(Npc n, Routine r) {
        if (g.time - r.cookedAt < 20) return false;
        var f = city.smart.fridge(n); if (f == null) return false;
        if (r.fridgeFrom < 0 || g.time - r.fridgeFrom > 60) r.fridgeFrom = g.time;
        if (g.time - r.fridgeFrom > 30) return false;
        r.doing = "getting something out of the fridge"; n.lastOutcome = r.doing;
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        float[] o = f.front(); float off = (f.facing % 2 == 0 ? f.depth() : f.width()) / 2 + .45f;
        if (!travel(n, f.x + o[0] * off, f.floor, f.z + o[1] * off, .4f)) return true;
        g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(n.x - f.x, n.z - f.z);
        if (n.using(g.time) <= 0 && !city.smart.busy(f, n)) city.smart.press(n, f, () -> plate(n, r, g.state.hourOfDay()));
        return true;
    }
    /** Over to the cooker and stood at it till it's done. False: it's done, or it's a cold plate today. */
    private boolean kitchen(Npc n, Routine r) {
        if (g.time - r.cookedAt < 20) return false;
        var f = city.smart.stove(n); if (f == null) return false;
        if (r.cookFrom < 0 || g.time - r.cookFrom > 60) r.cookFrom = g.time;
        if (g.time - r.cookFrom > 30) return false;   // can't get to it, eat it cold
        r.doing = "cooking"; n.lastOutcome = r.doing;
        float[] o = f.front(); float off = (f.facing % 2 == 0 ? f.depth() : f.width()) / 2 + .45f;
        if (!travel(n, f.x + o[0] * off, f.floor, f.z + o[1] * off, .6f)) return true;
        g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(n.x - f.x, n.z - f.z);
        if (n.using(g.time) <= 0) city.smart.cook(n, f, () -> { r.cookedAt = g.time; r.cookFrom = -1; g.state.commit("NpcCooked", n.id, f.id, f.jurisdiction(), 0, n.name + " cooked dinner"); });
        return true;
    }
    /** Off to buy what they're after today, and what they do about it if there's none. */
    private boolean errand(Npc n, Routine r) {
        if (city.smart.counters.serving(n)) { r.doing = "at the till"; n.lastOutcome = r.doing; g.ai.desire(n, AiSystem.A_HOLD); n.nextThink = 0; return true; }   // paid, but she's still got the change out
        var e = city.trade.errand(n); if (e == null) return false;
        if (e.want == Trade.Want.DINNER && n.hunger < .3f && Double.isNaN(e.since)) return false;   // just ate. Nobody goes straight out for dinner after that
        float[] till = Trade.till(e.shop); if (Double.isNaN(e.since)) e.since = g.time;
        if (till == null || g.time - e.since > 420) { city.trade.drop(n, e); return false; }
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        r.activity = Routine.Activity.LEISURE; r.beat = ""; r.beatUntil = -1; r.doing = switch (e.want) { case GROCERIES -> "getting the shopping in"; case DINNER -> "off out for dinner"; default -> "round the shops"; };
        // Chris: David, they'd walk up to the till and a bag of shopping just happened to them. Now it comes off the shelf first. Mostly.
        if (e.want == Trade.Want.GROCERIES && city.smart.shelves.fetch(n, e.shop)) { n.lastOutcome = r.doing; return true; }
        // the till's got a line now, and the player's in it with them
        var desk = city.smart.instant ? null : city.smart.counters.desk(e.shop); var lines = city.smart.counters;
        if (desk != null && !lines.shut(desk)) {
            if (lines.place(desk, n) < 0 && Math.hypot(n.x - till[0], n.z - till[2]) > 7) { travel(n, till[0], till[1], till[2], 5); n.lastOutcome = r.doing; return true; }
            if (!lines.room(desk, n)) { r.doing = "waiting for the line to go down"; n.lastOutcome = r.doing; g.ai.desire(n, AiSystem.A_HOLD); return true; }
            float[] q = lines.wait(n, desk);
            if (q == null) { city.smart.shelves.putBack(n, null); city.trade.drop(n, e); n.lastOutcome = "gave up on the line"; return false; }
            r.doing = lines.place(desk, n) == 0 ? "at the till" : "in line at the till"; n.lastOutcome = r.doing; n.nextThink = 0;
            if (travel(n, q[0], q[1], q[2], .3f)) { g.ai.desire(n, AiSystem.A_HOLD); float[] a = lines.ahead(desk, n); n.wantYaw = (float) Math.atan2(n.x - a[0], n.z - a[2]); }
            return true;
        }
        if (!travel(n, till[0], till[1], till[2], 1.2f)) { n.lastOutcome = r.doing; return true; }
        settle(n, e); return true;
    }
    /** From the till, when it's their go. */
    public boolean settle(Npc n) { var e = city.trade.errand(n); return e != null && settle(n, e); }
    private boolean settle(Npc n, Trade.Errand e) {
        city.smart.shelves.counter(n);
        var no = city.trade.buy(n, e); g.ai.desire(n, AiSystem.A_HOLD); n.nextThink = 0;
        n.lastOutcome = no == null ? "bought something" : "came away with nothing";
        String say = no == null ? g.ai.fresh(n, "Thanks.", "Cheers.", "That's me done.") : switch (no) { case NOBODY -> g.ai.fresh(n, "Hello? Anyone?", "Who's serving?"); case SOLD_OUT -> g.ai.fresh(n, "None left? Great.", "Sold out. Typical."); case SHUT -> g.ai.fresh(n, "Shut. Course it is."); case BROKE -> g.ai.fresh(n, "How much?", "Not at that price."); };
        if (say != null) g.ai.say(n, say);
        return no == null;
    }

    private void picket(Npc n, Routine r) {
        r.activity = Routine.Activity.WORK;
        var place = DevCity.placeOrNull(r.employer == null ? r.postPlace : r.employer.equals("storefront") ? "commercial" : r.employer);
        if (place == null || !place.has("door")) { leisure(n, r); return; }
        float[] door = place.point("door");
        // a few steps out from the door, on the pavement
        float dx = door[0] - place.cx(), dz = door[2] - place.cz(), l = Math.max(0.01f, (float) Math.hypot(dx, dz));
        float px = door[0] + dx / l * 3, pz = door[2] + dz / l * 3;
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        if (travel(n, px, door[1], pz, 1.5f)) { r.doing = "on strike"; n.lastOutcome = "picketing outside the " + place.name.toLowerCase(); }
        else { r.doing = "walking out"; n.lastOutcome = "walking out of the " + place.name.toLowerCase(); }
    }

    private void work(Npc n, Routine r, float dt) {
        r.activity = Routine.Activity.WORK;
        if (city.smart.counters.working(n)) { r.workedMinutes += dt * g.minuteRate(); return; }
        var place = DevCity.place(r.postPlace);
        boolean atWork = Math.hypot(n.x - r.postX, n.z - r.postZ) < 14 && Math.abs(n.y - r.postY) < 2.5f;
        if (!atWork) {
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            r.beat = ""; r.beatUntil = -1;
            if (travel(n, r.postX, r.postY, r.postZ, 0.8f)) atWork = true;
        }
        if (atWork) {
            if (city.alarm.shock.mind(n, r)) { r.workedMinutes += dt * g.minuteRate(); return; }
            if (r.schedule == Routine.Schedule.IDLE && place.has("chat0")) {
                leisureBeat(n,r,place,place.point(r.postPoint));
                n.lastOutcome=r.doing+" at "+place.name;
                return;
            }
            workBeat(n, r, place);
            r.doing = r.beat.isEmpty() ? "at work" : r.beat;
            n.lastOutcome = r.doing + " at the " + place.name.toLowerCase();
            r.workedMinutes += dt * g.minuteRate();
            // a full shift's wages from the employer when the day's hours are done
            int day = (int) (g.state.minutes / 1440);
            if (r.employer != null && r.paidDay != day && r.workedMinutes >= 240) payShift(n, r, day);
        } else { r.doing = "walking to work"; n.lastOutcome = "on the way to the " + DevCity.place(r.postPlace).name.toLowerCase(); }
    }

    /** An NPC employee's day of wages: funded by the employer, recorded as owed when the till cannot cover it. */
    void payShift(Npc n, Routine r, int day) {
        var store = city.stores.get(r.employer);
        if (store == null) return;
        r.paidDay = day; r.workedMinutes = 0;
        long base = city.nightlife.wage(n, store.id, dark.econ.Stores.shift(store.id)), wage = city.roles.unionGross(n.id, base);   // the Union's 5% on an active member's shift, funded by the employer
        // a legitimate wage: the employer funds the gross, 6% is withheld for the treasury
        var out = city.money.wage(store.account, n.id, base, wage, Money.Route.CHECKING, "shift wages from " + store.name, city.ledger.newEvent());
        if (out.unpaid() == 0) wagesPaid += wage;
        else { wagesOwed += out.unpaid(); g.state.commit("WagesUnpaid", n.id, 0, DevCity.CITY, 0, store.name + " owes " + n.name + " $" + out.unpaid()); }
    }

    /** Nobody walks into a shop and straight up to the till. A look along the shelves first, a hand in for something. */
    private boolean browsing(Npc n, Routine r, Stores.Store s) {
        if (r.mealShelf < 0 || !s.id.equals("store") || r.mealSku == null) return false;
        var p = DevCity.place("store");
        if (r.mealShelf == 0) {
            rpg.objects.Furniture best = null; double at = 1e9;
            for (var f : dark.world.CityFixtures.FURNITURE.values()) {
                if (f.removed || !"Store shelves".equals(f.name) || !p.inside(f.x, f.z)) continue;
                double d = g.roll(n.id + f.id, r.beats);
                if (d < at) { at = d; best = f; }
            }
            r.mealShelf = best == null ? -1 : best.id;
            r.mealShelfTill = g.time + 45;   // no way to it, forget it
        }
        rpg.objects.Furniture f = null;
        for (var o : dark.world.CityFixtures.FURNITURE.values()) if (o.id == r.mealShelf) f = o;
        if (f == null || g.time > r.mealShelfTill) { r.mealShelf = -1; return false; }
        if (n.use == rpg.actor.Actor.Use.SHELF && g.time < n.useTill + .4) { n.lastOutcome = "looking along the shelves"; return true; }
        if (n.use == rpg.actor.Actor.Use.SHELF && g.time - n.useTill < 3) { r.mealShelf = -1; return false; }
        // somewhere along the front of it, different people different ends
        float[] out = f.front(); boolean flat = f.facing % 2 == 0;
        float long1 = flat ? f.width() : f.depth(), off = (flat ? f.depth() : f.width()) * .5f + .42f;
        float along = (float) (g.roll(n.id, r.mealShelf) - .5) * Math.max(0, long1 - 1);
        float[] spot = {f.x + out[0] * off - out[1] * along, f.floor, f.z + out[1] * off + out[0] * along};
        r.activity = Routine.Activity.EAT; r.doing = "having a look round the shop";
        if (!travel(n, spot[0], spot[1], spot[2], .5f)) return true;
        n.wantYaw = (float) Math.atan2(n.x - f.x, n.z - f.z);
        city.smart.hands(n, f);
        return true;
    }

    /** Sends one of them in for their dinner. */
    public void lunch(Npc n, Stores.Store s) { if (n.routine != null) eat(n, n.routine, s); }
    private void eat(Npc n, Routine r, Stores.Store s) {
        r.activity = Routine.Activity.EAT;
        float[] at = Trade.till(s.id);
        if (r.mealStore == null) { r.mealStore = s.id; r.mealSku = city.trade.dish(s, n, city.trade.purse(n)); r.mealShelf = 0; r.mealShelfTill = 0; }
        if (browsing(n, r, s)) return;
        if (!travel(n, at[0], at[1], at[2], 1.2f)) {
            r.doing = "going for food"; n.lastOutcome = "on the way to the " + s.name.toLowerCase() + " for food";
            float left = (float) Math.hypot(n.x - at[0], n.z - at[2]);
            boolean off = Double.isNaN(r.mealTravelSince);
            if (off) { r.mealOut = g.time; r.mealNearest = left; }
            // Howard: a couple of metres walked starts the clock again, whichever way they went. It used to want them closer as the
            // crow flies, so anybody who had to go round a building for lunch turned back halfway. Four times the walk is lost, though
            if (off || Math.hypot(n.x - r.mealX, n.z - r.mealZ) > 2) { r.mealTravelSince = g.time; r.mealX = n.x; r.mealZ = n.z; }
            if (g.time - r.mealTravelSince >= 8 || g.time - r.mealOut > 30 + r.mealNearest * 4) {
                r.mealStore = null;
                r.mealSku = null;
                r.mealTravelSince = Double.NaN;
                r.activity = Routine.Activity.WORK;
                r.doing = "couldn't get to the counter";
                city.trade.gaveUp(n, s.id, left); r.mealAsk = 0;
                n.nextThink = g.time + 0.25;
            }
            return;
        }
        r.mealTravelSince = Double.NaN;
        String sku = r.mealSku;
        var no = city.trade.eatOut(n, s.id, sku); String why = no == null ? null : no.name(); r.mealAsk = 0;
        if (why == null) {
            mealsBought++;
            String thanks = g.ai.fresh(n, "Thanks.", "Thank you.", "Keep the change.", "Smells good.");
            if (thanks != null) g.ai.say(n, thanks);
            // somewhere to sit, if there's a seat going
            var seat = g.ai.brain().seatNear(n, n.x, n.y, n.z, 20, true);
            r.beatSeat = seat == null ? 0 : seat.id;
            r.beatX = Float.NaN;
            // no seat: take it outside the queue, not stood on the till with everybody else
            for (int k = 0; seat == null && k < 10; k++) {
                double way = g.roll(n.id, r.beats * 59L + k) * Math.PI * 2, far = 2.2 + g.roll(n.id, r.beats * 61L + k) * 4;
                float x = n.x + (float) (Math.cos(way) * far), z = n.z + (float) (Math.sin(way) * far);
                if (strollOpen(n, x, z)) { r.beatX = x; r.beatZ = z; break; }
            }
            r.eatingUntil = g.time + 14 + 8 * g.roll(n.id, r.beats * 47L + 2)
                    + (seat == null ? 0 : Math.hypot(seat.x - n.x, seat.z - n.z) / 1.2);   // the walk to the bench isn't eating time
            g.state.commit("NpcMeal", n.id, 0, DevCity.CITY, 0, n.name + " bought " + sku + " at " + s.name);
        } else {
            mealsRefused++;
            g.state.commit("NpcMealRefused", n.id, 0, DevCity.CITY, 0, n.name + " could not buy food at " + s.name + ": " + why);
        }
        r.mealStore = null;
        n.nextThink = 0;
    }

    /** Getting it down them: at a table if they found one, stood there otherwise, a bite at a time. */
    /**
     * Howard: six hours on a batch and nobody stops for a sandwich? They do now: what they brought, stood at their post, one
     * at a time so somebody's always watching. Not with police at the door or anybody running.
     */
    public boolean onBreak(Npc n) {
        Routine r = n.routine; var op = city.compounds.of(n.id);
        // only the crew's own graft. Stood with a gun in your face isn't lunch
        if (r == null || op == null || !op.graft(n)) return false;
        if (snacking.contains(n.id)) { if (g.time >= r.eatingUntil) return false; r.beatSeat = 0; r.beatX = Float.NaN; chew(n, r); return true; }
        if (n.hunger < .55f || g.time < r.breakAsk || kickingOff(n, op, 60)) return false;
        r.breakAsk = g.time + 4 + n.id % 3;
        for (long o : op.staff) if (snacking.contains(o)) return false;
        if (city.trade.larder(n) <= 0 && !city.grub.has(n) || !city.trade.eatIn(n)) return false;
        r.eatingUntil = g.time + 14; snacking.add(n.id); g.state.commit("NpcAteIn", n.id, 0, DevCity.CITY, 0, n.name + " ate on the job");
        return true;
    }
    /** Everybody halfway through a sandwich at work. */
    private final java.util.Set<Long> snacking = new java.util.LinkedHashSet<>();
    /**
     * Police through the door, a shot, somebody hurt, a mate with their hands up. The van parked outside doesn't count: a crew
     * that all stops chewing at once has just told the whole street there's a raid.
     */
    private boolean kickingOff(Npc n, dark.role.Compounds.Operation op, double calm) {
        if (!op.quiet(n) || n.fightTarget != 0 || n.hunt != null || g.time - n.cs.lastHurt < calm || g.law.inCustody(n)) return true;
        if (city.raids.now != null && city.raids.now.phase != dark.law.Raids.Phase.STACK && city.raids.inside(n.x, n.z)) return true;
        if (g.time - onlookers.shotAt < Math.min(calm, 30) && Math.hypot(onlookers.shotX - n.x, onlookers.shotZ - n.z) < 60) return true;
        for (long id : op.staff) if (g.actor(id) instanceof Npc o && (o.handsUpUntil > g.time || city.apprehension.surrendered(id))) return true;
        return sceneNearby(n, n.x, n.z);
    }
    /** Every frame, before the raids get their turn: whoever's got better things to do than chew lets go of it. */
    public void breaks() {
        for (long id : new java.util.ArrayList<>(snacking)) {
            if (!(g.actor(id) instanceof Npc n) || n.routine == null || !n.loaded || g.time >= n.routine.eatingUntil) { snacking.remove(id); continue; }
            var op = city.compounds.of(id); if (!n.alive || op == null || !op.graft(n) || kickingOff(n, op, 2)) dropFood(n);
        }
    }
    /** The knock. Hands empty before anybody's told what to do with them. */
    public void knocked() { for (long id : new java.util.ArrayList<>(snacking)) if (g.actor(id) instanceof Npc n && city.raids.inside(n.x, n.z)) dropFood(n); }
    private void dropFood(Npc n) {
        snacking.remove(n.id); n.routine.eatingUntil = -1; n.nextThink = 0;
        if (n.working == null || !n.working.action.equals("eat")) return;
        g.interact.cancel(n, "dropped it"); var food = dark.item.CityItems.SANDWICH;
        g.state.mint(food, 1); g.objects.dropFrom(n, new rpg.item.ItemStack(food, 1), .3f);
    }
    private static final float BITE = 1.4f;
    /** Alex: a chair in the mess with nobody in it and nobody on his way to it. Picked before he sets off, or two dozen men run for the same one. */
    private rpg.objects.Furniture messChair(Npc n, Routine r) {
        var base = DevCity.placeOrNull("military");
        if (!r.key.startsWith("military:") || base == null || !base.has("mess") || !base.inside(n.x, n.z) || city.military.minding(n.id)) return null;
        rpg.objects.Furniture best = null; double near = 1e9;
        for (var f : g.objects.furniture) {
            if (!f.exists() || !f.name.equals("Mess chair") || !scenarios.available(f, n)) continue;
            boolean gone = false; for (Npc o : city.military.roster()) if (o != n && o.routine != null && o.routine.beatSeat == f.id && g.time < o.routine.eatingUntil) { gone = true; break; }
            double d = Math.hypot(f.x - n.x, f.z - n.z); if (!gone && d < near) { near = d; best = f; }
        }
        return best;
    }
    private void chew(Npc n, Routine r) {
        r.activity = Routine.Activity.EAT;
        r.doing = "eating"; n.lastOutcome = "eating";
        if (r.messBy > g.time && r.beatSeat != 0 && !n.seated) {
            r.doing = "off to the mess"; r.eatingUntil = Math.max(r.eatingUntil, g.time + 12);
            // somebody's in it, or there's no getting to it: the next one along
            if (g.objects.get(r.beatSeat) instanceof rpg.objects.Furniture f && !scenarios.available(f, n)) { var next = messChair(n, r); r.beatSeat = next == null ? 0 : next.id; }
        }
        if (r.beatSeat != 0 && g.objects.get(r.beatSeat) instanceof rpg.objects.Furniture seat && !seat.taken(g, n.id) && !g.ai.brain().seating.refused(n, seat)) {
            if (!g.ai.brain().seating.sitOn(n, seat)) return;   // on the way to it
            if (!n.settled()) { r.eatingUntil = Math.max(r.eatingUntil, g.time + 8); return; }
        } else if (!Float.isNaN(r.beatX) && !travel(n, r.beatX, n.y, r.beatZ, 0.9f)) return;
        else { g.ai.desire(n, AiSystem.A_HOLD); faceRoom(n); }
        // Alex: no bite they won't finish, or they get up with half a sandwich in their hand and it's gone a second later
        if (Math.hypot(n.vx, n.vz) < 0.2f && g.interact.of(n) == null && g.time + BITE + .1 <= r.eatingUntil)
            g.interact.begin(new rpg.interact.Work(n, rpg.interact.ItemActions.selfTarget(n), "eat", "Eating", BITE, false, g.time, rpg.interact.Result::ok));
    }

    private static boolean there(Npc n, DevCity.Place p, float[] at) { double d = Math.hypot(n.x - at[0], n.z - at[2]); return d <= 10 || d < 25 && p.inside(n.x, n.z); }
    /** A visitor's time in town: to the zone they came for, then its benches and strolls. */
    private void visit(Npc n, Routine r) {
        r.activity = Routine.Activity.LEISURE;
        var place = DevCity.placeOrNull(r.postPlace);
        if (place == null) { g.ai.desire(n, AiSystem.A_WANDER); return; }
        if (sceneNearby(n,r.postX,r.postZ)) r.detourUntil=g.time+45;
        if (g.time<r.detourUntil) { leisure(n,r); return; }
        float[] at = {r.postX, r.postY, r.postZ};
        // (gamefixes: no ghost town) a visitor does not spend the whole visit on one spot: after a while at a stop
        // (seeded, a minute or two) they move on to another, and the walk there is the street traffic between places
        // the end stool's more than ten metres from the middle of the diner. They're in it, that'll do
        boolean arrived = there(n, place, at);
        if (arrived && r.zoneSince <= 0) r.zoneSince = g.time;
        if (arrived && !scenarios.grouped(n) && g.time - r.zoneSince > 60 + 90 * g.roll(n.id, (long) r.zoneSince) && city.population.moveOn(n)) {
            place = DevCity.place(r.postPlace);
            at = new float[]{r.postX, r.postY, r.postZ};
            r.doing = "heading to the " + place.name.toLowerCase();
        }
        if (!there(n, place, at)) {
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            r.beat = ""; r.beatUntil = -1;
            float jx = (float) (Math.floorMod(n.id * 13, 5) - 2), jz = (float) (Math.floorMod(n.id * 7, 5) - 2);
            // to the shop, not into its doorway: a bit further along
            for (int k = 1; k < 5 && g.objects.byDoor(at[0] + jx, at[1], at[2] + jz, DOOR_CLEAR); k++) { if ((n.id & 1) == 0) jx += n.id % 3 == 0 ? 1.2f : -1.2f; else jz += n.id % 3 == 0 ? 1.2f : -1.2f; }
            if (!travel(n, at[0] + jx, at[1], at[2] + jz, 1.5f)) { r.doing = "on the way"; n.lastOutcome = "heading to the " + place.name; return; }
        }
        leisureBeat(n, r, place, at);
        n.lastOutcome = r.doing + " at the " + place.name;
    }

    // Only respond to a staffed scene close enough to encounter on the walk.
    private boolean sceneNearby(Npc n,float x,float z) {
        for (var pm:city.enforcement.perimeters)
            if (pm.active() && "SCENE".equals(pm.type) && !pm.units.isEmpty()
                    && Math.hypot(pm.x-x,pm.z-z)<pm.r+2 && Math.hypot(pm.x-n.x,pm.z-n.z)<pm.r+12)
                return true;
        return false;
    }

    private int firstSpot(Npc n,int day) {
        return Math.floorMod(n.id*31+day,SPOTS.length);
    }

    /** Where their free time goes today: the spot leisure would walk them to. */
    float[] evening(Npc n) {
        String[] spot = SPOTS[firstSpot(n, (int) (g.state.minutes / 1440))].split(":");
        var place = DevCity.placeOrNull(spot[0]);
        if (place == null || !place.has(spot[1])) return new float[]{n.routine.postX, n.routine.postY, n.routine.postZ};
        float[] at = place.point(spot[1]);
        return new float[]{at[0] + Math.floorMod(n.id * 13, 5) - 2, at[1], at[2] + Math.floorMod(n.id * 7, 5) - 2};
    }

    private void leisure(Npc n, Routine r) {
        r.activity = Routine.Activity.LEISURE;
        int day = (int) (g.state.minutes / 1440);
        if (r.leisureDay != day || r.leisureSpot < 0 || r.leisureSpot>=SPOTS.length) {
            r.leisureDay = day;
            int first = drives.spot(n, SPOTS, -1, day);
            r.leisureSpot = first < 0 ? firstSpot(n, day) : first;
            r.beatUntil=-1;
        }
        String[] spot = SPOTS[r.leisureSpot].split(":");
        var place = DevCity.placeOrNull(spot[0]);
        if (place == null || !place.has(spot[1])) { g.ai.desire(n, AiSystem.A_WANDER); return; }
        float[] at = place.point(spot[1]);
        if (sceneNearby(n,at[0],at[2]) || drives.avoids(n,at[0],at[2])) {
            int other = drives.spot(n, SPOTS, r.leisureSpot, day);
            r.leisureSpot = other < 0 ? (r.leisureSpot+1)%SPOTS.length : other;
            r.beatUntil=-1;
            r.doing=drives.avoids(n,at[0],at[2]) ? "going somewhere else" : "giving the police room";
            g.ai.desire(n,AiSystem.A_HOLD);
            return;
        }
        boolean there = Math.hypot(n.x - at[0], n.z - at[2]) < 10;
        if (!there) {
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            r.beat = ""; r.beatUntil = -1;
            float jx = (float) (Math.floorMod(n.id * 13, 5) - 2), jz = (float) (Math.floorMod(n.id * 7, 5) - 2);
            if (!travel(n, at[0] + jx, at[1], at[2] + jz, 1.5f)) { r.doing = "heading out"; n.lastOutcome = "heading to " + place.name; return; }
        }
        leisureBeat(n, r, place, at);
        n.lastOutcome = r.doing + " at " + place.name;
    }

    // ------------------------------------------------------------------ beats: never one spot for hours
    /** How long a beat lasts (s of game time, real seconds): a working station, a seat, a stroll. */
    // Keep a failed or low-motion routine from pinning somebody to one tile for a full minute. Long authored
    // appointments are owned by the schedule; these short beats are only the in-between activity layer.
    static final float BEAT_MIN = 16, BEAT_MAX = 27, BEAT_GIVE_UP = 18;
    public long workBeats, leisureBeats;

    private double beatLength(Npc n, Routine r) { return BEAT_MIN + (BEAT_MAX - BEAT_MIN) * g.roll(n.id, r.beats * 7L + 3); }

    /** The stations of a workplace: its own points inside it (the counter, the aisle, the stock, the desk...), the post first. */
    /** Somebody else's post, and they're on: keep your arse out of the sergeant's chair. */
    private boolean manned(Routine r, String point) {
        for (Npc o : g.npcs) if (o.alive && o.routine != null && o.routine != r && point.equals(o.routine.postPoint) && r.postPlace.equals(o.routine.postPlace) && o.routine.working(g.state.hourOfDay())) return true;
        return false;
    }
    /** Somebody's own chair, or not a job at all. The waiter doesn't get to try out the boss's seat when he's off. */
    private static final java.util.Set<String> THEIRS = java.util.Set.of("boss", "president", "sergeant", "landlord", "steward", "respawn", "atm", "notice", "cellOut", "cellGate", "release", "upstairs", "topfloor", "crematory");
    private java.util.List<String> stations(DevCity.Place place, Routine r) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if ("corner".equals(r.postPoint)) return out;   // his office is the pavement
        float[] till = Trade.till(r.postPlace); if (till != null && Math.hypot(till[0] - r.postX, till[2] - r.postZ) < 1.2) till = null;
        for (var e : place.points.entrySet()) {
            float[] p = e.getValue();
            if (e.getKey().equals(r.postPoint) || Math.hypot(p[0] - r.postX, p[2] - r.postZ) > 14 || Math.abs(p[1] - r.postY) > 2.5f) continue;
            if (!place.inside(p[0], p[2]) && place.inside(r.postX, r.postZ)) continue;   // never out of the door while on shift
            if (THEIRS.contains(e.getKey()) || e.getKey().matches("p\\d+")) continue;
            if (e.getKey().startsWith("bed") || e.getKey().equals("cell") || e.getKey().startsWith("customer")) continue;
            // Chris: that was Joan. She works there and she was stood in the line, on the same tile as the customer
            if (till != null && Math.hypot(p[0] - till[0], p[2] - till[2]) < 1.2) continue;
            if (Scenarios.slot(e.getKey()) || manned(r, e.getKey())) continue;
            out.add(e.getKey());
        }
        return out;
    }
    private static String stationWork(String key) {
        if (key.contains("aisle") || key.contains("stock") || key.contains("shel")) return "stocking the shelves";
        if (key.contains("counter") || key.contains("till") || key.contains("register")) return "at the counter";
        if (key.contains("desk") || key.contains("office") || key.contains("manage")) return "at the desk";
        if (key.contains("door") || key.contains("entr")) return "keeping an eye on the door";
        if (key.contains("kitchen") || key.contains("grill") || key.contains("stove")) return "working the grill";
        if (key.startsWith("bed") || key.startsWith("ward")) return "checking on the beds";
        if (key.contains("seat") || key.contains("table") || key.contains("booth")) return "clearing the tables";
        if (key.contains("guard")) return "on guard";
        if (key.startsWith("cell") || key.equals("secure")) return "checking the cells";
        if (key.equals("booking")) return "filling in the booking sheet";
        if (key.equals("evidence")) return "logging evidence";
        if (key.equals("bar")) return "wiping down the bar";
        if (key.equals("dining")) return "checking on the diners";
        if (key.equals("card")) return "squaring up the card table";
        if (key.equals("host") || key.equals("lobby") || key.equals("reception")) return "minding the front";
        if (key.equals("safe")) return "counting the takings";
        if (key.equals("dock") || key.equals("loading") || key.equals("hatch")) return "checking the deliveries";
        if (key.equals("supply") || key.equals("storage") || key.equals("locker")) return "sorting the stores";
        if (key.equals("yard") || key.equals("labor") || key.equals("common") || key.equals("mess")) return "watching the inmates";
        if (key.equals("laundry")) return "doing the laundry";
        if (key.equals("meeting")) return "in a meeting";
        return "seeing to things";
    }

    /** At work: the post most of the time, the workplace's other stations in turn; anyone waiting at the post comes first. */
    private void workBeat(Npc n, Routine r, DevCity.Place place) {
        // a customer at the counter: back to the post to serve them
        boolean waiting = false;
        if (g.player.alive && !g.notarget() && Math.hypot(g.player.x - r.postX, g.player.z - r.postZ) < 2.6f) waiting = true;
        else for (Npc o : g.npcs) if (o != n && o.alive && o.routine != null && o.routine.activity == Routine.Activity.EAT && Math.hypot(o.x - r.postX, o.z - r.postZ) < 2.6f) { waiting = true; break; }
        String postWork = stationWork(r.postPoint).startsWith("seeing to") ? "at work" : stationWork(r.postPoint);
        if (waiting && !r.beat.equals(postWork)) { setBeat(n, r, postWork, r.postX, r.postZ, 20); workBeats++; }
        if (g.time >= r.beatUntil || Float.isNaN(r.beatX)) {
            var others = new java.util.ArrayList<>(stations(place, r));
            others.removeIf(key -> { float[] p = place.point(key); return claimed(n, p[0], p[1], p[2]); });
            // the post about half the time, but never twice running: after the post, a station or a step away from it
            boolean lastAtPost = !Float.isNaN(r.beatX) && Math.hypot(r.beatX - r.postX, r.beatZ - r.postZ) < 0.5f;
            boolean post = !lastAtPost && g.roll(n.id, r.beats * 13L + 1) < 0.55 && !claimed(n, r.postX, r.postY, r.postZ);
            float[] near = !post && (others.isEmpty() || g.roll(n.id, r.beats * 37L + 9) < 0.3) ? aroundPost(n, r) : null;
            if (post || others.isEmpty() && near == null) setBeat(n, r, postWork, r.postX, r.postZ, beatLength(n, r));
            else if (near != null) setBeat(n, r, postWork, near[0], near[1], beatLength(n, r) * 0.9);
            else {
                String key = others.get((int) Math.floor(g.roll(n.id, r.beats * 17L + 5) * others.size()) % others.size());
                float[] p = place.point(key);
                if (Math.hypot(p[0] - n.x, p[2] - n.z) < 1.8f) {
                    float[] step = aroundPost(n, r);
                    if (step != null) setBeat(n, r, stationWork(key), step[0], step[1], beatLength(n, r) * 0.9);
                    else setBeat(n, r, postWork, r.postX, r.postZ, beatLength(n, r));
                } else setBeat(n, r, stationWork(key), p[0], p[2], beatLength(n, r) * 0.9);
            }
            workBeats++;
        }
        doBeat(n, r);
    }

    /** Somebody's stood there, or on their way to. Two coppers sharing one pair of boots looks fucking daft. */
    private boolean claimed(Npc n, float x, float y, float z) {
        for (Npc o : g.npcs) {
            if (o == n || !o.alive || Math.abs(o.y - y) > 1.5f) continue;
            if (Math.hypot(o.x - x, o.z - z) < 0.9) return true;
            if (o.routine != null && o.goal == Brain.Goal.CITY && g.time < o.routine.beatUntil && !Float.isNaN(o.routine.beatX) && Math.hypot(o.routine.beatX - x, o.routine.beatZ - z) < 0.9) return true;
        }
        return false;
    }

    /** An open spot a step or two from the post (a post with nothing else to see to is still not one fixed tile). */
    private float[] aroundPost(Npc n, Routine r) {
        for (int k = 0; k < 20; k++) {
            // ten people on one post is a scrum: look further out the more spots are gone, or they all freeze solid
            double ang = g.roll(n.id, r.beats * 41L + k) * Math.PI * 2, dist = 1.2 + g.roll(n.id, r.beats * 43L + k) * (k < 8 ? 1.2 : 6);
            float x = r.postX + (float) (Math.cos(ang) * dist), z = r.postZ + (float) (Math.sin(ang) * dist);
            // A clear point that is already beside the worker only changes the label on their activity; it does not make
            // them move. Require a visible step before using a short work beat as a change of place.
            if (Math.hypot(x - n.x, z - n.z) < 1.8f) continue;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(r.postY + 0.05f);
            if (g.vox.solid(bx, by, bz) || g.vox.solid(bx, by + 1, bz) || !g.vox.solid(bx, by - 1, bz)) continue;
            if (!g.vox.clear(r.postX, r.postY + 1, r.postZ, x, r.postY + 1, z)) continue;   // the same room: no step through a wall
            if (claimed(n, x, r.postY, z)) continue;
            return new float[]{x, z};
        }
        return null;
    }

    /** At leisure: a seat on a bench near the spot, a stroll about it, a while standing taking it in, or the next spot. */
    private void leisureBeat(Npc n, Routine r, DevCity.Place place, float[] at) {
        if (scenarios.play(n,place)) return;
        if (g.time < r.beatUntil && !Float.isNaN(r.beatX)) { doBeat(n, r); return; }
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        double roll = g.roll(n.id, r.beats * 19L + 11);
        leisureBeats++;
        if (roll < 0.4) {
            var bench = g.ai.brain().seatNear(n, at[0], at[1], at[2], 12, false);
            if (bench != null && bench.kind != rpg.objects.Furniture.Kind.CHAIR) { setBeat(n, r, "sitting on a bench", bench.x, bench.z, beatLength(n, r) * 1.4); r.beatSeat = bench.id; doBeat(n, r); return; }
        }
        if (roll < 0.8) {
            // A walk needs a distinct destination. Reject nearby arrival radii, occupied
            // endpoints and paths through counters. Try a shorter local walk in a crowd.
            for (int k = 0; k < 12; k++) {
                boolean local = k >= 6;
                double ang = g.roll(n.id, r.beats * 23L + k) * Math.PI * 2;
                double dist = 2 + g.roll(n.id, r.beats * 29L + k) * (local ? 1.5 : 5);
                float x = (local ? n.x : at[0]) + (float) (Math.cos(ang) * dist);
                float z = (local ? n.z : at[2]) + (float) (Math.sin(ang) * dist);
                if (Math.hypot(x - at[0], z - at[2]) > 9 || !strollOpen(n, x, z)) continue;
                setBeat(n, r, k % 2 == 0 ? "taking a stroll" : "taking it easy", x, z, beatLength(n, r));
                doBeat(n, r); return;
            }
        }
        // the next spot for the rest of the evening
        int next = drives.spot(n, SPOTS, r.leisureSpot, (int) (g.state.minutes / 1440));
        r.leisureSpot = next < 0 ? (r.leisureSpot + 1) % SPOTS.length : next;
        r.beat = ""; r.beatX = Float.NaN; r.beatUntil = -1; r.beats++;
        r.doing = "moving on";
    }

    /** How far off a door nobody stops (m). Going through's fine, and so is anybody whose job's the door. */
    private static final float DOOR_CLEAR = 2.2f;
    /** Two people stood about near each other: half turned to each other, not lined up like a police parade. */
    /** Jim: stood in a jeweler's for ten seconds facing nowhere. A few seconds at one thing, then the next. */
    private void lookAbout(Npc n) {
        // some fidget, some stare. And not one of them on the same beat as the next
        double each = 2 + 4 * g.roll(n.id, 611); long k = (long) ((g.time + 6 * g.roll(n.id, 613)) / each);
        double[] at = looked.get(n.id); if (at != null && at[0] == k) { n.wantYaw = (float) at[1]; return; }
        // the same shelf twice running is a man asleep on his feet
        lookAt(n, k); float off = at == null ? 9 : rpg.actor.Actor.wrap(n.wantYaw - (float) at[1]); if (Math.abs(off) < .45f) n.wantYaw = rpg.actor.Actor.wrap((float) at[1] + (off < 0 ? -.8f : .8f));
        if (looked.size() > 600) looked.clear(); looked.put(n.id, new double[]{k, n.wantYaw});
    }
    private final java.util.Map<Long, double[]> looked = new java.util.HashMap<>();
    private void lookAt(Npc n, long k) {
        // somebody going past gets a look before the shelf does
        if (g.roll(n.id, k * 3 + 2) < .5) for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && Math.hypot(o.vx, o.vz) > .6 && o.distTo(n) < 6 && Math.abs(o.y - n.y) < 1.5f && Math.abs(rpg.actor.Actor.wrap((float) Math.atan2(-(o.x - n.x), -(o.z - n.z)) - n.yaw)) < 1.4) { n.wantYaw = (float) Math.atan2(-(o.x - n.x), -(o.z - n.z)); return; }
        double what = g.roll(n.id, k * 3 + 1); if (what < .2) { halfTurned(n); return; }
        if (what < .4) { float[] w = window(n); if (w != null) { n.wantYaw = (float) Math.atan2(-(w[0] - n.x), -(w[1] - n.z)); return; } }
        rpg.objects.Furniture at = null; double best = 9;
        for (var o : g.objects.near(n.x, n.z, 5)) {
            if (!(o instanceof rpg.objects.Furniture f) || !f.exists() || f.seat() || Math.abs(f.floor - n.y) > 1.5f) continue;
            double q = Math.hypot(f.x - n.x, f.z - n.z) + 6 * g.roll(n.id + f.id, k); if (q < best) { best = q; at = f; }
        }
        if (at == null) halfTurned(n); else n.wantYaw = (float) Math.atan2(-(at.x - n.x), -(at.z - n.z));
    }
    /** The nearest glass at eye height, within a few metres. */
    private float[] window(Npc n) {
        int y = (int) Math.floor(n.y) + 1;
        for (int r = 1; r <= 5; r++) for (int d = 0; d < 4; d++) { int x = (int) Math.floor(n.x) + (d == 0 ? r : d == 1 ? -r : 0), z = (int) Math.floor(n.z) + (d == 2 ? r : d == 3 ? -r : 0); if (rpg.world.Blocks.glass(g.vox.block(x, y, z))) return new float[]{x + .5f, z + .5f}; }
        return null;
    }
    private void halfTurned(Npc n) {
        Npc by = null; double near = 2.8;
        for (Npc o : g.npcs) { if (o == n || !o.alive || !o.loaded || Math.abs(o.y - n.y) > 1.5f || Math.hypot(o.vx, o.vz) > .3) continue; double d = Math.hypot(o.x - n.x, o.z - n.z); if (d < near) { near = d; by = o; } }
        if (by == null) { faceRoom(n); return; }
        float at = (float) Math.atan2(-(by.x - n.x), -(by.z - n.z)), a = at + .75f, b = at - .75f;
        n.wantYaw = open(n, a) >= open(n, b) ? a : b;
    }
    private boolean strollOpen(Npc n, float x, float z) {
        // Howard: a doorway's for going through, not for standing about in
        if (g.objects.byDoor(x, n.y, z, DOOR_CLEAR)) return false;
        if (Math.hypot(x - n.x, z - n.z) < 2 || !rpg.ai.ZonePolicy.routineAllowed(n, x, z)) return false;
        int y = (int) Math.floor(n.y + 0.05f);
        for (int corner = 0; corner < 4; corner++) {
            int bx = (int)Math.floor(x + ((corner & 1) == 0 ? -n.radius : n.radius));
            int bz = (int)Math.floor(z + ((corner & 2) == 0 ? -n.radius : n.radius));
            if (g.vox.solid(bx, y, bz) || g.vox.solid(bx, y + 1, bz) || !g.vox.solid(bx, y - 1, bz)) return false;
        }
        if (!g.vox.clear(n.x, n.y + 0.6f, n.z, x, n.y + 0.6f, z)) return false;
        for (Npc other : g.npcs) {
            if (other == n || !other.alive || Math.abs(other.y - n.y) > 1.5f) continue;
            float dx = other.x - x, dz = other.z - z;
            if (dx * dx + dz * dz < 1.44f) return false;
        }
        return true;
    }

    private void setBeat(Npc n, Routine r, String what, float x, float z, double seconds) {
        if (n.seatFurniture != 0 && r.beatSeat != n.seatFurniture) g.ai.brain().seating.stand(n);
        r.beat = what; r.beatX = x; r.beatZ = z; r.beatSince = g.time; r.beatUntil = g.time + seconds; r.beats++; r.beatSeat = 0;
        if (what.equals("sitting on a bench") && g.objects.get(n.seatFurniture) == null) r.beatSeat = 0;
    }

    /** Carrying out the beat: walking to it, then the station's work, the seat taken, or a while stood about. */
    private void doBeat(Npc n, Routine r) {
        r.doing = r.beat;
        if (r.beatSeat != 0 && g.objects.get(r.beatSeat) instanceof rpg.objects.Furniture seat) {
            if (g.ai.brain().seating.sitOn(n, seat)) return;
            r.doing = "finding a seat";
            // some other arse got there first, or there's no reaching it: do something else, don't stand over them
            if (seat.taken(g, n.id) || g.ai.brain().seating.refused(n, seat) || g.time - r.beatSince > BEAT_GIVE_UP) r.beatUntil = g.time;
            return;
        }
        if (travel(n, r.beatX, n.y, r.beatZ, 0.9f)) {
            g.ai.desire(n, AiSystem.A_IDLE);
            // a stroll is over when you get there. have a look round, then do something else
            if (r.beat.startsWith("taking ")) r.beatUntil = Math.min(r.beatUntil, g.time + 4 + 6 * g.roll(n.id, r.beats * 53L));
            if (r.beat.startsWith("taking ")) lookAbout(n); else if (!r.beat.startsWith("stocking") && !r.beat.startsWith("working")) faceRoom(n);
        } else if (g.time - r.beatSince > BEAT_GIVE_UP) r.beatUntil = g.time;   // no way there: the next beat
    }
    /** Nobody stands with their nose against a wall: turn to the most open side. */
    private void faceRoom(Npc n) {
        if (open(n, n.yaw) > 0.8f) return;
        float best = -1, way = n.yaw;
        for (int i = 0; i < 8; i++) { float yaw = n.yaw + i * (float) Math.PI / 4, d = open(n, yaw); if (d > best) { best = d; way = yaw; } }
        n.wantYaw = way;
    }
    private float open(Npc n, float yaw) {
        float fx = -(float) Math.sin(yaw), fz = -(float) Math.cos(yaw);
        for (float d = 0.4f; d < 6; d += 0.4f) if (g.vox.solid((int) Math.floor(n.x + fx * d), (int) Math.floor(n.y + 1.5f), (int) Math.floor(n.z + fz * d))) return d;
        return 6;
    }
    static final String[] SPOTS = {"plaza:gather", "plaza:fountain", "park_1_6:gather", "park_6_1:gather", "park_6_6:gather", "court:hangout", "diner:seat"};
    private String leisureName(Npc n) {
        int day = (int) (g.state.minutes / 1440);
        int k = n.routine.leisureDay==day && n.routine.leisureSpot>=0 && n.routine.leisureSpot<SPOTS.length
                ? n.routine.leisureSpot : firstSpot(n,day);
        var p = DevCity.placeOrNull(SPOTS[k].split(":")[0]);
        return p == null ? "a walk" : p.name;
    }

    private boolean snackReady(Npc n) {
        return n.watch() && n.hunger>0.55f && n.duty==null && n.hunt==null && n.fightTarget==0
                && !g.law.inCustody(n) && (n.watchTarget==0 || g.time>=n.watchUntil)
                && !city.enforcement.assigned.containsKey(n.id) && !city.enforcement.busy(n.id)
                && g.time-n.routine.lastSnack>45 && n.inv.has(dark.item.CityItems.DONUT,1);
    }

    /** The nearest place that's open and they can afford, their own counter if they work at one. Whether there's any left, they find out there. */
    public Stores.Store shopFor(Npc n) {
        Routine r = n.routine; double h = g.state.hourOfDay(); boolean work = r != null && r.working(h);
        if (work && r.employer != null && FOOD.contains(r.employer)) { var own = city.stores.get(r.employer); return own != null && city.trade.open(own.id) && city.trade.affords(own, n) && !city.trade.sulking(n, own.id) ? own : null; }
        // from their post, not from where they've got to: measured on the move it changed its mind halfway there
        boolean post = work || r != null && r.visitor != null && city.trade.away;
        float x = post ? r.postX : city.trade.away ? n.homeX : n.x, z = post ? r.postZ : city.trade.away ? n.homeZ : n.z;
        Stores.Store best = null; double near = 1e9;
        for (String id : FOOD) {
            var s = city.stores.get(id); float[] at = s == null ? null : Trade.till(id);
            if (at == null || !city.trade.open(id) || city.trade.sulking(n, id) || !city.trade.affords(s, n)) continue;
            double d = Math.hypot(at[0] - x, at[2] - z) * (id.equals("storefront") ? .6 : 1);
            if (work && d > WORK_LUNCH || d >= near) continue;
            near = d; best = s;
        }
        return best;
    }
    private static final java.util.List<String> FOOD = java.util.List.of("diner", "restaurant", "store", "storefront");
    /** Whether anything's to be had, asked every couple of seconds and not every frame. */
    private String nextMeal(Npc n) {
        Routine r = n.routine; if (g.time < r.mealAsk) return r.mealAt;
        r.mealAsk = g.time + 2; return r.mealAt = city.trade.meal(n);
    }
    private String mealWords(Npc n) { String at = nextMeal(n); return Trade.HOME.equals(at) ? "something out of the cupboard" : "a meal at the " + city.stores.get(at).name; }
    /** How far anyone walks for lunch in working hours (m). Further than that they bring their own. */
    static final float WORK_LUNCH = 110;
    /**
     * The independent contact's habit: once a day, mid-afternoon, he pockets something off the store's shelves - a real
     * loss of the store's stock, and an offence anyone in the shop may see and report (the police's NPC work).
     */
    boolean petty(Npc n, double hour) {
        Routine r = n.routine;
        int day = (int) (g.state.minutes / 1440);
        return r != null && r.key.equals("contact") && hour >= 15 && hour < 17 && r.theftDay != day && !g.law.inCustody(n) && city.stores.get("store") != null && city.stores.get("store").stock("chips") + city.stores.get("store").stock("soda") > 0;
    }
    void pocket(Npc n, Routine r) {
        var place = DevCity.place("store");
        float[] at = place.point("aisle");
        if (!travel(n, at[0], at[1], at[2], 1.4f)) { n.lastOutcome = "drifting toward the store"; return; }
        var s = city.stores.get("store");
        String sku = s.stock("chips") > 0 ? "chips" : "soda";
        var line = s.line(sku);
        r.theftDay = (int) (g.state.minutes / 1440);
        if (!city.stores.take(s, sku, 1)) return;
        s.sales--; s.revenue -= line.price;   // a theft, not a sale
        var item = new rpg.item.ItemStack(line.def(), 1, s.clerk, true, 0);
        g.state.mint(line.def(), 1);
        if (!n.store(item)) g.objects.drop(item, n.x, n.y, n.z);
        rpg.objects.Furniture shelf = null; for (var e : dark.world.CityFixtures.FURNITURE.entrySet()) if (e.getKey().startsWith("store/Store shelves")) { shelf = e.getValue(); break; }
        g.law.crime(n, "THEFT", s.clerk, (int) line.price, shelf, g.state.newRequestId());
        n.lastOutcome = "pocketed a " + line.name().toLowerCase();
        n.nextThink = 0;
    }
    boolean travel(Npc n, float x, float y, float z, float within) { return g.ai.brain().travel(n, x, y, z, false, within); }
    static String clock(double hour) { return String.format("%02d:%02d", (int) hour, (int) (hour % 1 * 60)); }
}
