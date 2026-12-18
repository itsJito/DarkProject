package rpg.combat;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import rpg.world.FlowField;

/** Parcels of suspended blood. Concentration falls as the stained area grows. */
public final class BloodWater {
    private static final int LIMIT = 96;
    private static final class Parcel {
        float x, z, mass, age;
        Parcel(float x, float z, float mass) { this.x = x; this.z = z; this.mass = mass; }
    }
    private final ArrayList<Parcel> parcels = new ArrayList<>();
    private float elapsed;
    public int revision;
    public boolean active() { return !parcels.isEmpty(); }
    public java.util.List<Object> save() {
        var rows = new ArrayList<Object>();
        for (Parcel p : parcels) rows.add(java.util.List.of(p.x,p.z,p.mass,p.age));
        return rows;
    }
    public void load(java.util.List<Object> rows) {
        parcels.clear();
        elapsed = 0;
        revision++;
        for (Object row : rows) {
            if (parcels.size() >= LIMIT) break;
            if (!(row instanceof java.util.List<?> r) || r.size()!=4) continue;
            Parcel p = new Parcel(((Number)r.get(0)).floatValue(),((Number)r.get(1)).floatValue(),((Number)r.get(2)).floatValue());
            p.age = ((Number)r.get(3)).floatValue();
            if (Float.isFinite(p.x+p.z+p.age+p.mass) && p.age>=0 && p.age<=40 && p.mass>0) parcels.add(p);
        }
    }

    public void deposit(float x, float z, float amount) {
        if (!(amount > 0) || !Float.isFinite(x + z + amount)) return;
        revision++;
        int weakest = 0;
        for (int i = 0; i < parcels.size(); i++) {
            Parcel p = parcels.get(i);
            if (p.age < 1 && Math.hypot(x - p.x, z - p.z) < .45) {
                p.mass = Math.min(2, p.mass + amount);
                return;
            }
            if (p.mass < parcels.get(weakest).mass) weakest = i;
        }
        if (parcels.size() == LIMIT) parcels.remove(weakest);
        parcels.add(new Parcel(x,z,Math.min(2,amount)));
    }

    public void advance(float dt, FlowField flow) {
        if (!active()) return;
        elapsed += dt;
        if (elapsed < .1f) return;
        float step = elapsed;
        elapsed = 0;
        for (int i = parcels.size()-1; i >= 0; i--) {
            Parcel p = parcels.get(i);
            p.age += step;
            p.mass *= (float)Math.exp(-step / 9);
            if (p.age > 40 || p.mass < .005f) { parcels.remove(i); continue; }
            if (flow != null) {
                int x = (int)Math.floor(p.x), z = (int)Math.floor(p.z);
                p.x += flow.vx(x,z) * step;
                p.z += flow.vz(x,z) * step;
            }
        }
        revision++;
    }

    /** Composite into the cleared alpha channel only, keeping currents and foam intact. */
    public void paint(ByteBuffer data, int ox, int oz, int n) {
        for (Parcel p : parcels) {
            float variance = .16f + .14f * p.age;
            float radius = 3 * (float)Math.sqrt(variance);
            float cx = p.x - ox - .5f, cz = p.z - oz - .5f;
            for (int z = Math.max(0,(int)(cz-radius)); z < n && z <= cz+radius; z++)
                for (int x = Math.max(0,(int)(cx-radius)); x < n && x <= cx+radius; x++) {
                    float d2 = (x-cx)*(x-cx) + (z-cz)*(z-cz);
                    int at = 4*(z*n+x)+3;
                    int pigment = Math.round(74 * p.mass / variance * (float)Math.exp(-.5f*d2/variance));
                    data.put(at,(byte)Math.min(255,(data.get(at)&255)+pigment));
                }
        }
    }
}
