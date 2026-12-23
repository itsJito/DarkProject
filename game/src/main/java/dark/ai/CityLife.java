package dark.ai;

import dark.City;
import dark.econ.Money;
import dark.econ.Stores;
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
    public CityLife(Rpg g, City city) { this.g = g; this.city = city; scenarios = new Scenarios(g,this); onlookers = new Onlookers(g); habits = new Habits(g); motives = new Motives(g); space = new PersonalSpace(g, city); drives = new Drives(g); wary = new Wary(g, city); }
    /** What people do with themselves while they stand about. */
    public final Habits habits;
    /** How scared everybody is, and what they do about it. */
    public final Motives motives;
    /** Fun, company or peace and quiet: what their spare time goes on. */
    public final Drives drives;
    /** Who's giving who a funny look, and why. */
    public final Wary wary;
    /** Who's had enough of the player standing on their toes. */
    public final PersonalSpace space;

    /** The routine's goals, scored beside the brain's reactive ones (a threat, a crime to report and so on outweigh them). */
    public void score(Npc n, List<Brain.Score> s, rpg.actor.Actor threat) {
        Routine r = n.routine;
        double hour = g.state.hourOfDay();
        // tiredness shows in the walk (past half-worn, a heavier carriage)
        n.weary += (Math.max(0, Math.min(1, (n.fatigue - 0.5f) * 2)) - n.weary) * 0.2f;
        if (threat != null) { r.eatingUntil = -1; return; }
        if (g.time < r.eatingUntil) { s.add(new Brain.Score(Brain.Goal.CITY, 0.75f, "eating")); return; }
        // a visitor keeps no hours and no home: out and about where they came for, a meal when hungry
        if (r.visitor != null && r.schedule == Routine.Schedule.IDLE) {
            if (n.hunger > 0.55f && affordableMeal(n) != null) s.add(new Brain.Score(Brain.Goal.CITY, 0.35f + n.hunger * 0.5f, "hungry: a meal at the " + affordableMeal(n).name));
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
        if (n.hunger > 0.55f && !watching && affordableMeal(n) != null) s.add(new Brain.Score(Brain.Goal.CITY, 0.35f + n.hunger * 0.5f, String.format("hungry (%.0f%%): a meal at the %s", n.hunger * 100, affordableMeal(n).name)));
        if (shift && r.schedule == Routine.Schedule.PATROL && city.law.patrolAllowed(n)) s.add(new Brain.Score(Brain.Goal.PATROL, 0.55f, "on patrol (" + r.title + ")"));
        else if (shift) s.add(new Brain.Score(Brain.Goal.CITY, 0.52f, "at work: " + r.title.toLowerCase() + " at the " + DevCity.place(r.postPlace).name));
        else s.add(new Brain.Score(Brain.Goal.CITY, 0.3f, "free time: " + leisureName(n)));
        // seen enough for one day. work can wait, and the park certainly can
        if (r.home != null && !n.combatant() && motives.stress(n) >= Drives.HAD_ENOUGH) s.add(new Brain.Score(Brain.Goal.HOME, 0.33f + motives.stress(n) * 0.35f, "shaken up: going home"));
        if (petty(n, hour)) s.add(new Brain.Score(Brain.Goal.CITY, 0.6f, "looking for something to pocket at the store"));
        if (n.fatigue > 0.85f) s.add(new Brain.Score(Brain.Goal.SLEEP, 0.56f, String.format("worn out (%.0f%%)", n.fatigue * 100)));
        if (n.social > 0.6f && !shift && g.ai.partnerFor(n) != null) s.add(new Brain.Score(Brain.Goal.SOCIALIZE, 0.25f + n.social * 0.4f, "company: " + g.ai.partnerFor(n).name));
    }

    /** The routine's own errands, done: the walk to work and the post kept, a meal bought and eaten, an evening out. */
    public void act(Npc n, float dt) {
        Routine r = n.routine;
        if (r == null) { g.ai.desire(n, AiSystem.A_IDLE); return; }
        if (onlookers.hold(n)) return;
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
        Stores.Store meal = n.hunger > 0.55f ? affordableMeal(n) : null;
        if (meal != null) { eat(n, r, meal); return; }
        // at work with nothing to buy in reach: they eat what they brought, at their post, not half a town away
        if (n.hunger > 0.55f && r.working(hour)) {
            city.households.groceries(n); n.hunger = Math.max(0, n.hunger - 0.45f);
            r.beatX = Float.NaN;
            var seat = g.ai.brain().seatNear(n, n.x, n.y, n.z, 8, true);   // a sandwich at the desk still deserves a chair
            r.beatSeat = seat == null ? 0 : seat.id;
            r.eatingUntil = g.time + 9 + (seat == null ? 0 : Math.hypot(seat.x - n.x, seat.z - n.z) / 1.2);
            g.state.commit("NpcStaffMeal", n.id, 0, DevCity.CITY, 0, n.name + " ate a staff meal at the " + DevCity.place(r.postPlace).name);
        }
        r.mealStore = null;
        if (r.visitor != null && r.schedule == Routine.Schedule.IDLE) { visit(n, r); return; }
        // out on a Union stoppage: no work, no shift's pay; they picket outside the door instead
        if (city.roles.striking(n.id) && r.onShift(hour)) { picket(n, r); return; }
        if (r.onShift(hour)) {
            if (r.schedule==Routine.Schedule.CONSTRUCTION && works.act(g,n,this)) return;
            work(n, r, dt); return;
        }
        leisure(n, r);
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
        var place = DevCity.place(r.postPlace);
        boolean atWork = Math.hypot(n.x - r.postX, n.z - r.postZ) < 14 && Math.abs(n.y - r.postY) < 2.5f;
        if (!atWork) {
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            r.beat = ""; r.beatUntil = -1;
            if (travel(n, r.postX, r.postY, r.postZ, 0.8f)) atWork = true;
        }
        if (atWork) {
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
        long wage = city.roles.unionGross(n.id, 140);   // the Union's 5% on an active member's shift, funded by the employer
        // a legitimate wage: the employer funds the gross, 6% is withheld for the treasury
        var out = city.money.wage(store.account, n.id, 140, wage, Money.Route.CHECKING, "shift wages from " + store.name, city.ledger.newEvent());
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
        var place = DevCity.place(s.id.equals("diner") ? "diner" : s.id.equals("storefront") ? "commercial" : "store");
        float[] at = place.point(place.has("customer") ? "customer" : s.id.equals("storefront") ? "manage" : "counter");
        if (r.mealStore == null) { r.mealStore = s.id; r.mealSku = mealSku(s, n); r.mealShelf = 0; r.mealShelfTill = 0; }
        if (browsing(n, r, s)) return;
        if (!travel(n, at[0], at[1], at[2], 1.2f)) {
            r.doing = "going for food"; n.lastOutcome = "on the way to the " + s.name.toLowerCase() + " for food";
            float left = (float) Math.hypot(n.x - at[0], n.z - at[2]);
            if (Double.isNaN(r.mealTravelSince)) { r.mealTravelSince = g.time; r.mealNearest = left; }
            // a metre closer starts the clock again. it used to count the whole walk, so anyone more than eight seconds
            // from a sandwich set off, gave up and trudged back
            else if (left < r.mealNearest - 1) { r.mealTravelSince = g.time; r.mealNearest = left; }
            if (g.time - r.mealTravelSince >= 8) {
                r.mealStore = null;
                r.mealSku = null;
                r.mealTravelSince = Double.NaN;
                r.activity = Routine.Activity.WORK;
                r.doing = "made do and returned to the day";
                n.hunger = Math.min(n.hunger, 0.45f);
                n.nextThink = g.time + 0.25;
            }
            return;
        }
        r.mealTravelSince = Double.NaN;
        String sku = r.mealSku;
        String why = sku == null ? "nothing to eat on sale" : city.stores.npcBuy(s, n.id, sku, 1);
        if (why == null) {
            mealsBought++;
            float food = CityItems.NUTRITION.getOrDefault(sku, 0.3f);
            n.hunger = Math.max(0, n.hunger - Math.max(0.45f, food * 1.5f));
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
            city.households.groceries(n); n.hunger = Math.max(0, n.hunger - 0.2f);   // they make do with what is at home
            g.state.commit("NpcMealRefused", n.id, 0, DevCity.CITY, 0, n.name + " could not buy food at " + s.name + ": " + why);
        }
        r.mealStore = null;
        n.nextThink = 0;
    }

    /** Getting it down them: at a table if they found one, stood there otherwise, a bite at a time. */
    private void chew(Npc n, Routine r) {
        r.activity = Routine.Activity.EAT;
        r.doing = "eating"; n.lastOutcome = "eating";
        if (r.beatSeat != 0 && g.objects.get(r.beatSeat) instanceof rpg.objects.Furniture seat && (seat.sitter == 0 || seat.sitter == n.id)) {
            if (!g.ai.brain().seating.sitOn(n, seat)) return;   // on the way to it
        } else if (!Float.isNaN(r.beatX) && !travel(n, r.beatX, n.y, r.beatZ, 0.9f)) return;
        else { g.ai.desire(n, AiSystem.A_HOLD); faceRoom(n); }
        if (Math.hypot(n.vx, n.vz) < 0.2f && g.interact.of(n) == null)
            g.interact.begin(new rpg.interact.Work(n, rpg.interact.ItemActions.selfTarget(n), "eat", "Eating", 1.4f, false, g.time, rpg.interact.Result::ok));
    }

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
        boolean arrived = Math.hypot(n.x - at[0], n.z - at[2]) <= 10;
        if (arrived && r.zoneSince <= 0) r.zoneSince = g.time;
        if (arrived && !scenarios.grouped(n) && g.time - r.zoneSince > 60 + 90 * g.roll(n.id, (long) r.zoneSince) && city.population.moveOn(n)) {
            place = DevCity.place(r.postPlace);
            at = new float[]{r.postX, r.postY, r.postZ};
            r.doing = "heading to the " + place.name.toLowerCase();
        }
        if (Math.hypot(n.x - at[0], n.z - at[2]) > 10) {
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            r.beat = ""; r.beatUntil = -1;
            float jx = (float) (Math.floorMod(n.id * 13, 5) - 2), jz = (float) (Math.floorMod(n.id * 7, 5) - 2);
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
        for (var e : place.points.entrySet()) {
            float[] p = e.getValue();
            if (e.getKey().equals(r.postPoint) || Math.hypot(p[0] - r.postX, p[2] - r.postZ) > 14 || Math.abs(p[1] - r.postY) > 2.5f) continue;
            if (!place.inside(p[0], p[2]) && place.inside(r.postX, r.postZ)) continue;   // never out of the door while on shift
            if (THEIRS.contains(e.getKey()) || e.getKey().matches("p\\d+")) continue;
            if (e.getKey().startsWith("bed") || e.getKey().equals("cell") || e.getKey().startsWith("customer")) continue;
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

    private boolean strollOpen(Npc n, float x, float z) {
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
            if (seat.sitter != 0 && seat.sitter != n.id || g.time - r.beatSince > BEAT_GIVE_UP) r.beatUntil = g.time;
            return;
        }
        if (travel(n, r.beatX, n.y, r.beatZ, 0.9f)) {
            g.ai.desire(n, AiSystem.A_IDLE);
            // a stroll is over when you get there. have a look round, then do something else
            if (r.beat.startsWith("taking ")) r.beatUntil = Math.min(r.beatUntil, g.time + 4 + 6 * g.roll(n.id, r.beats * 53L));
            if (!r.beat.startsWith("stocking") && !r.beat.startsWith("working")) faceRoom(n);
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

    /** The same shop, for somebody whose walk there nobody watched: his own if it feeds him, else whichever is open. */
    Stores.Store shopFor(Npc n) {
        long cash = city.money.pocketOf(n.id); Routine r = n.routine; double h = g.state.hourOfDay();
        Stores.Store best = null; double bd = 1e9;
        for (String id : new String[]{"diner", "store", "storefront"}) {
            Stores.Store s = city.stores.get(id); String sku = s == null ? null : mealSku(s, n);
            if (sku == null || city.money.tax.total(city.stores.quote(s, n.id, s.line(sku), 1)) > cash) continue;
            boolean own = r != null && id.equals(r.employer), open = false;
            for (long who : city.staffOf(s)) if (g.actor(who) instanceof Npc k && k.alive && k.routine != null && k.routine.onShift(h) && !g.law.inCustody(k)) { open = true; break; }
            if (!open) continue;
            var p = DevCity.place(id.equals("storefront") ? "commercial" : id); double d = own ? 0 : r == null ? 1 : Math.hypot(p.cx() - r.postX, p.cz() - r.postZ);
            if (!own && r != null && r.working(h) && d > WORK_LUNCH) continue;
            if (d < bd) { bd = d; best = s; }
        }
        return best;
    }

    Stores.Store affordableMeal(Npc n) {
        long cash = city.money.pocketOf(n.id);
        // (gamefixes: the diner's cook walked to the General Store for lunch mid-shift, leaving the diner unserved) on shift
        // at a shop that sells food, the meal is bought at their own counter, so the shop is never left without its staff
        Routine r = n.routine;
        if (r != null && r.onShift(g.state.hourOfDay())) {
            Stores.Store own = city.stores.get(r.postPlace);
            // (the price at the till, sales tax included - what npcBuy will actually charge)
            if (own != null) { String sku = mealSku(own, n); return sku != null && city.money.tax.total(city.stores.quote(own,n.id,own.line(sku),1)) <= cash ? own : null; }
        }
        Stores.Store best = null; float bestD = Float.MAX_VALUE;
        for (String id : new String[]{"diner", "store", "storefront"}) {
            Stores.Store s = city.stores.get(id);
            if (s == null || !city.staffed(s)) continue;
            String sku = mealSku(s, n);
            if (sku == null || city.money.tax.total(city.stores.quote(s,n.id,s.line(sku),1)) > cash) continue;
            var p = DevCity.place(id.equals("storefront") ? "commercial" : id);
            float d = (float) Math.hypot(p.cx() - n.x, p.cz() - n.z) * (id.equals("storefront") ? 0.6f : 1);
            // from their post, not from where they've got to: measured on the move it changed its mind halfway there
            if (r != null && r.working(g.state.hourOfDay()) && Math.hypot(p.cx() - r.postX, p.cz() - r.postZ) > WORK_LUNCH) continue;
            if (d < bestD) { bestD = d; best = s; }
        }
        return best;
    }
    /** How far anyone walks for lunch in working hours (m). Further than that they bring their own. */
    static final float WORK_LUNCH = 110;
    static String mealSku(Stores.Store s, Npc n) {
        for (String sku : new String[]{"meal", "burger", "sandwich", "chips", "donut"}) { var l = s.line(sku); if (l != null && l.qty > 0) return sku; }
        return null;
    }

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
