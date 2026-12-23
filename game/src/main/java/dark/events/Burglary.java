package dark.events;

import dark.City;
import dark.econ.Stores;
import dark.property.Security;
import dark.world.CityFixtures;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.objects.Door;
import rpg.objects.Furniture;

/**
 * A break-in after hours: someone who knows what they are doing gets into a closed business through a
 * locked door away from the street, goes straight to the alarm panel inside the entry delay and switches the cameras and
 * the alarm off, wipes any tape of themselves, empties the till and leaves the way they came. Nobody knows until the first
 * of the staff in finds the panel off, and calls it in.
 *
 * <p>Built from pieces any other part of the game uses: {@link #pickLock} (kneeling at a lock, the pick and the wrench
 * working), the security panel ({@link Security#set}, the entry delay {@link Security#entered}, the tape
 * {@link Security#delete}), the till ({@link dark.Services#till}) and the staff's discovery in {@link Security}.
 * Each step has its own time limit; seen by anyone, or with the alarm going off, the burglar drops it and goes.
 */
public final class Burglary implements Events.Kind {
    public static final String KIND = "burglary";
    /** Seconds kneeling at a lock before it gives. */
    static final float PICK_SECONDS = 7.5f;
    /** Between one switch at the panel and the next, and between bundles at the till (a person's pace, not a script's). */
    static final float PANEL_BEAT = 1.3f, TILL_BEAT = 0.95f;

    private final Rpg g;
    private final City city;
    /** The burglars cast so far (reused while free, as the street's muggers are). */
    final List<Long> crew = new ArrayList<>();
    public String lastWhy = "";

    public Burglary(Rpg g, City city) { this.g = g; this.city = city; }

    @Override public String id() { return KIND; }
    @Override public double cooldown() { return 3 * 1440; }
    @Override public String held(Events ev) { return target() == null ? "nowhere closed to break into" : null; }
    @Override public float weight(Events ev) { double h = g.state.hourOfDay(); return h >= 1 && h < 4.5 ? 0.8f : 0; }
    @Override public Events.Run start(Events ev) { Security.Building b = target(); return b == null ? null : start(b, false); }
    @Override public Events.Run resume(Events ev, Map<String, Object> m) {
        if (!(g.actor(((Number) m.getOrDefault("npc", 0)).longValue()) instanceof Npc n) || !n.alive) return null;
        Security.Building b = city.security.buildings.get(String.valueOf(m.get("place")));
        if (b == null) return null;
        Run r = new Run(n, b, ((Number) m.get("id")).longValue(), null, true);
        r.took = ((Number) m.getOrDefault("took", 0)).longValue();
        // a break-in left half done when the game was saved is not picked up mid-step: they get out
        r.leave("left it after a reload");
        return r;
    }

    /** A business worth it: an alarm and cameras installed, a till with cash in it, and nobody of its own there now. */
    public Security.Building target() {
        double h = g.state.hourOfDay();
        for (Security.Building b : city.security.buildings.values()) {
            if (!b.hasAlarm || b.panel == null || !b.panel.placed || b.tampered) continue;
            Stores.Store s = city.stores.get(b.place);
            Furniture till = city.services.tillOf(b.place);
            if (s == null || till == null || s.bundles() == 0) continue;
            if (staffIn(b, h)) continue;
            if (way(b) == null) continue;
            return b;
        }
        return null;
    }
    boolean staffIn(Security.Building b, double h) {
        DevCity.Place p = DevCity.placeOrNull(b.place);
        for (Npc n : g.npcs) if (n.alive && n.routine != null && b.place.equals(n.routine.postPlace) && n.routine.onShift(h) && p != null && p.inside(n.x, n.z)) return true;
        return false;
    }
    /** The way in: a locked door out of the street's view first (a service door, a stockroom's), else any locked one. */
    public Door way(Security.Building b) {
        Door best = null; int bestScore = -1;
        for (var e : CityFixtures.DOORS.entrySet()) {
            if (!e.getKey().startsWith(b.place + "/")) continue;
            Door d = e.getValue();
            if (d.removed || !d.locked || d.cellDoor || outside(d, b) == null) continue;
            String k = e.getKey().toLowerCase();
            int score = (k.contains("service") || k.contains("back") || k.contains("loading") ? 3 : k.contains("stock") ? 2 : 1);
            if (score > bestScore) { bestScore = score; best = d; }
        }
        return best;
    }
    /** The doorway's outside: where to kneel at the lock (the side not in the building), or null when both are inside. */
    public static float[] outside(Door d, Security.Building b) {
        DevCity.Place p = DevCity.placeOrNull(b.place);
        for (int s : new int[]{1, -1}) {
            float[] f = d.alongXAxis() ? d.front(d.x, d.z + s * 3) : d.front(d.x + s * 3, d.z);
            if (p == null || !p.inside(f[0], f[1])) return f;
        }
        return null;
    }

    /** One burglar sent to one building now (the director's, or a check's; skipPanel: an amateur who never goes near it). */
    public Run start(Security.Building b, boolean skipPanel) {
        Door door = way(b);
        if (door == null) { lastWhy = "no locked way in"; return null; }
        float[] out = outside(door, b);
        Npc n = cast(out);
        if (n == null) { lastWhy = "nobody to cast"; return null; }
        city.tools.give(n, dark.tools.Tools.Tool.LOCKPICK);   // a burglar comes with his own pick
        Run r = new Run(n, b, g.state.newEntityId(), door, false);
        r.skipPanel = skipPanel;
        r.begin();
        city.events.add(r);
        return r;
    }
    /** A burglar out of sight down the street from the way in: one of the crew if free, else someone new. */
    Npc cast(float[] near) {
        for (long id : crew) {
            if (!(g.actor(id) instanceof Npc n) || !n.alive || !n.loaded || g.law.inCustody(n) || city.recovery.isDowned(n)) continue;
            if (n.duty != null || n.fightTarget != 0 || city.records.stars(n.id) > 0 || city.events.of(n) != null) continue;
            return n;
        }
        float[] at = spot(near[0], near[1]);
        Npc m = dark.ai.People.make(g, dark.ai.People.Kind.HUSTLER, at[0], at[1], 0);
        if (m != null) crew.add(m.id);
        return m;
    }

    /** Open ground 18 to 30 metres from a point, outdoors and in nobody's building, with a way to it (else the point). */
    float[] spot(float x, float z) {
        for (int ring = 0; ring < 3; ring++) for (int i = 0; i < 12; i++) {
            double yaw = i * Math.PI / 6 + ring * 0.26, d = 18 + ring * 6;
            float sx = x + (float) (Math.sin(yaw) * d), sz = z + (float) (Math.cos(yaw) * d);
            float y = rpg.world.Ground.at(sx, sz);
            int bx = (int) Math.floor(sx), by = (int) Math.floor(y + 0.1f), bz = (int) Math.floor(sz);
            if (g.vox.solid(bx, by, bz) || g.vox.solid(bx, by + 1, bz) || !g.vox.solid(bx, by - 1, bz)) continue;
            if (DevCity.placeAt(sx, sz) != null || g.vox.skyLight(bx, by + 1, bz) < 0.5f) continue;
            if (!g.vox.navigation.validPoint(sx, y, sz, door -> !door.locked)) continue;
            return new float[]{sx, sz};
        }
        return new float[]{x, z};
    }

    /**
     * Kneeling at a lock and working it (the pick raking, the wrench steady): call each frame while at it. True when it
     * gives (unlocked). Anyone may use it - a burglar, a thief at a back door, the player's own lockpicking shown on them.
     */
    public static boolean pickLock(Rpg g, Actor a, Door d, double startedAt, float seconds) {
        float lx = d.x, lz = d.z, ly = d.floor + 1.0f;
        // Keep the wrists outside the closed door's solid cell. The tools
        // project forward from the hands toward the lock.
        if (d.alongXAxis()) lz += Math.copySign(.56f, a.z - d.z); else lx += Math.copySign(.56f, a.x - d.x);
        a.tending = d.id; a.tendStyle = Actor.TEND_FINE; a.tendX = lx; a.tendY = ly; a.tendZ = lz;
        if (a instanceof Npc n) n.wantYaw = (float) Math.atan2(-(lx - a.x), -(lz - a.z));
        if (g.time - startedAt < seconds) return false;
        a.tending = 0;
        d.setLocked(g, false);
        return true;
    }

    // ------------------------------------------------------------------ the run
    public final class Run extends Events.Run {
        public final Npc n;
        public final Security.Building b;
        public Door door;
        private Door inner;
        public long took;
        public boolean skipPanel, entered, panelDone, wiped;
        /** What the run saw happen, step by step (for the checks and the event history). */
        public final List<String> steps = new ArrayList<>();
        double beatAt;
        float exitX, exitZ;
        int rummaged;   // spots an amateur has turned over looking for something after an empty till

        Run(Npc n, Security.Building b, long id, Door door, boolean resumed) {
            super(KIND, id, !resumed, g.time);
            this.n = n; this.b = b; this.door = door;
        }
        @Override public long npc() { return n.id; }
        @Override public boolean involves(Npc x) { return x == n; }
        @Override public String detail() { return n.name + " at the " + b.name + (took > 0 ? ", $" + took + " taken" : "") + " (" + String.join(", ", steps) + ")"; }
        @Override public Map<String, Object> save() {
            Map<String, Object> m = super.save();
            m.put("npc", n.id); m.put("place", b.place); m.put("took", took);
            return m;
        }

        void begin() {
            float[] out = outside(door, b);
            exitX = n.x; exitZ = n.z;
            go(out[0], out[1], false, 0.4f, "making for the " + door.name.toLowerCase());
            phase("approach", g.time);
        }
        void go(float x, float z, boolean run, float within, String why) {
            n.duty = new Duty(Duty.Kind.EVENT, id, x, z, Float.NaN, run, g.time + 600, why);
            n.duty.within = within;
            n.nextThink = 0;
        }
        void step(String s) { steps.add(s); if (g.scripted) System.out.printf("      [burglary] %s (t %.1f)%n", s, g.time); }
        boolean there() { return n.duty != null && n.duty.arrived(); }
        double inPhase() { return g.time - phaseAt; }

        @Override public void update(float dt) {
            if (!n.alive || city.recovery.isDowned(n)) { end("stopped"); return; }
            if (g.law.inCustody(n) || n.restraint != 0) { end("caught"); return; }
            DevCity.Place p = DevCity.placeOrNull(b.place);
            if (!entered && p != null && p.inside(n.x, n.z)) { entered = true; step("in through the " + door.name.toLowerCase()); city.security.entered(n, b, door); }
            // seen, or the alarm going: whatever step it is, they drop it and run
            // a cop halfway across town isn't a reason to leg it, they're just some prick out for a walk till they get near the door
            boolean onTheJob = entered || !phase.equals("approach") || n.distTo(door.x, door.z) < 25;
            if (!phase.equals("flee") && !phase.equals("leave") && (b.alert(g.time) || onTheJob && Robbery.officerNear(g, n, 18) != null || n.fightTarget != 0)) {
                if (g.scripted) { Npc cop = Robbery.officerNear(g, n, 18); System.out.printf("      [burglary] dropped in %s, %.0f m from the door, by %s, fighting %s%n", phase, n.distTo(door.x, door.z), cop == null ? "nobody" : cop.name, g.nameOf(n.fightTarget)); }
                step(b.alert(g.time) ? "the alarm went off" : "seen");
                flee(); return;
            }
            switch (phase) {
                case "approach", "returnToLock" -> {
                    boolean firstAttempt = phase.equals("approach");
                    if (there()) { phase("pick", g.time); n.duty.until = g.time + 60; step("at the lock");
                        // the attempt is an offence where it is done (seen only by whoever is about; no alarm reads a pick)
                        if (firstAttempt) g.law.crime(n, "LOCKPICKING", door.owner, 0, null, g.state.newRequestId()); }
                    else if (inPhase() > 120) end("never got there");
                }
                case "pick" -> {
                    if (n.distTo(door.x, door.z) >= 1.7f || Math.abs(n.y - door.floor) > 1) {
                        n.tending = 0;
                        float[] at = outside(door, b);
                        if (at == null) { flee(); return; }
                        go(at[0], at[1], false, .4f, "returning to the lock");
                        phase("returnToLock", g.time);
                        return;
                    }
                    if (pickLock(g, n, door, phaseAt, PICK_SECONDS)) {
                        step("lock picked");
                        if (skipPanel) { float[] t = tillSpot(); go(t[0], t[1], false, 0.4f, "going for the till"); phase("till", g.time); }
                        else routeToPanel();
                    }
                }
                case "innerApproach" -> {
                    if (!inner.locked || inner.removed) { routeToPanel(); return; }
                    if (there() && n.distTo(inner.x, inner.z) < 1.7f) phase("innerPick", g.time);
                    else if (inPhase() > 30) flee();
                }
                case "innerPick" -> {
                    if (n.distTo(inner.x, inner.z) >= 1.7f) { n.tending = 0; flee(); return; }
                    if (!inner.locked || inner.removed || pickLock(g, n, inner, phaseAt, PICK_SECONDS)) {
                        n.tending = 0;
                        step("interior access");
                        routeToPanel();
                    }
                }
                case "panel" -> {
                    if (!there()) {
                        float[] at = Security.standAt(b.panel, .7f);
                        if (n.distTo(at[0], at[1]) > .85f || p == null || !p.inside(n.x, n.z) || Math.abs(n.y - b.panel.floor) > 1) {
                            if (inPhase() > 45) flee();
                            return;
                        }
                    }
                    if (beatAt == 0) beatAt = g.time + 0.5;
                    if (g.time < beatAt) return;
                    // the cameras first (the alarm going off is then not on tape), then the alarm
                    if (b.hasCctv && b.cctvOn) { city.security.set(n, b, "cctv", false); step("cameras off"); beatAt = g.time + PANEL_BEAT; return; }
                    if (b.hasAlarm && b.alarmOn) { city.security.set(n, b, "alarm", false); step("alarm off"); beatAt = g.time + PANEL_BEAT; return; }
                    panelDone = true; beatAt = 0;
                    if (ownTape() > 0 && b.recorder != null && b.recorder.placed) {
                        float[] at = Security.standAt(b.recorder, 0.7f); go(at[0], at[1], false, 0.4f, "going for the tape"); n.duty.faceYaw = at[2]; phase("tape", g.time);
                    } else { float[] t = tillSpot(); go(t[0], t[1], false, 0.4f, "going for the till"); phase("till", g.time); }
                }
                case "tape" -> {
                    if (!there()) { if (inPhase() > 40) { float[] t = tillSpot(); go(t[0], t[1], false, 0.4f, "going for the till"); phase("till", g.time); } return; }
                    if (beatAt == 0) beatAt = g.time + 1.2;
                    if (g.time < beatAt) return;
                    int gone = 0;
                    for (Security.Record r : new ArrayList<>(b.records)) if (r.subject == n.id && r.local() && city.security.delete(n, b, r.id, b.revision) == null) gone++;
                    b.recorder.reach(n, g.time, Actor.Reach.KEYPAD, 0, 1.05f, 0.4f);
                    wiped = true; step("wiped " + gone + " recording(s)"); beatAt = 0;
                    float[] t = tillSpot(); go(t[0], t[1], false, 0.4f, "going for the till"); phase("till", g.time);
                }
                case "till" -> {
                    if (!there()) { if (inPhase() > 45) leave("could not get to the till"); return; }
                    Stores.Store s = city.stores.get(b.place);
                    Furniture f = city.services.tillOf(b.place);
                    if (s == null || f == null) { leave("no till"); return; }
                    n.wantYaw = (float) Math.atan2(-(f.x - n.x), -(f.z - n.z));
                    if (beatAt == 0) beatAt = g.time + 0.6;
                    if (g.time < beatAt) return;
                    if (!s.drawerOpen) { city.services.till(n, f, s, "openTill"); step("till open"); beatAt = g.time + TILL_BEAT; return; }
                    if (s.bundles() > 0) {
                        long before = city.money.pocketOf(n.id);
                        String why = city.services.till(n, f, s, "grabCash");
                        long got = city.money.pocketOf(n.id) - before;
                        took += Math.max(0, got);
                        if (why == null && got > 0) { beatAt = g.time + TILL_BEAT; return; }
                    }
                    step("took $" + took);
                    // an amateur who finds the drawer empty doesn't just walk: they turn the place over looking for
                    // anything worth having, which is exactly how the entry delay runs out on them
                    if (took == 0 && skipPanel) { step("rummaging"); rummage(); return; }
                    leave("done");
                }
                case "rummage" -> {
                    if (there() || inPhase() > 9) { if (rummaged >= 6) { leave("nothing worth taking"); return; } rummage(); }
                }
                case "leave", "flee" -> {
                    float away = (float) Math.hypot(n.x - exitX, n.z - exitZ);
                    if (there() || away < 2 || inPhase() > 150) end(took > 0 ? (phase.equals("flee") ? "fled with $" + took : "got away with $" + took) : phase.equals("flee") ? "fled empty-handed" : "left empty-handed");
                }
                default -> { }
            }
        }
        /** Choose a reachable lock only if it opens a route to the actual panel. */
        private void routeToPanel() {
            float[] at = Security.standAt(b.panel, .7f);
            var nav = g.vox.navigation;
            if (nav.route(n.x, n.y, n.z, at[0], n.y, at[1], d -> !d.locked, false, n.id, null, g.time) == null) {
                for (var e : CityFixtures.DOORS.entrySet()) {
                    Door d = e.getValue();
                    if (!e.getKey().startsWith(b.place + "/") || d == door || !d.locked || d.removed
                            || d.cellDoor || outside(d, b) != null || Math.abs(d.floor - n.y) > 1) continue;
                    float[] side = d.front(n.x, n.z);
                    if (nav.route(n.x, n.y, n.z, side[0], n.y, side[1], q -> !q.locked, false, n.id, null, g.time) == null
                            || nav.route(side[0], n.y, side[1], at[0], n.y, at[1], q -> q == d || !q.locked, false, n.id, null, g.time) == null) continue;
                    inner = d;
                    go(side[0], side[1], true, .35f, "approaching the interior lock");
                    phase("innerApproach", g.time);
                    return;
                }
            }
            go(at[0], at[1], true, .35f, "going for the alarm panel");
            n.duty.faceYaw = at[2];
            phase("panel", g.time);
        }

        /** How many recordings of the burglar are still on the building's tape. */
        int ownTape() { int c = 0; for (Security.Record r : b.records) if (r.subject == n.id && r.local()) c++; return c; }
        float[] tillSpot() { Furniture f = city.services.tillOf(b.place); return f == null ? new float[]{n.x, n.z} : city.services.tillStand(f); }
        /** Out the way they came, at a walk (nothing to draw an eye). */
        /** Off to another shelf or corner of the place, a few seconds pulling it apart. */
        void rummage() {
            DevCity.Place p = DevCity.placeOrNull(b.place);
            if (p == null) { leave("nothing worth taking"); return; }
            long h = n.id * 31 + rummaged * 7919L;
            float fx = 0.2f + 0.6f * (float) ((h & 1023) / 1023.0), fz = 0.2f + 0.6f * (float) (((h >> 10) & 1023) / 1023.0);
            rummaged++;
            go(p.x0 + (p.x1 - p.x0) * fx, p.z0 + (p.z1 - p.z0) * fz, false, 0.8f, "rummaging");
            phase("rummage", g.time);
        }
        void leave(String why) {
            n.tending = 0;
            step("leaving: " + why);
            go(exitX, exitZ, false, 1.2f, "walking off");
            phase("leave", g.time);
        }
        void flee() {
            n.tending = 0;
            go(exitX, exitZ, true, 1.2f, "running off");
            phase("flee", g.time);
        }
        @Override protected void end(String how) {
            n.tending = 0;
            if (n.duty != null && n.duty.kind == Duty.Kind.EVENT && n.duty.incident == id) n.duty = null;
            if (!done) step(how);
            super.end(how);
        }
    }

    Map<String, Object> saveKind() { return new LinkedHashMap<>(Map.of("crew", new ArrayList<>(crew))); }
    @SuppressWarnings("unchecked")
    void loadKind(Map<String, Object> m) {
        crew.clear();
        for (Object o : (List<Object>) m.getOrDefault("crew", List.of())) crew.add(((Number) o).longValue());
    }
}
