package dark.smart;

import dark.City;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.objects.Furniture;

/** Jim: wherever there's a jukebox going and room in front of it, that's a dance floor. Everybody gets their own bit of it. */
public final class Dancing {
    private static final float NEAR = 1.7f, FAR = 4.2f, ELBOWS = 1.15f;
    private static final int MOST = 6;
    private final Rpg g; private final City city;
    private final Map<Actor, Floor> on = new LinkedHashMap<>();
    private static final class Floor { final Furniture f; final float x, z; double seen; Floor(Furniture f, float x, float z, double now) { this.f = f; this.x = x; this.z = z; seen = now; } }
    Dancing(Rpg g, City city) { this.g = g; this.city = city; }
    void clear() { on.clear(); g.player.danceUntil = -1; }

    public boolean playing(Furniture f) { return f.kind == Furniture.Kind.JUKEBOX && f.state == 1 && f.exists() && !city.smart.wrecked(f); }
    public int dancers(Furniture f) { int n = 0; for (Floor o : on.values()) if (o.f == f) n++; return n; }
    public boolean room(Furniture f, Actor a) { return playing(f) && (on.containsKey(a) || dancers(f) < MOST && free(f, a) != null); }
    private float[] free(Furniture f, Actor a) {
        float[] o = f.front(), best = null; double least = 1e9;
        for (float out = NEAR; out <= FAR; out += .6f) for (float side = -2.4f; side <= 2.4f; side += .6f) {
            float x = f.x + o[0] * out - o[1] * side, z = f.z + o[1] * out + o[0] * side;
            if (!g.vox.navigation.validPoint(x, f.floor, z, d -> false) || !g.vox.sight(f.x + o[0] * .7f, f.floor + 1.2f, f.z + o[1] * .7f, x, f.floor + 1.2f, z)) continue;
            boolean clash = false; for (var e : on.entrySet()) if (e.getKey() != a && Math.hypot(e.getValue().x - x, e.getValue().z - z) < ELBOWS) clash = true;
            for (Actor q : g.actors()) if (q != a && q.alive && !on.containsKey(q) && Math.abs(q.y - f.floor) < 1 && Math.hypot(q.x - x, q.z - z) < .9) clash = true;
            double d = Math.hypot(a.x - x, a.z - z); if (!clash && d < least) { least = d; best = new float[]{x, f.floor, z}; }
        }
        return best;
    }
    /** Their bit of floor, kept while they keep asking. Null: it's stopped, or it's packed. */
    public float[] spot(Actor a, Furniture f) {
        if (!playing(f)) { on.remove(a); return null; }
        Floor o = on.get(a);
        if (o == null || o.f != f) { float[] s = dancers(f) >= MOST ? null : free(f, a); if (s == null) return null; o = new Floor(f, s[0], s[2], g.time); on.put(a, o); }
        o.seen = g.time; return new float[]{o.x, f.floor, o.z};
    }
    /** Another half second of it. */
    public void move(Actor a) { a.danceUntil = g.time + .5; }
    /** The player's where he's stood. He stops when he walks off. */
    public String start(Furniture f) {
        var p = g.player; if (!playing(f)) return "Nothing playing";
        if (p.cs.busy() || p.restraint != 0 || p.ragdoll != 0 || p.main() != null && !p.sheathed) return "Hands full";
        on.put(p, new Floor(f, p.x, p.z, g.time)); return null;
    }
    void update() {
        for (var it = on.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next(); Actor a = e.getKey(); Floor o = e.getValue();
            boolean him = a == g.player;
            if (him && playing(o.f) && a.alive && a.restraint == 0 && a.ragdoll == 0 && !a.cs.busy() && Math.hypot(a.x - o.x, a.z - o.z) < .5 && a.cs.lastHurt < o.seen) { o.seen = g.time; move(a); }
            if (g.time - o.seen > 1) { it.remove(); a.danceUntil = -1; }
        }
    }
}
