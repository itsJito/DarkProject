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
    boolean anyoneComing() { for (long id : coming.keySet()) if (g.actor(id) instanceof Npc n && !out(n) && (r.holds(n.x, n.z) || onTheMat(n)) && !cased(n)) return true; return false; }
    /** One foot out isn't out. Whichever door it is, not the one he said he'd use. */
    private boolean onTheMat(Npc n) { for (Door d : ways()) if (Math.hypot(d.x - n.x, d.z - n.z) < 2.6) return true; return false; }
    /** Said he'd stand, and so far he has. No windows for him till he's been hurt or left on his own. */
    boolean standing(Npc s) { Choice c = chose.get(s.id); return (c == Choice.STAND || c == Choice.GUARD) && s.hp > s.maxHp() * .5f && with(s) > 0; }
    boolean givingUp(Npc n) { return coming.containsKey(n.id); }
    /** Made their mind up already: nobody else gets to park them in a corner. */
    boolean decided(Npc n) { return coming.containsKey(n.id) || slipping.containsKey(n.id) || thinkAt.containsKey(n.id) || g.time < busyTill.getOrDefault(n.id, -1d); }

    /** What his body does the second the door goes, before his head's caught up. */
    public enum Jolt { HANDS_UP, FREEZE, SHRINK, WAY_OUT, SQUARE_UP, SHIELD, FORWARD, COVER, SLOW }
    public final Map<Long, Jolt> jolted = new LinkedHashMap<>();
    private final Map<Long, Double> joltAt = new HashMap<>(); private Door gone;
    private final Map<Long, Double> outSince = new HashMap<>(); private long mouth; private double mouthTill = -9;
    /** Every gun gets lowered a touch every frame. Go up slower than that and it never leaves his hip, which is what mine did. */
    private static final float EASE = .06f;
    /** The one shouting has his gun up and pointed in there while he does it. The lamp's on the gun, so that goes in too. */
    private void threshold() {
        if (g.time > mouthTill || gone == null || !(g.actor(mouth) instanceof Npc o) || !o.alive || o.reacting || o.fightTarget != 0) return;
        Npc at = null; for (Npc s : up()) if (r.holds(s.x, s.z) && g.ai.canSee(o, s) && (at == null || s.distTo(o) < at.distTo(o))) at = s;
        float[] out = outside(gone, 1);
        float tx = at != null ? at.x : gone.x * 2 - out[0], tz = at != null ? at.z : gone.z * 2 - out[1];
        if (!o.sheathed) o.cs.aim = Math.min(1, o.cs.aim + EASE + .08f);
        o.wantYaw = face(o.x, o.z, tx, tz); o.lookUntil = -1;
    }
    /** A door's in. Nobody jumps on the same frame as the bloke next to him. */
    void went(Door d) {
        gone = d;
        // whoever's nearest the hole says who they are, straight away, before anybody's a foot inside
        Npc loud = null; for (long id : r.tactical) if (g.actor(id) instanceof Npc o && o.alive && !o.reacting && o.distTo(d.x, d.z) < 6 && (o.speech == null || g.time > o.speechUntil) && (loud == null || o.distTo(d.x, d.z) < loud.distTo(d.x, d.z))) loud = o;
        if (loud != null) { g.ai.say(loud, "Police! Search warrant! Nobody move!"); mouth = loud.id; mouthTill = g.time + 1.6; }
        for (Npc s : up()) if (!s.reacting && r.holds(s.x, s.z) && !jolted.containsKey(s.id)) joltAt.put(s.id, g.time + .04 + .3 * g.roll(s.id, d.id) + (slow(s) ? .4 : 0));
    }
    /** The hole he can actually see. Todd: everybody was jumping at whichever door went last, through two walls, with their arses to the one the police were coming through. */
    private Door hole(Npc s) {
        Door b = null; for (Door d : ways()) if (d.open && g.vox.sight(s.x, s.eyeY(), s.z, d.x, r.floor + 1.5f, d.z) && (b == null || s.distTo(d.x, d.z) < s.distTo(b.x, b.z))) b = d;
        return b == null ? gone : b;
    }
    private void jolt(Npc s) {
        Door gone = hole(s);
        Choice c = chose.get(s.id); Plan p = Ways.of(s).plan();
        Npc dear = dear(s);
        Jolt j = coming.containsKey(s.id) || c == Choice.GIVE_UP ? Jolt.HANDS_UP
                : dear != null && (c == Choice.GUARD || p == Plan.GUARD) ? Jolt.SHIELD
                : c == Choice.SLIP_OUT || c == Choice.SAVE ? Jolt.WAY_OUT
                : c == Choice.HOLE_UP || c == Choice.DUMP || p == Plan.HIDE || p == Plan.BACK_OFF ? Jolt.SHRINK
                : c == Choice.LOOK || c == Choice.CALL || c == Choice.REFUSE || p == Plan.WAIT || p == Plan.ODDS ? Jolt.FREEZE
                // they've all decided to stand. They don't all stand the same
                : p == Plan.RUSH ? Jolt.FORWARD : p == Plan.LEAD ? Jolt.COVER : slow(s) ? Jolt.SLOW : Jolt.SQUARE_UP;
        jolted.put(s.id, j); r.note(s.name + " when the door went: " + j.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' '));
        var face = j.ordinal() >= Jolt.SQUARE_UP.ordinal() ? rpg.render.Faces.Mood.ANGRY : rpg.render.Faces.Mood.AFRAID;
        rpg.render.Faces.react(g, s, face, 2.2);
        s.startleAt = g.time; s.startleX = gone.x; s.startleZ = gone.z; s.startleK = switch (j) { case SHRINK -> 1f; case HANDS_UP -> .4f; case WAY_OUT -> .6f; case FREEZE -> .5f; case SLOW -> 0; default -> .45f; };
        s.glance(g.time, gone.x, gone.z, j == Jolt.SLOW ? 2.4f : 1.1f);
        // whichever door he was watching, it's this one now. Feet as well
        if (s.duty != null && s.duty.why.equals("waiting for them to come in")) s.duty.faceYaw = face(s.duty.x, s.duty.z, gone.x, gone.z);
        switch (j) {
            case HANDS_UP -> { if (coming.get(s.id) != null) return; s.handsUpUntil = g.time + 2.4; if (s.duty != null) s.duty.faceYaw = face(s.x, s.z, gone.x, gone.z); s.wantYaw = face(s.x, s.z, gone.x, gone.z); }
            case FREEZE -> { stay(s, 1.5, "frozen"); s.wantYaw = face(s.x, s.z, gone.x, gone.z); thinkAt.put(s.id, g.time + 1.5); }
            // caught in the open with his arms in the stash: it's over for him and he knows it. Drops it, hands up, looking at them
            case SHRINK -> {
                if (g.vox.sight(s.x, s.eyeY(), s.z, gone.x, r.floor + 1.5f, gone.z)) {
                    r.dumping.remove(s.id); stay(s, 20, "hands up"); s.duty.faceYaw = s.wantYaw = face(s.x, s.z, gone.x, gone.z);
                    s.handsUpUntil = g.time + 20; city.policeArms.letGo(s);
                }
            }
            case WAY_OUT -> { Door out = slipping.get(s.id); if (out != null && out != gone) s.glance(g.time, out.x, out.z, 1.1f); }
            // her first look's at who she's looking after, then she's in front of them
            case SHIELD -> { s.glance(g.time, dear.x, dear.z, .8f); float yaw = face(dear.x, dear.z, gone.x, gone.z); go(s, dear.x - (float) Math.sin(yaw) * 1.1f, dear.z - (float) Math.cos(yaw) * 1.1f, yaw, true, 60, .6f, "waiting for them to come in"); }
            case SQUARE_UP, SLOW -> s.wantYaw = face(s.x, s.z, gone.x, gone.z);
            case FORWARD -> {
                float yaw = face(s.x, s.z, gone.x, gone.z), x = s.x - (float) Math.sin(yaw) * 1.3f, z = s.z - (float) Math.cos(yaw) * 1.3f;
                if (Math.hypot(gone.x - s.x, gone.z - s.z) > 3 && g.vox.navigation.validPoint(x, r.floor, z, q -> false) && nobody(s, x, z)) go(s, x, z, yaw, true, 60, .3f, "waiting for them to come in"); else s.wantYaw = yaw;
            }
            case COVER -> {
                float[] q = behind(s); low.add(s.id);
                if (q != null) go(s, q[0], q[1], face(q[0], q[1], gone.x, gone.z), true, 60, .4f, "waiting for them to come in"); else s.wantYaw = face(s.x, s.z, gone.x, gone.z);
            }
            default -> { }
        }
        // stood on the mat when it opens: nobody stays there, however hard they are
        if (j.ordinal() >= Jolt.SQUARE_UP.ordinal() && Math.hypot(gone.x - s.x, gone.z - s.z) < 2.4) {
            float[] q = clearSpot(s);
            if (q != null) go(s, q[0], q[1], face(q[0], q[1], gone.x, gone.z), true, 60, .3f, "waiting for them to come in");
        }
    }

    /** Takes more than a door to hurry these. */
    private static boolean slow(Npc s) { Plan p = Ways.of(s).plan(); return p == Plan.LAST || p == Plan.REFUSE; }
    private final Set<Long> low = new HashSet<>();
    private boolean nobody(Npc s, float x, float z) { for (Npc m : up()) if (m != s && (Math.hypot(m.x - x, m.z - z) < 1 || m.duty != null && Math.hypot(m.duty.x - x, m.duty.z - z) < 1)) return false; return true; }
    /** Something between his belly and the door that he can still see over. Close, or he's running about in the open. */
    private float[] behind(Npc s) {
        float[] best = null; double bd = 4;
        for (float[] p : r.rooms) {
            double d = s.distTo(p[0], p[1]);
            if (d < bd && Math.hypot(p[0] - gone.x, p[1] - gone.z) > 2.5 && !g.vox.clear(p[0], r.floor + .6f, p[1], gone.x, r.floor + .6f, gone.z) && g.vox.clear(p[0], r.floor + 1.5f, p[1], gone.x, r.floor + 1.5f, gone.z) && nobody(s, p[0], p[1])) { bd = d; best = p; }
        }
        return best;
    }
    private final Map<Long, Double> fidgetAt = new HashMap<>(), flinched = new HashMap<>();
    /** Stood there with a gun waiting for a door to come in. Nobody's a statue: the door, the bloke next to him, the other door. Every rap goes through the lot of them. */
    private void waitingAbout() {
        List<Door> ways = ways();
        unstack();
        for (Npc s : up()) {
            // picked his fight and can't see anybody: gun up at the way in, not hanging off the end of his arm
            var k = city.apprehension.cases.get(s.id);
            if (k != null && k.step == Apprehension.Step.FIGHT && s.goal != rpg.ai.Brain.Goal.FIGHT && !s.reacting && s.alive && s.main() != null && !s.main().natural && !s.sheathed) { s.cs.aim = Math.min(.85f, s.cs.aim + EASE + .06f); continue; }
            if (s.reacting || s.fightTarget != 0 || !r.holds(s.x, s.z)) continue;
            Double was = flinched.get(s.id);
            for (Door d : ways) if (g.time - d.rapAt < .5 && (was == null || was < d.rapAt)) {
                if (g.time - d.rapAt < .03 + .16 * g.roll(s.id, (long) (d.rapAt * 10))) break;
                boolean first = was == null; flinched.put(s.id, d.rapAt); if (!first && slow(s)) break;
                s.startleAt = g.time; s.startleX = d.x; s.startleZ = d.z; s.startleK = first ? .55f : .2f; if (first) s.glance(g.time, d.x, d.z, 1.4f);
                break;
            }
            if (s.duty == null || !s.duty.arrived() && !(Math.hypot(s.vx, s.vz) < .1 && "as close as I can get".equals(s.lastOutcome)) || !s.duty.why.equals("waiting for them to come in")) continue;
            if (low.contains(s.id) || chose.get(s.id) == Choice.HOLE_UP) s.sneaking = true;
            // two doors, two lots of police. He watches the ones he can see, not the door that made the most noise
            if (gone != null) {
                double near = 12; float tx = 0, tz = 0; boolean any = false;
                for (long id : r.tactical) if (g.actor(id) instanceof Npc o && o.alive && o.distTo(s) < near && g.vox.sight(s.x, s.eyeY(), s.z, o.x, o.eyeY(), o.z)) { near = o.distTo(s); tx = o.x; tz = o.z; any = true; }
                if (!any) for (Door d : ways()) if (d.open && Math.hypot(d.x - s.x, d.z - s.z) < near && g.vox.sight(s.x, s.eyeY(), s.z, d.x, r.floor + 1.5f, d.z)) { near = Math.hypot(d.x - s.x, d.z - s.z); tx = d.x; tz = d.z; any = true; }
                if (any) s.duty.faceYaw = s.wantYaw = face(s.x, s.z, tx, tz);
            }
            busyHands(s);
            if (g.time < fidgetAt.getOrDefault(s.id, 0d)) continue;
            double q = g.roll(s.id, (long) (g.time * 5)); fidgetAt.put(s.id, g.time + 1.3 + 2 * g.roll(s.id * 7, (long) (g.time * 5)));
            Npc by = null; for (Npc m : up()) if (m != s && m.distTo(s) < 7 && (by == null || m.distTo(s) < by.distTo(s))) by = m;
            Door d = ways.isEmpty() ? null : ways.get((int) (q * 97) % ways.size());
            if (q < .4 && by != null) s.glance(g.time, by.x, by.z, .8f); else if (d != null) s.glance(g.time, d.x, d.z, 1.2f);
        }
    }
    private final Map<Long, Double> doAt = new HashMap<>(), upTill = new HashMap<>(), lowTill = new HashMap<>(); private final Map<Long, Integer> did = new HashMap<>(); private double lastDid = -9; private int turn;
    /** Todd: police at the door and nothing to do but wait for it. Gun up at it, over to the wall, wave somebody back, half a step away, down on his heels. One thing, then something else, and never two of them on the same beat. */
    private void busyHands(Npc s) {
        boolean up = g.time < upTill.getOrDefault(s.id, -1d);
        if (up || upTill.containsKey(s.id)) { s.cs.aim = Math.clamp(s.cs.aim + (up ? EASE + .05f : 0), 0, .85f); if (!up && s.cs.aim <= 0) upTill.remove(s.id); }
        if (g.time < lowTill.getOrDefault(s.id, -1d)) s.sneaking = true;
        Double at = doAt.get(s.id);
        if (at == null) { doAt.put(s.id, g.time + .5 + 1.4 * g.roll(s.id, 404)); did.put(s.id, turn++); return; }
        if (g.time < at || g.time - lastDid < .45 || gone != null) return;
        int k = did.merge(s.id, 1, Integer::sum) - 1; lastDid = g.time; doAt.put(s.id, g.time + 2.6 + 2.6 * g.roll(s.id * 13, k));
        Door d = watched(s.x, s.z); if (d == null) return;
        float yaw = face(s.x, s.z, d.x, d.z);
        Npc by = null; for (Npc m : up()) if (m != s && m.distTo(s) < 6 && (by == null || m.distTo(s) < by.distTo(s))) by = m;
        boolean gun = s.main() != null && !s.main().natural && !s.sheathed;
        for (int t = 0; t < 5; t++) switch ((k + t) % 5) {
            case 0 -> { if (!gun) continue; upTill.put(s.id, g.time + 1.7); s.wantYaw = yaw; return; }
            case 1 -> { float[] q = wall(s); if (q == null) continue; go(s, q[0], q[1], face(q[0], q[1], d.x, d.z), false, 90, .25f, "waiting for them to come in"); return; }
            case 2 -> { if (by == null) continue; s.glance(g.time, by.x, by.z, 1.6f); s.palmAt = g.time; by.glance(g.time + .3, s.x, s.z, 1.1f); return; }
            case 3 -> { float x = s.x + (float) Math.sin(yaw) * .8f, z = s.z + (float) Math.cos(yaw) * .8f; if (!g.vox.navigation.validPoint(x, r.floor, z, q -> false) || !nobody(s, x, z)) continue; go(s, x, z, yaw, false, 90, .25f, "waiting for them to come in"); return; }
            default -> { lowTill.put(s.id, g.time + 2.2); return; }
        }
    }
    private double unstackAt = -9;
    /** Two people, one spot. One of them finds another. */
    private void unstack() {
        if (g.time < unstackAt) return; unstackAt = g.time + .25;
        List<Npc> all = up();
        for (Npc s : all) {
            if (r.dumping.containsKey(s.id)) continue;   // he's got his head in the stash, everybody else goes round him
            if (s.reacting || s.fightTarget != 0 || s.restraint != 0 || coming.containsKey(s.id) || slipping.containsKey(s.id) || city.apprehension.cases.containsKey(s.id) || !r.holds(s.x, s.z) || Math.hypot(s.vx, s.vz) > .2) continue;
            for (Npc m : all) if (m != s && ((m.id < s.id || r.dumping.containsKey(m.id)) && m.distTo(s) < .8 || coming.containsKey(m.id) && m.distTo(s) < 1.6)) {
                float[] q = clearSpot(s); if (q == null) break;
                Door d = gone != null ? gone : watched(q[0], q[1]);
                go(s, q[0], q[1], d == null ? s.yaw : face(q[0], q[1], d.x, d.z), false, 60, .25f, "waiting for them to come in"); break;
            }
            for (Npc m : all) if (m != s && walkingInto(m, s) && aside(s, m)) break;
        }
    }
    /** Todd: he's on his way somewhere and she's stood in the road. She shifts, he doesn't wade through her. */
    private static boolean walkingInto(Npc m, Npc s) {
        double v = Math.hypot(m.vx, m.vz), d = m.distTo(s);
        return v > .5 && d < 1.5 && (m.vx * (s.x - m.x) + m.vz * (s.z - m.z)) > .8 * v * d;
    }
    private final Set<Long> shifted = new HashSet<>();
    /** One step, one time, looking at whoever's coming. Only if he's just stood about: not sat, not working, not with his hands up. Coppers don't budge */
    private boolean aside(Npc s, Npc m) {
        if (s.seated || s.handsUpUntil > g.time || s.duty == null || !s.duty.why.equals("waiting for them to come in") || shifted.contains(s.id * 100003 + m.id)) return false;
        double v = Math.hypot(m.vx, m.vz); float ax = (float) (-m.vz / v), az = (float) (m.vx / v), side = (s.x - m.x) * ax + (s.z - m.z) * az < 0 ? -1 : 1;
        for (float k : new float[]{side, -side}) {
            float x = s.x + ax * k * .8f, z = s.z + az * k * .8f;
            if (!r.holds(x, z) || !g.vox.navigation.validPoint(x, r.floor, z, d -> false) || !g.vox.clear(s.x, r.floor + .6f, s.z, x, r.floor + .6f, z) || !nobody(s, x, z)) continue;
            shifted.add(s.id * 100003 + m.id); go(s, x, z, face(x, z, m.x, m.z), false, 60, .25f, "waiting for them to come in"); return true;
        }
        return false;
    }
    /** Nearest bit of floor that's nobody's and isn't where the door comes in. */
    private float[] clearSpot(Npc s) {
        float[] best = null; double bd = 6;
        for (float[] p : r.rooms) { double d = s.distTo(p[0], p[1]); if (d < bd && d > .9 && !byADoor(p[0], p[1]) && nobody(s, p[0], p[1])) { bd = d; best = p; } }
        return best;
    }
    /** Where the door swings, and where the first man through it wants to be. */
    private boolean byADoor(float x, float z) { for (Door d : ways()) if (Math.hypot(d.x - x, d.z - z) < 2.8) return true; return false; }
    /** Something solid to get his shoulder against, a couple of steps off. */
    private float[] wall(Npc s) {
        float[] best = null; double bd = 2.6;
        for (float[] p : r.rooms) {
            double d = s.distTo(p[0], p[1]); if (d < .7 || d > bd || !nobody(s, p[0], p[1]) || byADoor(p[0], p[1])) continue;
            int x = (int) Math.floor(p[0]), z = (int) Math.floor(p[1]), y = r.floor + 1;
            if (g.vox.solid(x + 1, y, z) || g.vox.solid(x - 1, y, z) || g.vox.solid(x, y, z + 1) || g.vox.solid(x, y, z - 1)) { bd = d; best = p; }
        }
        return best;
    }
    /** The way in he can see, or the nearest if he can't. The cupboard door isn't it. */
    private Door watched(float x, float z) {
        Door b = null; double bd = 1e9;
        for (Door d : ways()) { double q = Math.hypot(d.x - x, d.z - z) + (g.vox.sight(x, r.floor + 1.5f, z, d.x, r.floor + 1.5f, d.z) ? 0 : 8); if (q < bd) { bd = q; b = d; } }
        return b;
    }

    /** Somebody here he'd actually step in front of. Working the same corner isn't it. */
    private Npc dear(Npc s) {
        Npc best = null; float bv = .2f;
        for (Npc m : up()) {
            if (m == s || m.distTo(s) > 8) continue;
            float v = city.relations.of(s.id, m.id); for (long[] p : city.relations.partners) if (p[0] == Math.min(s.id, m.id) && p[1] == Math.max(s.id, m.id)) v = 1;
            if (v > bv) { bv = v; best = m; }
        }
        return best;
    }

    void jolts() {
        threshold();
        if (called > 0) waitingAbout();
        if (joltAt.isEmpty()) return;
        for (Npc s : up()) { Double at = joltAt.get(s.id); if (at != null && g.time >= at) { joltAt.remove(s.id); jolt(s); } }
    }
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
        Door d = watched(s.x, s.z);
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
        String l = city.roles.record(s.id, dark.role.Roles.Role.KINFOLK) != null ? switch (c) {
            case DUMP -> "Flush it! Flush all that shit!";
            case GIVE_UP -> "Don't shoot, don't shoot! I'm comin' out!";
            case SLIP_OUT -> "I ain't goin' back in there. Hell nah.";
            case LOOK -> { int n = police(s); yield n > 9 ? "It's too many of 'em out there!" : n > 0 ? "It's " + n + " of 'em out there!" : "I can't see shit!"; }
            case CALL -> "They raidin' us! Right now, bruh!";
            case REFUSE -> "Y'all better have a warrant!";
            case SAVE -> "I'm takin' mine.";
            case HOLE_UP -> "Get y'all ass back from that door!";
            case GUARD -> "Stay behind me, I got you.";
            default -> r.blown ? "They shootin' out there! It's twelve!" : "Twelve! They at the door!";
        } : switch (c) {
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
        // Todd: he said he's coming out, so he comes out. All the way, once, not stood in the door with his hands up getting cuffed on the mat
        Door mat = coming.get(s.id);
        if (by != null && !cased(s) && mat != null && !s.reacting && (r.holds(s.x, s.z) || onTheMat(s)) && g.time - outSince.computeIfAbsent(s.id, k -> g.time) < 30) by = null;
        if (by != null && !cased(s)) { walkedOut++; city.apprehension.yield(s, by, coming.get(s.id) == null ? "found with their hands up" : "came out with their hands up"); return; }
        if (cased(s)) return;
        Door d = coming.get(s.id);
        if (s.fightTarget != 0) { g.ai.calm(s); s.fightTarget = 0; }
        if (d == null) { if (s.duty == null) stay(s, 60, "giving up to the police"); return; }
        // it's locked and there's an open one: he goes out of the open one
        if (d.locked) for (Door q : ways()) if (!q.locked && (d.locked || s.distTo(q.x, q.z) < s.distTo(d.x, d.z))) d = q;
        if (r.holds(s.x, s.z) || Math.hypot(d.x - s.x, d.z - s.z) < 2.2) { float[] step = outside(d, 3.6f); go(s, step[0], step[1], Float.NaN, false, 40, .8f, "giving up to the police"); return; }
        final Door way = d;
        // out, and off to one side against the wall. Straight ahead's where the next lot are coming through
        float[] q = wallSpots.computeIfAbsent(s.id, k -> outWall(way, s));
        go(s, q[0], q[1], Float.NaN, false, 40, .8f, "giving up to the police");
    }
    private final Map<Long, float[]> wallSpots = new HashMap<>();
    private float[] outWall(Door d, Npc s) {
        float[] best = outside(d, 3.4f + (s.id % 3) * .9f), o = outside(d, 1.4f); boolean ns = Math.abs(o[0] - d.x) < .01; double bv = 1e9;
        for (float along = 5; along < 9; along += .6f) for (int side = -1; side <= 1; side += 2) {
            float x = o[0] + (ns ? along * side : 0), z = o[1] + (ns ? 0 : along * side);
            if (!g.vox.navigation.validPoint(x, r.floor, z, q -> false)) continue;
            double v = along; for (Npc m : g.npcs) if (m != s && m.alive && m.loaded && Math.hypot(m.x - x, m.z - z) < 1.1) v += 8;
            if (v < bv) { bv = v; best = new float[]{x, z}; }
        }
        return best;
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
        // he's got his spot. Somebody shouting it a second time doesn't make it a worse one
        if (s.duty != null && s.duty.why.equals("waiting for them to come in") && s.duty.until > g.time) { s.duty.until = g.time + 90; return; }
        float[] q = city.raids.nook(r, s, d, taken);
        if (q == null) { stay(s, 6, "waiting for them to come in"); return; }
        d = watched(q[0], q[1]);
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
        Door d = best == null ? watched(s.x, s.z) : watched(best[0], best[1]);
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
    public List<Door> ways() { List<Door> l = new ArrayList<>(); for (Door d : g.objects.doors()) if (!d.removed && Math.abs(d.floor - r.floor) < 2 && r.holds(d.x, d.z) && (d.x < r.x0 + 1.6 || d.x > r.x1 - .6 || d.z < r.z0 + 1.6 || d.z > r.z1 - .6)) l.add(d); return l; }
    float[] outside(Door d, float far) {
        float w = d.x - r.x0, e = r.x1 + 1 - d.x, n = d.z - r.z0, s = r.z1 + 1 - d.z, m = Math.min(Math.min(w, e), Math.min(n, s));
        return m == w ? new float[]{r.x0 - far, d.z} : m == e ? new float[]{r.x1 + 1 + far, d.z} : m == n ? new float[]{d.x, r.z0 - far} : new float[]{d.x, r.z1 + 1 + far};
    }
    /** Somebody he can see is stood near it. What he can't see he finds out the hard way. */
    private boolean covered(Npc s, Door d) { for (Npc o : g.npcs) if (o.alive && o.watch() && Math.hypot(o.x - d.x, o.z - d.z) < 9 && g.ai.canSee(s, o)) return true; return false; }
    /** Todd: running. A door nobody's stood at, or as deep in the place as he can get. Not straight at the lot who just kicked it in. */
    float[] bolt(Npc s) {
        Door d = wayOut(s); if (d != null && d != gone) return outside(d, 22);
        float[] best = null; double bv = -1e9;
        for (float[] p : r.rooms) {
            double own = s.distTo(p[0], p[1]); if (own < 1.5 || byADoor(p[0], p[1])) continue;
            double near = 30; boolean past = false;
            for (Npc o : g.npcs) if (o.alive && city.raids.on(o) && o.distTo(s) < 30) {
                double q = Math.hypot(o.x - p[0], o.z - p[1]); near = Math.min(near, q);
                if (q < own - .5) past = true;   // somebody with a gun gets there before he does
            }
            double v = near - own * .15 - (past ? 20 : 0); if (v > bv) { bv = v; best = p; }
        }
        return best;
    }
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
