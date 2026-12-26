package dark.life;

import dark.City;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.objects.Corpse;

/**
 * What happens to the dead (gamefixes: EMS collects every reported body; bodies decompose). Every body in the city is
 * tracked from the moment of death until it is gone:
 * <ul>
 * <li><b>Reported.</b> A body is reported when a resident sees it (after the time a call takes), when the police open a
 *     scene over it, or when the player calls EMS near it.</li>
 * <li><b>Collected.</b> A reported body always gets an EMS unit: a crew on its scene (Ems), the lead walking to it, waits
 *     while the police still work an active scene round it, bags it, carries it to the hospital and cremates it in the
 *     crematory's retort. A unit hurt, killed or pulled away leaves the body reported, and the next free unit takes it.</li>
 * <li><b>Decomposed.</b> A body nobody collects goes through four stages within one game day: fresh (0), bloated (1),
 *     active decay (2) and skeletal (3), six game hours apart. At the end of the day what is left is gone.</li>
 * </ul>
 * Everything is saved: a body found after loading is in the same stage, with the same report and the same unit coming.
 */
public final class Remains {
    public enum Phase { LYING, REPORTED, ASSIGNED, BAGGING, CARRYING, CREMATING, GONE }
    public static final class Body {
        public final long npc;
        public double diedAt;            // world minutes
        public double reportedAt = -1;   // game seconds (the call goes through then)
        public long unit;
        double lastProgress;
        double sceneArrival = Double.NaN;
        float closest;
        long stalledUnit;
        double retryAt;
        public Phase phase = Phase.LYING;
        public double phaseAt;
        /** The body rides with its unit without a ragdoll (a carry that could not be held through a doorway). */
        public boolean stretcher;
        Body(long npc, double diedAt) { this.npc = npc; this.diedAt = diedAt; }
        public int stage(double nowMinutes) { return (int) Math.min(3, Math.max(0, (nowMinutes - diedAt) / STAGE_MINUTES)); }
    }
    /** Six game hours a stage; the fourth ends the day and the body with it. */
    public static final double STAGE_MINUTES = 360, GONE_MINUTES = 1440;
    /** How far a resident notices a body, and how long their call takes to get through. */
    public static final float SEE = 14;
    public static final double CALL_DELAY = 15, BAG_SECONDS = 5, CREMATE_SECONDS = 8, SCENE_WAIT = 90;
    public static final String[] STAGES = {"fresh", "bloated", "decaying", "skeletal"};

    private final Rpg g;
    private final City city;
    public final Map<Long, Body> bodies = new LinkedHashMap<>();
    public long reported, collected, cremated, decomposed;

    public Remains(Rpg g, City city) { this.g = g; this.city = city; }

    /** Whether a dead resident is the city's to collect (not downed and recoverable, not a test fixture that respawns). */
    private boolean truly(Npc n) {
        return !n.alive && n.corpse != 0 && !city.recovery.isDowned(n) && n.role != Npc.Role.MUGGER && n.role != Npc.Role.THUG;
    }
    public Body of(Npc n) { return bodies.get(n.id); }
    /** The stage a body is in (0 fresh .. 3 skeletal), or -1 when it is not a tracked body. */
    public int stage(Npc n) { Body b = bodies.get(n.id); return b == null ? -1 : b.stage(g.state.minutes); }

    /** A body reported by a call (the player's, from Emergency Services) within reach of where the call was made. */
    public int reportNear(float x, float z, float within) {
        int n = 0;
        for (Body b : bodies.values()) if (b.phase == Phase.LYING && g.actor(b.npc) instanceof Npc d && Math.hypot(d.x - x, d.z - z) <= within) { report(b, "an emergency call"); n++; }
        return n;
    }
    void report(Body b, String how) {
        if (b.phase != Phase.LYING) return;
        b.phase = Phase.REPORTED; b.reportedAt = g.time; b.phaseAt = g.time;
        reported++;
        g.state.commit("BodyReported", 0, b.npc, DevCity.CITY, 0, g.nameOf(b.npc) + " reported by " + how);
    }

    private int tick;
    public void update(float dt) {
        // newly dead (cheap: the list is walked a few times a second)
        if ((tick++ & 7) == 0) for (Npc n : g.npcs) if (truly(n) && !bodies.containsKey(n.id)) {
            bodies.put(n.id, new Body(n.id, g.state.minutes));
            g.state.commit("BodyRecorded", 0, n.id, DevCity.CITY, 0, n.name);
        }
        for (Body b : new ArrayList<>(bodies.values())) step(b);
        bodies.values().removeIf(b -> b.phase == Phase.GONE);
    }

    private void step(Body b) {
        Npc d = g.actor(b.npc) instanceof Npc x ? x : null;
        Corpse c = d == null ? null : g.objects.get(d.corpse) instanceof Corpse cc && !cc.removed ? cc : null;
        if (d == null || d.alive || c == null && b.phase != Phase.CARRYING && b.phase != Phase.CREMATING) { release(b); b.phase = Phase.GONE; return; }
        // decay runs on the world clock whatever else happens, until the body is in a unit's hands
        int stage = b.stage(g.state.minutes);
        if (c != null && c.decay != stage) { c.decay = stage; g.state.commit("BodyDecayed", 0, b.npc, DevCity.CITY, 0, d.name + " is " + STAGES[stage]); }
        boolean handled = b.phase == Phase.BAGGING || b.phase == Phase.CARRYING || b.phase == Phase.CREMATING;
        if (!handled && g.state.minutes - b.diedAt >= GONE_MINUTES) { remove(d, c); release(b); b.phase = Phase.GONE; decomposed++; g.state.commit("BodyDecomposed", 0, b.npc, DevCity.CITY, 0, d.name + " has decomposed"); return; }
        if((b.phase==Phase.ASSIGNED || b.phase==Phase.BAGGING || b.phase==Phase.REPORTED) && city.recovery.hot(d)) {
            if(b.unit!=0) {
                Npc medic=unit(b);
                if(medic!=null) g.ai.say(medic,"Scene unsafe. Wait for clearance.");
                unassign(b);
            }
            return;
        }
        switch (b.phase) {
            case LYING -> {
                if ((tick & 15) != 0) return;
                if (c.inCare || scene(d)) { report(b, "the police at the scene"); return; }
                for (Npc w : g.npcs) {
                    // Jim: a badge or a medic has a radio. Everybody else has to pick up a phone first (dark.ai.Shock)
                    if (w == d || !w.alive || !w.loaded || w.hostileToPlayer || !w.watch() && w.role != Npc.Role.MEDIC || w.distTo(d) > SEE) continue;
                    // the one who did it doesn't phone it in, and the Family doesn't phone anybody
                    if (w.id == d.cs.lastAttacker || w.fightTarget != 0 || city.recovery.isDowned(w) || city.roles.crew(w.id) != null) continue;
                    if (!g.vox.sight(w.x, w.eyeY(), w.z, d.x, d.y + 0.3f, d.z)) continue;
                    report(b, w.name); return;
                }
            }
            case REPORTED -> {
                if (g.time - b.reportedAt < CALL_DELAY) return;
                Npc u = city.ems.unitFor(d, g.time < b.retryAt ? b.stalledUnit : 0);
                if (u == null) return;   // the call waits for a free unit
                b.unit = u.id; b.phase = Phase.ASSIGNED; b.phaseAt = g.time;
                b.lastProgress = g.time; b.closest = u.distTo(d);
                dispatch(u, d.x, d.y, d.z, "collecting a body");
                g.ai.say(u, "EMS en route to collect a body.");
                g.state.commit("BodyCollectionAssigned", u.id, b.npc, DevCity.CITY, 0, u.name + " for " + d.name);
            }
            case ASSIGNED -> {
                Npc u = unit(b);
                if (u == null) { unassign(b); return; }
                if (u.duty.x != d.x || u.duty.z != d.z) { if (Math.hypot(u.duty.x - d.x, u.duty.z - d.z) > 1.5f) dispatch(u, d.x, d.y, d.z, "collecting a body"); }
                float gap = u.distTo(d);
                if (gap < b.closest - 0.5f) { b.closest = gap; b.lastProgress = g.time; }
                // A blocked approach must not tie up the crew and the body indefinitely.
                if (gap > 2.2f || Math.abs(u.y - d.y) > 1.5f || !g.vox.sight(u.x, u.eyeY(), u.z, d.x, d.y + 0.35f, d.z)) {
                    if (g.time - b.lastProgress > 25) {
                        b.stalledUnit = u.id; b.retryAt = g.time + 12;
                        unassign(b);
                    }
                    return;
                }
                // Police clearance belongs to the scene. Navigation can reset
                // arrival when a medic steps aside or another crew takes over.
                if (Double.isNaN(b.sceneArrival)) b.sceneArrival = g.time;
                if (scene(d) && g.time - b.sceneArrival < SCENE_WAIT) return;
                b.phase = Phase.BAGGING; b.phaseAt = g.time;
                u.speechUntil=g.time-1;   // the gossip can bloody wait, there's someone dead here
                g.ai.say(u,stage>0?"No signs of life. Starting recovery.":
                        g.gore!=null && g.gore.lost(d,rpg.combat.Gore.Part.HEAD)?"Fatal head trauma. No resuscitation.":
                        city.recovery.dead.contains(d.id)?"Injuries are unsurvivable. Confirming death.":"No pulse. Begin recovery.");
                u.lookAt = d.id; u.lookUntil = g.time + BAG_SECONDS;
            }
            case BAGGING -> {
                Npc u = unit(b);
                if (u == null) { unassign(b); return; }
                if (g.time - b.phaseAt < BAG_SECONDS) return;
                collected++;
                c.inCare = true;
                var r = g.carrying.begin(u, c);
                b.stretcher = r.rejected();
                if (b.stretcher) stow(d, c, u);
                float[] at = crematory();
                b.phase = Phase.CARRYING; b.phaseAt = g.time;
                dispatch(u, at[0], at[1], at[2], "taking a body to the crematory");
                g.state.commit("BodyCollected", u.id, b.npc, DevCity.CITY, 0, d.name + (b.stretcher ? " (stretcher)" : " (carried)"));
            }
            case CARRYING -> {
                Npc u = unit(b);
                if (u == null) {
                    // the unit is gone: the body is set down where they were, still reported
                    if (b.stretcher && c != null) unstow(d, c, b);
                    if (c != null) c.inCare = false;
                    unassign(b); return;
                }
                if (!b.stretcher && u.carryBody != d.id) { if (c != null) stow(d, c, u); b.stretcher = true; }
                if (b.stretcher && c != null) { c.x = u.x; c.y = u.y + 0.9f; c.z = u.z; d.x = u.x; d.y = u.y; d.z = u.z; }
                if (!u.duty.arrived()) return;
                if (!b.stretcher) g.carrying.drop(u, false);
                b.phase = Phase.CREMATING; b.phaseAt = g.time;
                g.ai.say(u, "Into the retort.");
            }
            case CREMATING -> {
                Npc u = unit(b);
                if (g.time - b.phaseAt < CREMATE_SECONDS && u != null) return;
                remove(d, c);
                if (g.sfx != null) { float[] at = crematory(); g.sfx.play("fire", at[0], at[1] + 0.8f, at[2], 0.5f); }
                if (u != null) { u.duty = null; u.nextThink = 0; }
                cremated++;
                b.phase = Phase.GONE;
                g.state.commit("BodyCremated", b.unit, b.npc, DevCity.CITY, 0, d.name + " cremated at DevCity Hospital");
            }
            default -> { }
        }
    }

    /** A police scene still open round the body. */
    private boolean scene(Npc d) {
        return city.enforcement.perimeters.stream().anyMatch(pm -> pm.active() && pm.type.equals("SCENE") && Math.hypot(pm.x - d.x, pm.z - d.z) <= pm.r + 1);
    }
    private float[] crematory() {
        var h = DevCity.place("hospital");
        float[] p = h.point("crematory");
        return new float[]{p[0], p.length > 2 ? p[1] : DevCity.FLOOR, p.length > 2 ? p[2] : p[1]};
    }
    /** The unit still on this body's duty, or null. */
    private Npc unit(Body b) {
        if (!(g.actor(b.unit) instanceof Npc u) || !u.alive || city.ems.treating(u) || u.duty == null || u.duty.kind != Duty.Kind.RECOVER_BODY || u.duty.incident != b.npc || g.law.inCustody(u)) return null;
        return u;
    }
    private void unassign(Body b) {
        if (g.actor(b.unit) instanceof Npc u && u.duty != null && u.duty.kind == Duty.Kind.RECOVER_BODY && u.duty.incident == b.npc) { u.duty = null; u.nextThink = 0; }
        b.unit = 0; b.phase = Phase.REPORTED; b.reportedAt = g.time - CALL_DELAY; b.phaseAt = g.time; b.stretcher = false;
    }
    private void release(Body b) {
        if (g.actor(b.unit) instanceof Npc u && u.duty != null && u.duty.kind == Duty.Kind.RECOVER_BODY && u.duty.incident == b.npc) { u.duty = null; u.nextThink = 0; }
        if (b.unit != 0 && g.actor(b.unit) instanceof Npc u && u.carryBody == b.npc) g.carrying.drop(u, false);
        b.unit = 0;
    }
    /** Whether a unit is already collecting another body. */
    public boolean busy(long unit) { for (Body b : bodies.values()) if (b.unit == unit && b.phase != Phase.REPORTED && b.phase != Phase.LYING) return true; return false; }
    /** Whether a unit is past walking over: bagging or carrying, no leaving that half done. */
    public boolean handsFull(long unit) { for (Body b : bodies.values()) if (b.unit == unit && b.phase != Phase.REPORTED && b.phase != Phase.LYING && b.phase != Phase.ASSIGNED) return true; return false; }
    /** Takes a unit off a body it hasn't got to yet. The dead can bloody well wait. */
    public void callOff(long unit) { for (Body b : bodies.values()) if (b.unit == unit && b.phase == Phase.ASSIGNED) unassign(b); }
    private void dispatch(Npc u, float x, float y, float z, String why) {
        if (!u.loaded) g.ai.reload(u);
        long body = u.duty != null && u.duty.kind == Duty.Kind.RECOVER_BODY ? u.duty.incident : 0;
        for (Body b : bodies.values()) if (b.unit == u.id) body = b.npc;
        u.duty = new Duty(Duty.Kind.RECOVER_BODY, body, x, z, u.yaw, false, g.time + 900, why);
        u.duty.y = y;
        u.nextThink = 0;
    }
    /** The body on a stretcher: out of the physics, riding with its unit (drawn as nothing; the corpse travels). */
    private void stow(Npc d, Corpse c, Npc u) {
        if (d.ragdoll != 0) { g.game.commands().release(d.ragdoll); d.ragdoll = 0; }
        c.heldBy = u.id;
    }
    private void unstow(Npc d, Corpse c, Body b) { c.heldBy = 0; b.stretcher = false; c.y = rpg.world.Ground.at(c.x, c.z) + 0.2f; g.ai.ensureCorpsePhysical(d); }
    /** The body gone for good: its ragdoll released, its corpse and what it held taken with it (recorded, never duplicated). */
    private void remove(Npc d, Corpse c) {
        if (d.ragdoll != 0) { g.game.commands().release(d.ragdoll); d.ragdoll = 0; }
        if (c != null) {
            int items = 0;
            for (var s : c.contents.stacks()) { g.state.burnWhole(s); items++; }
            c.contents.clear();
            for (var slot : rpg.item.ItemDef.Slot.values()) { var s = d.eq.get(slot); if (s != null) { g.state.burnWhole(s); d.eq.set(slot, null); } }
            c.removed = true;
            if (items > 0) g.state.commit("BodyEffectsLost", 0, d.id, DevCity.CITY, 0, items + " item stack(s) with " + d.name);
        }
        d.corpse = 0;
        if (g.gore != null) g.gore.bodyGone(d);
    }

    // ------------------------------------------------------------------ save
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> rows = new ArrayList<>();
        for (Body b : bodies.values()) rows.add(List.of(b.npc, b.diedAt, b.reportedAt < 0 ? -1.0 : g.time - b.reportedAt,
                b.phase.name(), b.unit, Double.isNaN(b.sceneArrival) ? -1.0 : g.time - b.sceneArrival));
        m.put("bodies", rows);
        m.put("stats", List.of(reported, collected, cremated, decomposed));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        bodies.clear();
        for (Object o : (List<Object>) m.getOrDefault("bodies", List.of())) {
            List<Object> l = (List<Object>) o;
            Body b = new Body(((Number) l.get(0)).longValue(), ((Number) l.get(1)).doubleValue());
            double ago = ((Number) l.get(2)).doubleValue();
            b.reportedAt = ago < 0 ? -1 : g.time - ago;
            Phase p = Phase.valueOf((String) l.get(3));
            if (l.size() > 5 && l.get(5) instanceof Number wait && wait.doubleValue() >= 0)
                b.sceneArrival = g.time - wait.doubleValue();
            // a collection in progress resumes from the report: the unit is sent again (a carry is not saved mid-way)
            b.phase = p == Phase.LYING ? Phase.LYING : p == Phase.GONE ? Phase.GONE : Phase.REPORTED;
            if (b.phase == Phase.REPORTED && b.reportedAt < 0) b.reportedAt = g.time - CALL_DELAY;
            if (g.actor(b.npc) instanceof Npc d && g.objects.get(d.corpse) instanceof Corpse c) { c.inCare = false; c.heldBy = 0; }
            bodies.put(b.npc, b);
        }
        List<Object> st = (List<Object>) m.getOrDefault("stats", List.of(0, 0, 0, 0));
        reported = ((Number) st.get(0)).longValue(); collected = ((Number) st.get(1)).longValue(); cremated = ((Number) st.get(2)).longValue(); decomposed = ((Number) st.get(3)).longValue();
    }
}
