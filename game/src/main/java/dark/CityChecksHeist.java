package dark;

import dark.events.Burglary;
import dark.property.Security;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.ai.Npc;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

/**
 * Stress: a break-in at a closed business, every piece of it graded where it happens - the lock picked at a back door,
 * the entry delay, the cameras and then the alarm switched off at the panel, nothing caught on tape, the till emptied,
 * the burglar gone the way they came; then the morning: the first of the staff in finds the panel off, puts it right,
 * locks the door and calls it in, and an officer comes out. Against it, an amateur who never goes near the panel: the
 * entry delay runs out, the alarm goes off, the police come running and the burglar drops it.
 */
final class CityChecksHeist {
    private CityChecksHeist() {}

    /** Waits for the hour of day (the world clock moved on, as a night passing). */
    static void hour(double h) { double now = g.state.hourOfDay(), to = ((h - now) % 24 + 24) % 24; if (to > 0.05) g.advanceTime(to * 60, "the test waits for the hour"); t.frames(3); }

    /** Begin with a quiet approach. A patrol left by another test otherwise ends the
     * event before the lock gets a turn. Officers remain on duty and can respond. */
    private static void clearApproach(Security.Building building) {
        var site = DevCity.place(building.place);
        int postIndex = 0;
        for (Npc n : g.npcs) {
            if (!n.watch() || !n.alive || g.law.inCustody(n) || n.distTo(site.cx(), site.cz()) > 65) continue;
            var station = DevCity.place("police");
            float[] post = CityChecks005.clearSpot(station.cx() + (postIndex % 6 - 3) * 2, station.z1 + 4 + postIndex / 6 * 2, 1, 1);
            postIndex++;
            g.teleport(n, post[0], DevCity.FLOOR, post[1]);
            n.nextThink = 0;
        }
    }

    static void burglary() {
        t.section("Stress: a burglar disables the alarm and cameras, then robs the till");
        CityChecks004.fresh();
        hour(2.5);
        Security.Building b = null;
        for (Security.Building x : c.security.buildings.values()) if (c.services.tillOf(x.place) != null && x.hasAlarm && x.hasCctv) b = x;
        t.need("a business with an alarm, cameras and a till to break into", b != null);
        if (b == null) return;
        String why = c.events.burglary.target() == null ? "no target (" + c.events.burglary.held(c.events) + ")" : "ok";
        System.out.println("    (heist) " + b.name + ": target " + why + "; alarm " + b.alarmOn + ", cameras " + b.cctvOn + ", way in " + (c.events.burglary.way(b) == null ? "none" : c.events.burglary.way(b).name));
        var s = c.stores.get(b.place);
        s.reconcileDrawer(c.ledger.balance(s.account));
        if (s.bundles() == 0) s.depositCash(900);
        long inTill = 0; for (int v : s.drawer) inTill += v;
        long alertsBefore = c.security.alerts; int recordsBefore = b.records.size();

        // ---- the burglary itself
        clearApproach(b);
        Burglary.Run r = c.events.burglary.start(b, false);
        t.need("the burglary starts (" + c.events.burglary.lastWhy + ")", r != null);
        if (r == null) return;
        var door = r.door;
        float[] lock = Burglary.outside(door, b);
        // Stream the street being filmed. A remote camera alone does not load the burglar.
        float[] observer = CityChecks005.clearSpot(lock[0] + 7, lock[1] + 6, 1, 1);
        g.teleport(g.player, observer[0], DevCity.FLOOR, observer[1]);
        g.reviewCam = new float[]{lock[0] + 3, DevCity.FLOOR + 2.2f, lock[1] + 3, door.x, DevCity.FLOOR + 1, door.z};
        t.drawAll = true;
        MotionQa.Track pickQa = null;
        boolean entryDelay = false, sawPanel = false, alarmOffInDelay = false, pickPose = false;
        double tillAt = -1;
        boolean capturePick = "1".equals(System.getenv("CITY_PICK_FRAMES"));
        int pickFrame = 0;
        for (int i = 0; i < 60 * 240 && !r.done; i++) {
            t.frames(1);
            if (r.phase.equals("pick") && pickQa == null) pickQa = t.motion.track("burglar picking a lock", r.n, new MotionQa.Limits().life(0.02f).clip(0.06f));
            if (r.phase.equals("pick") && r.n.tending == door.id && r.n.tendStyle == rpg.actor.Actor.TEND_FINE) pickPose = true;
            if (capturePick && r.phase.equals("pick") && ++pickFrame % 3 == 1)
                t.shot(String.format("pick-%03d", pickFrame));
            if (pickQa != null && !r.phase.equals("pick") && !r.phase.equals("approach")) {
                var res = pickQa.report(); pickQa = null;
                t.need("the lock-picking pose is clean " + res.faults, res.ok());
                g.reviewCam = null; t.drawAll = false;
            }
            if (b.entryAt >= 0) entryDelay = true;
            if (r.entered && r.n.duty != null && i % 300 == 0)
                System.out.printf("    (route) %s %.1f %.1f to %.1f %.1f %s%n", r.phase, r.n.x, r.n.z, r.n.duty.x, r.n.duty.z, r.n.lastOutcome);
            if (r.phase.equals("panel") && r.n.duty != null && r.n.duty.arrived() && !sawPanel) {
                sawPanel = true;
                float[] panel = Security.standAt(b.panel, 0.7f);
                g.reviewCam = new float[]{panel[0] + 2.2f, DevCity.FLOOR + 2.0f, panel[1] + 2.2f, b.panel.x, DevCity.FLOOR + 1.4f, b.panel.z};
                t.frames(20); t.shot("heist-panel");
                g.reviewCam = null;
            }
            if (entryDelay && !b.alarmOn && b.entryAt < 0 && !b.alert(g.time)) alarmOffInDelay = true;
            if (r.phase.equals("till") && tillAt < 0 && r.n.duty != null && r.n.duty.arrived()) tillAt = g.time;
        }
        if (pickQa != null) pickQa.report();
        t.drawAll = false; g.reviewCam = null;
        System.out.println("    (heist) " + r.detail() + "; outcome " + r.outcome);
        if ("caught".equals(r.outcome)) System.out.println("    (heist) who caught them: " + c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 6), c.apprehension.log.size()));
        t.need("the burglar kneels at the lock with the pick and wrench working", pickPose);
        t.need("the door's lock is picked", !door.locked);
        t.need("coming in starts the entry delay", entryDelay);
        t.need("the burglar keys the cameras and the alarm off at the panel inside the delay", !b.cctvOn && !b.alarmOn && alarmOffInDelay);
        t.need("no alarm goes off", c.security.alerts == alertsBefore && !b.alert(g.time));
        long ofHim = b.records.stream().filter(x -> x.subject == r.n.id && x.local()).count();
        t.need("no recording of the burglar is left on the tape (" + (b.records.size() - recordsBefore) + " new)", ofHim == 0);
        t.need("the till is emptied into the burglar's pocket ($" + r.took + " of $" + inTill + ")", r.took > 0 && s.bundles() == 0 && c.money.pocketOf(r.n.id) >= r.took);
        t.need("the burglar leaves the way they came (" + r.outcome + ")", r.done && r.outcome != null && r.outcome.startsWith("got away"));
        t.need("the break-in is on the building's record for whoever finds it (" + b.whileDown.size() + " incident(s) while it was down)", b.tampered && !b.whileDown.isEmpty());
        boolean known = false;
        for (long inc : b.whileDown) { var in = c.enforcement.incidents.get(inc); if (in != null && in.discovered) known = true; }
        t.need("the police know nothing of it yet", !known);

        // ---- the morning: the staff find it
        Npc burglar = r.n;
        if (burglar.alive) { burglar.duty = null; g.teleport(burglar, burglar.x + 200, DevCity.FLOOR, burglar.z); }
        List<Long> reported = new ArrayList<>(b.whileDown);
        if (b.tamperIncident != 0) reported.add(b.tamperIncident);
        int foundBefore = c.security.discovered;
        hour(8.6);
        Npc finder = null; double until = g.time + 240;
        while (g.time < until && c.security.discovered == foundBefore) {
            t.frames(30);
            if (finder == null && g.actor(b.checkingBy) instanceof Npc f) finder = f;
        }
        System.out.println("    (heist) the morning: " + (finder == null ? "nobody came to the panel" : finder.name + " checked the panel") + "; " + String.join(" | ", c.security.log.subList(Math.max(0, c.security.log.size() - 4), c.security.log.size())));
        t.need("the first of the staff in goes to the panel and finds it off", finder != null && c.security.discovered > foundBefore);
        t.need("they put the alarm and cameras back on", b.alarmOn && b.cctvOn && !b.tampered);
        t.need("they lock the picked door", door.locked || door.open);
        boolean nowKnown = false;
        for (long inc : reported) { var in = c.enforcement.incidents.get(inc); if (in != null && in.discovered) nowKnown = true; }
        t.need("they call it in: the police have the break-in", nowKnown);
        Npc coming = null;
        // Dispatch may have advanced to scene work by the next observation.
        for (int tick = 0; tick <= 60 && coming == null; tick++) {
            if (tick > 0) t.frames(10);
            for (Npc o : g.npcs) if (o.alive && o.watch() && o.duty != null && reported.contains(o.duty.incident)
                    && (o.duty.kind == rpg.ai.Duty.Kind.RESPOND || o.duty.kind == rpg.ai.Duty.Kind.SCENE)) coming = o;
        }
        t.need("an officer comes out to the break-in", coming != null);

        // ---- the amateur: never goes near the panel, the alarm catches him
        CityChecks004.fresh();
        hour(2.5);
        door.setLocked(g, true);
        s.reconcileDrawer(c.ledger.balance(s.account));
        if (s.bundles() == 0) s.depositCash(600);
        long alerts = c.security.alerts;
        clearApproach(b);
        Burglary.Run a = c.events.burglary.start(b, true);
        t.need("an amateur's break-in starts", a != null);
        if (a == null) return;
        Npc responder = null; boolean ranOff = false;
        for (int i = 0; i < 60 * 150 && !a.done; i++) {
            t.frames(1);
            if (a.phase.equals("flee")) ranOff = true;
            if (responder == null) for (Npc o : g.npcs) if (o.alive && o.watch() && o.duty != null && o.duty.kind == rpg.ai.Duty.Kind.RESPOND && o.duty.incident == b.alertIncident && b.alertIncident != 0) responder = o;
        }
        System.out.println("    (heist) amateur: " + a.detail() + "; alarm raised " + (c.security.alerts > alerts) + ", responder " + (responder == null ? "none" : responder.name));
        t.need("with nobody keying it off, the entry delay runs out and the alarm goes off", c.security.alerts > alerts);
        t.need("the alarm sends an officer running", responder != null);
        t.need("the amateur drops it and runs when the alarm goes", ranOff);
        if (a.n.alive) a.n.duty = null;
    }
}
