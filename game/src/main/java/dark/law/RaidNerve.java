package dark.law;

import dark.City;
import dark.econ.Drug;
import dark.social.Ways;
import dark.social.Ways.Plan;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.Door;

/**
 * What everybody inside does about a warrant. They know what they've heard through the door and what they can see from
 * where they're stood, and that's all. They make their mind up at their own speed, and change it when it goes bad.
 */
public final class RaidNerve {
    public enum Choice { STAND, DUMP, SAVE, SLIP_OUT, HOLE_UP, GUARD, LOOK, CALL, REFUSE, GIVE_UP }
    private static final double AGAIN = 4;

    private final Rpg g; private final City city; private final Raids.Raid r;
    /** Everybody's last decision, and every one made, for whoever's checking. */
    public final Map<Long, Choice> chose = new LinkedHashMap<>();
    public final Map<Choice, Integer> count = new EnumMap<>(Choice.class);
    private final Map<Long, Double> thinkAt = new HashMap<>(), busyTill = new HashMap<>(), crackAt = new HashMap<>();
    private final Map<Long, Integer> badly = new HashMap<>();
    /** On their way out with their hands up, and out the back with them down. */
    final Map<Long, Door> coming = new HashMap<>();
    final Map<Long, Door> slipping = new HashMap<>();
    /** They've had a look and told the others how many. */
    private final Map<Long, Integer> counted = new HashMap<>();
    private final Set<Integer> taken = new HashSet<>();
    public int called, walkedOut, quit, carried;
    private double lineAt = -99;

    RaidNerve(Rpg g, City city, Raids.Raid r) { this.g = g; this.city = city; this.r = r; }

    /** They've been shouted at. The quick ones move first. */
    void hear() {
        called++;
        for (Npc s : up()) if (!coming.containsKey(s.id) && !slipping.containsKey(s.id)) thinkAt.put(s.id, g.time + Ways.of(s).delay() * (called > 1 ? .6 : 1));
    }
    private List<Npc> up() { List<Npc> l = new ArrayList<>(); for (long id : r.suspects) if (g.actor(id) instanceof Npc n && !out(n)) l.add(n); return l; }
    private boolean out(Npc n) { return !n.alive || city.recovery.isDowned(n) || g.law.inCustody(n) || n.restraint != 0; }
    private boolean cased(Npc n) { return city.apprehension.cases.containsKey(n.id); }
    /** Anybody still walking out with their hands up who hasn't got there. */
    boolean anyoneComing() { for (long id : coming.keySet()) if (g.actor(id) instanceof Npc n && !out(n) && r.holds(n.x, n.z) && !cased(n)) return true; return false; }
    boolean givingUp(Npc n) { return coming.containsKey(n.id); }
    /** Made their mind up already: nobody else gets to park them in a corner. */
    boolean decided(Npc n) { return coming.containsKey(n.id) || slipping.containsKey(n.id) || thinkAt.containsKey(n.id) || g.time < busyTill.getOrDefault(n.id, -1d); }

    void update() {
        for (Npc s : up()) {
            if (coming.containsKey(s.id)) { walk(s); continue; }
            if (s.fightTarget != 0) { crack(s); continue; }
            if (cased(s)) continue;
            if (slipping.containsKey(s.id)) { slip(s); continue; }
            Double at = thinkAt.get(s.id);
            if (at != null) { if (g.time < at) continue; thinkAt.remove(s.id); act(s, think(s)); continue; }
            if (called == 0 || g.time < busyTill.getOrDefault(s.id, -1d)) continue;
            // it's got worse since he last thought about it
            int bad = down(s) + (s.hp < s.maxHp() * .5f ? 1 : 0);
            if (bad > badly.getOrDefault(s.id, 0)) { badly.put(s.id, bad); thinkAt.put(s.id, g.time + Ways.of(s).delay() * .5); }
        }
    }

    /** His own lot he can see on the floor. */
    private int down(Npc s) { int k = 0; for (long id : r.suspects) if (id != s.id && g.actor(id) instanceof Npc m && (!m.alive || city.recovery.isDowned(m)) && m.distTo(s) < 14 && g.vox.sight(s.x, s.eyeY(), s.z, m.x, m.y + .4f, m.z)) k++; return k; }
    private int with(Npc s) { int k = 0; for (Npc m : up()) if (m != s && m.distTo(s) < 12 && !coming.containsKey(m.id) && !slipping.containsKey(m.id)) k++; return k; }
    private int police(Npc s) { int k = 0; for (Npc o : g.npcs) if (o.alive && o.watch() && o.distTo(s) < 26 && g.ai.canSee(s, o)) k++; return k; }

    /** What it comes to, from here, for somebody like him. */
    Choice think(Npc s) {
        Ways w = Ways.of(s); Plan p = w.plan();
        int down = down(s), mates = with(s), coppers = Math.max(police(s), counted.getOrDefault(s.id, 0));
        boolean hurt = s.hp < s.maxHp() * .5f, stash = !city.raids.stash(r).isEmpty();
        Door way = wayOut(s);
        Map<Choice, Float> v = new EnumMap<>(Choice.class);
        v.put(Choice.STAND, .34f + w.stand() + .04f * Math.min(4, mates) - (hurt ? .3f : 0) - .06f * down);
        v.put(Choice.GIVE_UP, .08f + w.give() + (hurt ? .3f : 0) + .12f * down + .1f * (called - 1) + (mates == 0 ? .14f : 0) + (coppers > mates + 1 ? .1f : 0));
        v.put(Choice.HOLE_UP, .2f + .08f * down + (hurt ? .12f : 0));
        if (way != null) v.put(Choice.SLIP_OUT, .12f + w.run() + .06f * down);
        if (stash && r.dumping.size() < 2) v.put(Choice.DUMP, .28f);
        Choice own = switch (p) {
            // whatever he was in the middle of, he finishes. Then he walks out like it was his idea
            case FINISH, GIVE_UP, TALK_OUT -> Choice.GIVE_UP;
            case SLIP_OUT -> way != null ? Choice.SLIP_OUT : Choice.HOLE_UP;
            case WATCH -> way != null ? Choice.SLIP_OUT : Choice.STAND;
            case CALL -> chose.get(s.id) == Choice.CALL ? Choice.HOLE_UP : Choice.CALL;
            case RUSH, LEAD, STAND, LAST, WAIT -> Choice.STAND;
            case SAVE -> stash && way != null ? Choice.SAVE : Choice.STAND;
            case ODDS -> coppers > mates + 1 || down > 0 ? Choice.GIVE_UP : Choice.STAND;
            case REFUSE -> Choice.REFUSE;
            case GUARD -> mates > 0 ? Choice.GUARD : Choice.STAND;
            case DUMP -> stash ? Choice.DUMP : Choice.HOLE_UP;
            case LOOK -> counted.containsKey(s.id) ? Choice.HOLE_UP : Choice.LOOK;
            case HIDE, BACK_OFF -> Choice.HOLE_UP;
        };
        v.merge(own, .3f, Float::sum);
        // these two don't, ever. Somebody has to carry them out
        if (p == Plan.LAST) { v.remove(Choice.GIVE_UP); v.remove(Choice.SLIP_OUT); }
        if (p == Plan.STAND) v.remove(Choice.SLIP_OUT);
        Choice best = Choice.STAND; float bv = -9;
        for (var e : v.entrySet()) { float q = e.getValue() + ((float) g.roll(s.id * 31 + called, e.getKey().ordinal() + 7L * down) - .5f) * .12f; if (q > bv) { bv = q; best = e.getKey(); } }
        return best;
    }

    private void act(Npc s, Choice c) {
        chose.put(s.id, c); count.merge(c, 1, Integer::sum);
        r.note(s.name + " (" + dark.social.Temperament.of(s).name().toLowerCase(java.util.Locale.ROOT) + ") " + c.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' '));
        speak(s, c);
        s.hunt = null; s.nextThink = 0;
        Door d = city.raids.nearestDoor(s);
        switch (c) {
            case GIVE_UP -> {
                city.policeArms.letGo(s);
                Door by = wayTo(s);
                coming.put(s.id, by);
                // a talker brings somebody with him, if there's anyone in earshot with half a mind to
                if (Ways.of(s).plan() == Plan.TALK_OUT) for (Npc m : up()) if (m != s && !coming.containsKey(m.id) && m.fightTarget == 0 && !cased(m) && m.distTo(s) < 9 && Ways.of(m).give() > 0) { act(m, Choice.GIVE_UP); break; }
                walk(s);
            }
            case SLIP_OUT -> { slipping.put(s.id, wayOut(s)); slip(s); }
            case DUMP -> {
                List<Container> stash = city.raids.stash(r);
                Container k = stash.get(r.dumping.size() % stash.size());
                go(s, k.x, k.z, Float.NaN, true, 40, 1.3f, "getting rid of the stash");
                r.dumping.put(s.id, -1.0);
            }
            case SAVE -> {
                Container k = near(s, city.raids.stash(r));
                go(s, k.x, k.z, Float.NaN, true, 20, 1.3f, "taking what's his");
                slipping.put(s.id, wayOut(s));
            }
            case HOLE_UP -> { city.policeArms.shoulder(s); deep(s); }
            case GUARD -> {
                city.policeArms.shoulder(s);
                Npc m = null; for (Npc o : up()) if (o != s && !coming.containsKey(o.id) && (m == null || o.hp / o.maxHp() < m.hp / m.maxHp() - .1f || o.distTo(s) < m.distTo(s) - 3)) m = o;
                if (m == null) { corner(s, d); return; }
                float yaw = d == null ? Float.NaN : face(m.x, m.z, d.x, d.z);
                float[] q = {m.x - (float) Math.sin(Float.isNaN(yaw) ? 0 : yaw) * 1.1f, m.z - (float) Math.cos(Float.isNaN(yaw) ? 0 : yaw) * 1.1f};
                go(s, q[0], q[1], yaw, true, 60, .8f, "waiting for them to come in");
            }
            case LOOK -> {
                // a gander, a count, and everybody in earshot gets the number
                if (d != null) s.wantYaw = face(s.x, s.z, d.x, d.z);
                stay(s, 2.2, "having a look");
                int n = police(s);
                for (Npc m : up()) if (m == s || m.distTo(s) < 12) { counted.merge(m.id, n, Math::max); if (m == s || Ways.of(m).plan() == Plan.ODDS) thinkAt.put(m.id, g.time + 2.2); }
            }
            case CALL -> { stay(s, 3, "on the phone"); city.life.motives.rattle(s); thinkAt.put(s.id, g.time + 3.2); }
            case REFUSE -> { if (d != null) s.wantYaw = face(s.x, s.z, d.x, d.z); stay(s, 60, "not moving"); }
            default -> {
                city.policeArms.shoulder(s);
                // can't sit still: up to the inside of the door, off to one side of it
                if (Ways.of(s).plan() == Plan.RUSH && d != null) { float[] q = beside(s, d); if (q != null) { go(s, q[0], q[1], face(q[0], q[1], d.x, d.z), true, 60, .7f, "waiting for them to come in"); return; } }
                corner(s, d);
            }
        }
    }

    /** One voice at a time. A room full of people all shouting at once isn't tense, it's a football match. */
    private void speak(Npc s, Choice c) {
        if (g.time - lineAt < 1.1) return;
        String l = switch (c) {
            case DUMP -> "Dump it! Dump all of it!";
            case GIVE_UP -> "Don't shoot! I'm coming out!";
            case SLIP_OUT -> "I'm not going back inside. No way.";
            case LOOK -> { int n = police(s); yield n > 0 ? "I count " + (n > 9 ? "too many" : n) + " of them!" : "Can't see a damn thing!"; }
            case CALL -> "They're raiding us! Right now!";
            case REFUSE -> "Come back with a warrant!";
            case SAVE -> "I'm taking mine.";
            case HOLE_UP -> "Get back from the door!";
            case GUARD -> "Stay behind me.";
            default -> r.blown ? "They're shooting outside! It's the cops!" : "Police! They're at the door!";
        };
        lineAt = g.time; s.speechUntil = g.time - 1;
        g.ai.say(s, (s.id & 1) == 0 || c == Choice.GIVE_UP || c == Choice.LOOK || c == Choice.DUMP ? l : Ways.own(s, "raid"));
    }

    /** Hands up and out of the nearest door that'll have him. No way out, he stops where he is and waits to be found. */
    private void walk(Npc s) {
        Npc by = null;
        for (Npc o : g.npcs) if (o.alive && city.raids.on(o) && !city.recovery.isDowned(o) && o.distTo(s) < 18 && g.ai.canSee(o, s) && (by == null || rank(o, s) < rank(by, s))) by = o;
        if (by != null && !cased(s)) { walkedOut++; city.apprehension.yield(s, by, coming.get(s.id) == null ? "found with their hands up" : "came out with their hands up"); return; }
        if (cased(s)) return;
        Door d = coming.get(s.id);
        if (s.fightTarget != 0) { g.ai.calm(s); s.fightTarget = 0; }
        if (d == null) { if (s.duty == null) stay(s, 60, "giving up to the police"); return; }
        float[] q = outside(d, 3.4f + (s.id % 3) * .9f);
        go(s, q[0], q[1], Float.NaN, false, 40, .8f, "giving up to the police");
    }
    /** Patrol's there for this. SWAT's hands are full. */
    private double rank(Npc o, Npc s) { return o.distTo(s) + (city.raids.clearing(o) ? 9 : 0); }

    /** Out the way nobody's stood at. There's somebody stood at it: think again. */
    private void slip(Npc s) {
        Door d = slipping.get(s.id);
        if (s.duty != null && s.duty.why.equals("taking what's his")) {
            if (!s.duty.arrived()) return;
            Container k = near(s, city.raids.stash(r));
            if (k != null && s.distTo(k.x, k.z) < 2.6f) for (int i = 0; i < k.contents.size(); i++) {
                ItemStack it = k.contents.get(i);
                if (it == null || Drug.of(it.def) == null || !s.store(it)) continue;
                k.contents.set(i, null); carried++; s.grab(g.time, k.x, k.y + .4f, k.z); r.note(s.name + " pocketed " + it.def.name); break;
            }
            s.duty = null; busyTill.put(s.id, g.time + .9);
            return;
        }
        if (g.time < busyTill.getOrDefault(s.id, -1d)) return;
        if (d == null || d.removed || covered(s, d)) { slipping.remove(s.id); thinkAt.put(s.id, g.time + .4); return; }
        float[] q = outside(d, 22);
        go(s, q[0], q[1], Float.NaN, true, 40, 2, "slipping out the back");
        if (s.distTo(q[0], q[1]) < 4) { slipping.remove(s.id); s.duty = null; city.windows.panic(s, 1); r.note(s.name + " got out"); }
    }

    /** In the middle of it, losing. Some people stop. */
    private void crack(Npc s) {
        if (g.time < crackAt.getOrDefault(s.id, -1d)) return;
        crackAt.put(s.id, g.time + AGAIN);
        Ways w = Ways.of(s);
        if (w.plan() == Plan.LAST) return;
        float hp = s.hp / s.maxHp(); int down = down(s), mates = with(s);
        if (hp > .6f && (down == 0 || mates > 0)) return;
        float p = .1f + w.give() + (hp < .35f ? .3f : hp < .6f ? .12f : 0) + .08f * down + (mates == 0 ? .15f : 0);
        if (g.roll(s.id * 17 + (long) (g.time * 4), 91) > p) return;
        Npc by = null;
        for (Npc o : g.npcs) if (o.alive && o.watch() && o.distTo(s) < 18 && !city.recovery.isDowned(o) && g.ai.canSee(s, o) && (by == null || rank(o, s) < rank(by, s))) by = o;
        if (by == null) return;
        quit++; chose.put(s.id, Choice.GIVE_UP); count.merge(Choice.GIVE_UP, 1, Integer::sum);
        lineAt = -99; speak(s, Choice.GIVE_UP);
        city.apprehension.yield(s, by, "threw it down");
        r.note(s.name + " threw it down");
    }

    // ------------------------------------------------------------------ where
    private void go(Npc s, float x, float z, float yaw, boolean run, double secs, float within, String why) {
        if (s.duty != null && s.duty.why.equals(why) && Math.hypot(s.duty.x - x, s.duty.z - z) < .4) { s.duty.until = g.time + secs; return; }
        s.duty = new Duty(Duty.Kind.EVENT, 0, x, z, yaw, run, g.time + secs, why); s.duty.within = within; s.nextThink = 0;
    }
    private void stay(Npc s, double secs, String why) { go(s, s.x, s.z, s.wantYaw, false, secs, .8f, why); busyTill.put(s.id, g.time + secs); }
    private void corner(Npc s, Door d) {
        float[] q = city.raids.nook(r, s, d, taken);
        if (q == null) { stay(s, 6, "waiting for them to come in"); return; }
        go(s, q[0], q[1], d == null ? Float.NaN : face(q[0], q[1], d.x, d.z), true, 90, .7f, "waiting for them to come in");
    }
    /** As far from the doors as the place goes. */
    private void deep(Npc s) {
        float[] best = null; double bd = -1;
        for (float[] p : r.rooms) {
            double near = 99; for (Door d : ways()) near = Math.min(near, Math.hypot(d.x - p[0], d.z - p[1]));
            near -= s.distTo(p[0], p[1]) * .35;
            for (Npc m : up()) if (m != s && m.duty != null && Math.hypot(m.duty.x - p[0], m.duty.z - p[1]) < 1.5) near -= 4;
            if (near > bd && g.vox.navigation.route(s.x, s.y, s.z, p[0], r.floor, p[1], q -> !q.locked || q.keeps(s.id), false, s.id, null, g.time) != null) { bd = near; best = p; }
        }
        Door d = city.raids.nearestDoor(s);
        if (best == null) { corner(s, d); return; }
        go(s, best[0], best[1], d == null ? Float.NaN : face(best[0], best[1], d.x, d.z), true, 90, .8f, "waiting for them to come in");
    }
    private float[] beside(Npc s, Door d) {
        float[] best = null; double bd = 1e9;
        for (float[] p : r.rooms) { double q = Math.hypot(p[0] - d.x, p[1] - d.z); if (q > 1.8 && q < 4.5 && q < bd && !(Math.abs(p[0] - d.x) < 1.2) && !(Math.abs(p[1] - d.z) < .4)) { bd = q; best = p; } }
        return best;
    }
    private static float face(float x, float z, float tx, float tz) { return (float) Math.atan2(-(tx - x), -(tz - z)); }
    private Container near(Npc s, List<Container> l) { Container b = null; for (Container c : l) if (b == null || s.distTo(c.x, c.z) < s.distTo(b.x, b.z)) b = c; return b; }
    /** The doors in the outside wall. */
    List<Door> ways() { List<Door> l = new ArrayList<>(); for (Door d : g.objects.doors()) if (!d.removed && Math.abs(d.floor - r.floor) < 2 && r.holds(d.x, d.z) && (d.x < r.x0 + 1.6 || d.x > r.x1 - .6 || d.z < r.z0 + 1.6 || d.z > r.z1 - .6)) l.add(d); return l; }
    float[] outside(Door d, float far) {
        float w = d.x - r.x0, e = r.x1 + 1 - d.x, n = d.z - r.z0, s = r.z1 + 1 - d.z, m = Math.min(Math.min(w, e), Math.min(n, s));
        return m == w ? new float[]{r.x0 - far, d.z} : m == e ? new float[]{r.x1 + 1 + far, d.z} : m == n ? new float[]{d.x, r.z0 - far} : new float[]{d.x, r.z1 + 1 + far};
    }
    /** Somebody he can see is stood near it. What he can't see he finds out the hard way. */
    private boolean covered(Npc s, Door d) { for (Npc o : g.npcs) if (o.alive && o.watch() && Math.hypot(o.x - d.x, o.z - d.z) < 9 && g.ai.canSee(s, o)) return true; return false; }
    /** A way out that isn't the one being hammered on. */
    private Door wayOut(Npc s) {
        Door b = null;
        for (Door d : ways()) {
            if (d.locked && !d.keeps(s.id) || covered(s, d) || city.breaches.byDoor.containsKey(d.id) && Math.hypot(s.x - d.x, s.z - d.z) < 9) continue;
            if (b == null || s.distTo(d.x, d.z) < s.distTo(b.x, b.z)) b = d;
        }
        return b;
    }
    private Door wayTo(Npc s) {
        Door b = null;
        for (Door d : ways()) {
            float[] q = outside(d, 3.4f);
            if (b != null && s.distTo(d.x, d.z) >= s.distTo(b.x, b.z)) continue;
            if (g.vox.navigation.route(s.x, s.y, s.z, q[0], r.floor, q[1], o -> !o.locked || o.keeps(s.id), false, s.id, null, g.time) != null) b = d;
        }
        return b;
    }
}
