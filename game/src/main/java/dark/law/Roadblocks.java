package dark.law;

import dark.City;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.objects.Furniture;

/**
 * Shutting the road. At three stars a copper who isn't already in it goes round the front and drags barriers out; more of
 * them and no gaps the worse it gets. Nothing's there until somebody turns up to put it there, and it all goes back after.
 */
public final class Roadblocks {
    private final Rpg g; private final City city;
    public Roadblocks(Rpg g, City city) { this.g = g; this.city = city; }

    public static final class Block {
        public final long incident; public long officer; public final float x, z; public final boolean acrossX; final int lo, hi;
        public final List<Furniture> barriers = new ArrayList<>();
        double next; final double since; int stars;
        Block(long incident, float x, float z, boolean acrossX, int lo, int hi, double since) { this.incident = incident; this.x = x; this.z = z; this.acrossX = acrossX; this.lo = lo; this.hi = hi; this.since = since; }
        public boolean up() { return !barriers.isEmpty(); }
    }
    public final List<Block> blocks = new ArrayList<>();
    /** How many have gone up. */
    public int raised;
    private double last;

    static int wanted(int stars) { return stars < 3 ? 0 : stars == 3 ? 1 : stars == 4 ? 2 : 3; }

    /** Who's off to shut a road, out of the ones going. They're not chasing anybody after this. */
    Set<Long> assign(Enforcement.Incident in, List<Long> pool) {
        Set<Long> on = new HashSet<>();
        int want = Math.min(wanted(in.stars), Math.max(0, pool.size() - 1));   // (somebody's got to do the chasing)
        blocks.removeIf(b -> {
            boolean far = Math.hypot(b.x - in.lastX, b.z - in.lastZ) > 75;
            if (b.incident == in.id && !far) return false;
            clear(b); return true;
        });
        for (Block b : blocks) { b.stars = in.stars; if (!pool.contains(b.officer)) b.officer = 0; else if (on.size() < want) on.add(b.officer); else { drop(b); b.officer = 0; } }
        List<Long> free = new ArrayList<>(pool); free.removeAll(on);
        free.removeIf(id -> !(g.actor(id) instanceof Npc n) || !n.loaded || n.fightTarget != 0 || Math.hypot(n.x - in.lastX, n.z - in.lastZ) < 18);
        for (Block b : blocks) if (b.officer == 0 && on.size() < want) { Npc n = nearest(free, b.x, b.z); if (n != null) { b.officer = n.id; on.add(n.id); free.remove(n.id); } }
        while (on.size() < want && blocks.size() < want && !free.isEmpty()) {
            Block b = site(in);
            if (b == null) break;
            Npc n = nearest(free, b.x, b.z);
            b.officer = n.id; b.stars = in.stars; blocks.add(b); on.add(n.id); free.remove(n.id);
            city.enforcement.radio(n, n.id % 2 == 0 ? "I'll get in front of them. Shutting the road." : "Going round. I'll block the street.");
        }
        for (Block b : blocks) if (b.officer != 0 && g.actor(b.officer) instanceof Npc n) {
            // stood behind it, on the side they're not coming from
            float ox = b.acrossX ? 0 : Math.signum(b.x - in.lastX) * 1.8f, oz = b.acrossX ? Math.signum(b.z - in.lastZ) * 1.8f : 0;
            if (n.duty != null && n.duty.kind == Duty.Kind.CORDON && n.duty.incident == in.id && Math.hypot(n.duty.x - b.x, n.duty.z - b.z) < 3) { n.duty.until = g.time + 30; continue; }
            n.duty = new Duty(Duty.Kind.CORDON, in.id, b.x + ox, b.z + oz, (float) Math.atan2(ox, oz), true, g.time + 30, "shutting the road (incident " + in.id + ")");
            n.hunt = null; n.nextThink = 0;
        }
        return on;
    }
    private Npc nearest(List<Long> ids, float x, float z) {
        Npc best = null; double bd = 1e9;
        for (long id : ids) if (g.actor(id) instanceof Npc n && Math.hypot(n.x - x, n.z - z) < bd) { bd = Math.hypot(n.x - x, n.z - z); best = n; }
        return best;
    }

    /** A stretch of road a street or so off from where they were last seen, not on a junction, and not one that's shut already. */
    private Block site(Enforcement.Incident in) {
        Block best = null; double bs = 1e9;
        for (int k = 0; k < 24; k++) for (int r = 22; r <= 38; r += 4) {
            double a = k * Math.PI / 12;
            int x = (int) Math.floor(in.lastX + Math.sin(a) * r), z = (int) Math.floor(in.lastZ + Math.cos(a) * r);
            if (!DevCity.onRoad(x, z)) continue;
            int x0 = x, x1 = x, z0 = z, z1 = z;
            while (x - x0 < 14 && DevCity.onRoad(x0 - 1, z)) x0--; while (x1 - x < 14 && DevCity.onRoad(x1 + 1, z)) x1++;
            while (z - z0 < 14 && DevCity.onRoad(x, z0 - 1)) z0--; while (z1 - z < 14 && DevCity.onRoad(x, z1 + 1)) z1++;
            boolean acrossX = x1 - x0 < z1 - z0;
            if (Math.min(x1 - x0, z1 - z0) > 12 || Math.max(x1 - x0, z1 - z0) < 14) continue;
            float cx = acrossX ? (x0 + x1 + 1) / 2f : x + .5f, cz = acrossX ? z + .5f : (z0 + z1 + 1) / 2f;
            boolean taken = false;
            for (Block b : blocks) if (Math.hypot(b.x - cx, b.z - cz) < 20) taken = true;
            if (taken) continue;
            double score = Math.abs(Math.hypot(cx - in.lastX, cz - in.lastZ) - 28);
            for (Block b : blocks) score += Math.max(0, 40 - Math.hypot(b.x - cx, b.z - cz)) * .3;   // the other way out, not the same one twice
            if (score < bs) { bs = score; best = new Block(in.id, cx, cz, acrossX, acrossX ? x0 : z0, acrossX ? x1 : z1, g.time); }
        }
        return best;
    }

    public void update() {
        if (g.time < last) { for (Block b : blocks) clear(b); blocks.clear(); }   // (a load)
        last = g.time;
        blocks.removeIf(b -> {
            var in = city.enforcement.incidents.get(b.incident);
            boolean live = in != null && in.stars >= 3 && (in.pursuit == Enforcement.Pursuit.PURSUING || in.pursuit == Enforcement.Pursuit.CONTAINMENT || in.pursuit == Enforcement.Pursuit.SEARCHING);
            if (!live || !b.up() && g.time - b.since > 60) { clear(b); return true; }
            if (g.time < b.next || !(g.actor(b.officer) instanceof Npc n) || !n.alive || n.ragdoll != 0 || n.distTo(b.x, b.z) > 5.5) return false;
            // one at a time: they're heavy
            int lanes = (b.hi - b.lo + 1) / 2, leave = b.stars >= 5 ? 0 : 1;
            if (b.barriers.size() < lanes - leave && lay(b, n, lanes)) { b.next = g.time + 1.6; if (b.barriers.size() == 1) raised++; }
            else b.next = g.time + 1;
            return false;
        });
    }
    private boolean lay(Block b, Npc n, int lanes) {
        for (int i = 0; i < lanes; i++) {
            int at = b.lo + i * 2, x = b.acrossX ? at : (int) Math.floor(b.x), z = b.acrossX ? (int) Math.floor(b.z) : at;
            int x1 = b.acrossX ? x + 1 : x, z1 = b.acrossX ? z : z + 1, floor = DevCity.FLOOR;
            boolean clear = true;
            for (Furniture f : b.barriers) if (f.x0 == x && f.z0 == z) clear = false;
            for (int u = x; u <= x1; u++) for (int v = z; v <= z1; v++) if (g.vox.solid(u, floor, v) || !g.vox.solid(u, floor - 1, v)) clear = false;
            for (var a : g.actors()) if (a.alive && a.x > x - .5f && a.x < x1 + 1.5f && a.z > z - .5f && a.z < z1 + 1.5f) clear = false;
            if (!clear) continue;
            Furniture f = new Furniture(g.state.newEntityId(), Furniture.Kind.ROAD_BARRIER, x, z, x1, z1, Furniture.Kind.ROAD_BARRIER.height, b.acrossX ? 0 : 1, 0, false, floor);
            f.name = "Police barrier";
            g.objects.add(f); g.objects.furniture.add(f); f.place(g, true);
            b.barriers.add(f);
            if (g.sfx != null) g.sfx.play("wood.heavy", f.x, floor + .4f, f.z, .5f, 1.1f, 20);
            return true;
        }
        return false;
    }
    private void drop(Block b) { if (g.actor(b.officer) instanceof Npc n && n.duty != null && n.duty.kind == Duty.Kind.CORDON && n.duty.incident == b.incident) { n.duty = null; n.nextThink = 0; } }
    private void clear(Block b) {
        drop(b);
        for (Furniture f : b.barriers) { if (f.placed) f.place(g, false); f.removed = true; if (g.wreckage != null) g.wreckage.states.remove(f.id); }
        g.objects.furniture.removeAll(b.barriers); g.objects.unlist(b.barriers);
        b.barriers.clear();
    }
}
