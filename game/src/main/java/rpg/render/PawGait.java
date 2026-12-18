package rpg.render;

/** Solve paw contact in the sagittal plane, in model voxels. */
final class PawGait {
    private PawGait() {}

    static float stride(boolean cat, float trot) {
        return (cat ? 1.32f : 1.43f) + .52f * trot;
    }

    static void solve(float[] angles, int leg, boolean cat, float cycle, float trot,
                      float length, float upper, float drop, float weight) {
        boolean front = leg < 2;
        // Hind foot leads the forefoot on its side. Diagonals meet at a trot.
        float delay = cat ? .19f : .26f;
        float phase = cycle + (leg % 2) * .5f - (front ? delay + (.5f-delay)*trot : 0);
        phase -= (float)Math.floor(phase);
        float contact = (cat ? .66f : .62f) * (1-trot) + .46f*trot;
        float travel = length * stride(cat,trot) * weight;
        float t = Math.max(0, (phase-contact)/(1-contact));
        // Sweep back at ground speed. Return with matching velocity at both ends.
        float forward = travel * (.5f*contact - phase + t*t*(3-2*t));
        // A dog folds the wrist early. A cat carries the hind paw
        // forward low, then clears the departing forepaw later.
        float peak = t + t*(1-t)*(front ? (cat ? .16f : .43f) : (cat ? -.25f : -.08f))*(1-trot);
        float arc = 4*peak*(1-peak);
        float down = length - drop - length * weight * arc*arc * ((cat ? .12f : .17f) + .09f*trot);
        float lower = length-upper;
        float cosine = (forward*forward + down*down - upper*upper - lower*lower)/(2*upper*lower);
        float bend = (front ? -1 : 1) * (float)Math.acos(Math.clamp(cosine,-1f,1f));
        angles[leg*2] = (float)(Math.atan2(forward,down) -
                Math.atan2(lower*Math.sin(bend),upper+lower*Math.cos(bend)));
        angles[leg*2+1] = bend;
    }
}
