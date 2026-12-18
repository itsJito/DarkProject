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
    public CityLife(Rpg g, City city) { this.g = g; this.city = city; scenarios = new Scenarios(g,this); }

    /** The routine's goals, scored beside the brain's reactive ones (a threat, a crime to report and so on outweigh them). */
    public void score(Npc n, List<Brain.Score> s, rpg.actor.Actor threat) {
        Routine r = n.routine;
        double hour = g.state.hourOfDay();
        // tiredness shows in the walk (past half-worn, a heavier carriage)
        n.weary += (Math.max(0, Math.min(1, (n.fatigue - 0.5f) * 2)) - n.weary) * 0.2f;
        if (threat != null) return;
        // a visitor keeps no hours and no home: out and about where they came for, a meal when hungry
        if (r.visitor != null) {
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
        if (petty(n, hour)) s.add(new Brain.Score(Brain.Goal.CITY, 0.6f, "looking for something to pocket at the store"));
        if (n.fatigue > 0.85f) s.add(new Brain.Score(Brain.Goal.SLEEP, 0.56f, String.format("worn out (%.0f%%)", n.fatigue * 100)));
        if (n.social > 0.6f && !shift && g.ai.partnerFor(n) != null) s.add(new Brain.Score(Brain.Goal.SOCIALIZE, 0.25f + n.social * 0.4f, "company: " + g.ai.partnerFor(n).name));
    }

    /** The routine's own errands, done: the walk to work and the post kept, a meal bought and eaten, an evening out. */
    public void act(Npc n, float dt) {
        Routine r = n.routine;
        if (r == null) { g.ai.desire(n, AiSystem.A_IDLE); return; }
        double hour = g.state.hourOfDay();
        if (snackReady(n)) {
            var donut=dark.item.CityItems.DONUT;
            r.doing="having a strawberry donut";
            if (g.interact.of(n)==null && Math.hypot(n.vx,n.vz)<0.2f) g.items.perform(n,n.inv.first(donut),"eat");
            g.ai.desire(n,AiSystem.A_IDLE);
            return;
        }
        if (petty(n, hour)) { pocket(n, r); return; }
        Stores.Store meal = n.hunger > 0.55f ? affordableMeal(n) : null;
        if (meal != null) { eat(n, r, meal); return; }
        // on shift at a shop that cannot serve them (sold out, or short of cash): they make do with a staff meal at their
        // post rather than walk off and leave it unstaffed
        if (n.hunger > 0.55f && r.onShift(hour) && city.stores.get(r.postPlace) != null) {
            n.hunger = Math.max(0, n.hunger - 0.45f);
            g.state.commit("NpcStaffMeal", n.id, 0, DevCity.CITY, 0, n.name + " ate a staff meal at the " + DevCity.place(r.postPlace).name);
        }
        r.mealStore = null;
        if (r.visitor != null) { visit(n, r); return; }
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

    private void eat(Npc n, Routine r, Stores.Store s) {
        r.activity = Routine.Activity.EAT;
        var place = DevCity.place(s.id.equals("diner") ? "diner" : s.id.equals("storefront") ? "commercial" : "store");
        float[] at = place.point(place.has("customer") ? "customer" : s.id.equals("storefront") ? "manage" : "counter");
        if (r.mealStore == null) { r.mealStore = s.id; r.mealSku = mealSku(s, n); }
        if (!travel(n, at[0], at[1], at[2], 1.2f)) {
            r.doing = "going for food"; n.lastOutcome = "on the way to the " + s.name.toLowerCase() + " for food";
            if (Double.isNaN(r.mealTravelSince)) r.mealTravelSince = g.time;
            // A meal is optional; an unreachable shop must not hold a resident on the same route for an entire shift.
            // After eight seconds of no progress they make do, drop the destination and resume their schedule.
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
            g.ai.say(n, "Thanks.");
            g.state.commit("NpcMeal", n.id, 0, DevCity.CITY, 0, n.name + " bought " + sku + " at " + s.name);
        } else {
            mealsRefused++;
            n.hunger = Math.max(0, n.hunger - 0.2f);   // they make do with what is at home
            g.state.commit("NpcMealRefused", n.id, 0, DevCity.CITY, 0, n.name + " could not buy food at " + s.name + ": " + why);
        }
        r.mealStore = null;
        n.nextThink = 0;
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
        if (arrived && g.time - r.zoneSince > 60 + 90 * g.roll(n.id, (long) r.zoneSince) && city.population.moveOn(n)) {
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

    private void leisure(Npc n, Routine r) {
        r.activity = Routine.Activity.LEISURE;
        int day = (int) (g.state.minutes / 1440);
        if (r.leisureDay != day || r.leisureSpot < 0 || r.leisureSpot>=SPOTS.length) {
            r.leisureDay = day;
            r.leisureSpot = firstSpot(n,day);
            r.beatUntil=-1;
        }
        String[] spot = SPOTS[r.leisureSpot].split(":");
        var place = DevCity.placeOrNull(spot[0]);
        if (place == null || !place.has(spot[1])) { g.ai.desire(n, AiSystem.A_WANDER); return; }
        float[] at = place.point(spot[1]);
        if (sceneNearby(n,at[0],at[2])) {
            r.leisureSpot=(r.leisureSpot+1)%SPOTS.length;
            r.beatUntil=-1;
            r.doing="giving the police room";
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
    static final float BEAT_MIN = 20, BEAT_MAX = 42, BEAT_GIVE_UP = 18;
    public long workBeats, leisureBeats;

    private double beatLength(Npc n, Routine r) { return BEAT_MIN + (BEAT_MAX - BEAT_MIN) * g.roll(n.id, r.beats * 7L + 3); }

    /** The stations of a workplace: its own points inside it (the counter, the aisle, the stock, the desk...), the post first. */
    private java.util.List<String> stations(DevCity.Place place, Routine r) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (var e : place.points.entrySet()) {
            float[] p = e.getValue();
            if (e.getKey().equals(r.postPoint) || Math.hypot(p[0] - r.postX, p[2] - r.postZ) > 14 || Math.abs(p[1] - r.postY) > 2.5f) continue;
            if (!place.inside(p[0], p[2]) && place.inside(r.postX, r.postZ)) continue;   // never out of the door while on shift
            if (e.getKey().startsWith("bed") || e.getKey().equals("cell") || e.getKey().startsWith("customer")) continue;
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
        if (key.contains("bed") || key.contains("ward")) return "checking on the beds";
        if (key.contains("seat") || key.contains("table") || key.contains("booth")) return "clearing the tables";
        return "seeing to the " + key.replace('_', ' ');
    }

    /** At work: the post most of the time, the workplace's other stations in turn; anyone waiting at the post comes first. */
    private void workBeat(Npc n, Routine r, DevCity.Place place) {
        // a customer at the counter: back to the post to serve them
        boolean waiting = false;
        if (g.player.alive && Math.hypot(g.player.x - r.postX, g.player.z - r.postZ) < 2.6f) waiting = true;
        else for (Npc o : g.npcs) if (o != n && o.alive && o.routine != null && o.routine.activity == Routine.Activity.EAT && Math.hypot(o.x - r.postX, o.z - r.postZ) < 2.6f) { waiting = true; break; }
        String postWork = stationWork(r.postPoint).startsWith("seeing to") ? "at work" : stationWork(r.postPoint);
        if (waiting && !r.beat.equals(postWork)) { setBeat(n, r, postWork, r.postX, r.postZ, 20); workBeats++; }
        if (g.time >= r.beatUntil || Float.isNaN(r.beatX)) {
            var others = stations(place, r);
            // the post about half the time, but never twice running: after the post, a station or a step away from it
            boolean lastAtPost = !Float.isNaN(r.beatX) && Math.hypot(r.beatX - r.postX, r.beatZ - r.postZ) < 0.5f;
            boolean post = !lastAtPost && g.roll(n.id, r.beats * 13L + 1) < 0.55;
            float[] near = !post && (others.isEmpty() || g.roll(n.id, r.beats * 37L + 9) < 0.3) ? aroundPost(n, r) : null;
            if (post || others.isEmpty() && near == null) setBeat(n, r, postWork, r.postX, r.postZ, beatLength(n, r));
            else if (near != null) setBeat(n, r, postWork, near[0], near[1], beatLength(n, r) * 0.6);
            else {
                String key = others.get((int) Math.floor(g.roll(n.id, r.beats * 17L + 5) * others.size()) % others.size());
                float[] p = place.point(key);
                if (Math.hypot(p[0] - n.x, p[2] - n.z) < 1.8f) {
                    float[] step = aroundPost(n, r);
                    if (step != null) setBeat(n, r, stationWork(key), step[0], step[1], beatLength(n, r) * 0.6);
                    else setBeat(n, r, postWork, r.postX, r.postZ, beatLength(n, r));
                } else setBeat(n, r, stationWork(key), p[0], p[2], beatLength(n, r) * 0.7);
            }
            workBeats++;
        }
        doBeat(n, r);
    }

    /** An open spot a step or two from the post (a post with nothing else to see to is still not one fixed tile). */
    private float[] aroundPost(Npc n, Routine r) {
        for (int k = 0; k < 8; k++) {
            double ang = g.roll(n.id, r.beats * 41L + k) * Math.PI * 2, dist = 1.2 + g.roll(n.id, r.beats * 43L + k) * 1.2;
            float x = r.postX + (float) (Math.cos(ang) * dist), z = r.postZ + (float) (Math.sin(ang) * dist);
            // A clear point that is already beside the worker only changes the label on their activity; it does not make
            // them move. Require a visible step before using a short work beat as a change of place.
            if (Math.hypot(x - n.x, z - n.z) < 1.8f) continue;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(r.postY + 0.05f);
            if (g.vox.solid(bx, by, bz) || g.vox.solid(bx, by + 1, bz) || !g.vox.solid(bx, by - 1, bz)) continue;
            if (!g.vox.clear(r.postX, r.postY + 1, r.postZ, x, r.postY + 1, z)) continue;   // the same room: no step through a wall
            return new float[]{x, z};
        }
        return null;
    }

    /** At leisure: a seat on a bench near the spot, a stroll about it, a while standing taking it in, or the next spot. */
    private void leisureBeat(Npc n, Routine r, DevCity.Place place, float[] at) {
        if (place.has("chat0") && scenarios.play(n,place)) return;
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
        r.leisureSpot = (r.leisureSpot + 1 + (int) Math.floorMod(n.id, SPOTS.length - 1)) % SPOTS.length;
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
            if (!g.ai.brain().seating.sitOn(n, seat) && g.time - r.beatSince > BEAT_GIVE_UP) r.beatUntil = g.time;   // taken, or out of reach
            return;
        }
        if (travel(n, r.beatX, n.y, r.beatZ, 0.9f)) {
            g.ai.desire(n, AiSystem.A_IDLE);
        } else if (g.time - r.beatSince > BEAT_GIVE_UP) r.beatUntil = g.time;   // no way there: the next beat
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
            if (d < bestD) { bestD = d; best = s; }
        }
        return best;
    }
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
