package dark;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;

import static astratto.bridge.AstrattoNative.*;

/**
 * Motion quality assurance: an animation measured, not eyeballed. While a scenario plays, the joints the renderer posed
 * each frame (the fifteen points it keeps on every drawn figure, {@code Actor.posePts}) are recorded; afterwards they are
 * scored on what makes motion look broken or cheap:
 * <ul>
 * <li><b>pop</b> - the largest sudden jump of a joint relative to the pelvis (a snap between poses), as an acceleration
 *     in m/s^2. A body moving with intent stays well under it; a pose cut from one frame to the next does not.</li>
 * <li><b>stretch</b> - how far a bone's length strays from its usual length (limbs that rubber-band), as a fraction.</li>
 * <li><b>clip</b> - frames with a hand or foot inside a solid block (through the floor, a wall, a counter).</li>
 * <li><b>knee</b> - frames with a bent knee pointing backwards while upright.</li>
 * <li><b>torso</b> - frames with a hand passing through the body.</li>
 * <li><b>life</b> - how much the joints move relative to the pelvis per second (a struggle or an idle that does not move
 *     is stiff; the scenario says how much life it needs).</li>
 * <li><b>nan</b> - frames with a joint that is not a number.</li>
 * </ul>
 * Reusable by any check: {@code MotionQa.Track t = qa.track("name", actor); ...frames...; t.report()}. Results go to
 * build/logs/anim-qa.tsv so a change to an animation can be compared with how it scored before.
 */
public final class MotionQa {
    /** Bones measured for stretch: pairs of joint indices. */
    static final int[][] BONES = {{RD_L_SHOULDER, RD_L_ELBOW}, {RD_L_ELBOW, RD_L_WRIST}, {RD_R_SHOULDER, RD_R_ELBOW}, {RD_R_ELBOW, RD_R_WRIST},
            {RD_L_HIP, RD_L_KNEE}, {RD_L_KNEE, RD_L_ANKLE}, {RD_R_HIP, RD_R_KNEE}, {RD_R_KNEE, RD_R_ANKLE}};
    static final String[] JOINT = {"head", "neck", "pelvis", "l shoulder", "l elbow", "l wrist", "r shoulder", "r elbow", "r wrist", "l hip", "l knee", "l ankle", "r hip", "r knee", "r ankle"};

    /** The limits a scenario is held to (defaults for any ordinary motion). */
    public static final class Limits {
        // great, not good: the limits sit just past what clean motion measures (a stride's hardest heel strike, a bone's
        // skinning wobble), so anything a player would catch as a snap or a rubber limb fails - but a single frame's brush
        // with a wall or a knee straightening past true does not (perfection is not the bar; looking right is)
        public float pop = 650, stretch = 0.05f, clipFrac = 0.02f, kneeFrac = 0.02f, torsoFrac = 0.02f, minLife = 0, maxLife = 99;
        public Limits pop(float v) { pop = v; return this; }
        public Limits life(float min) { minLife = min; return this; }
        public Limits clip(float frac) { clipFrac = frac; return this; }
        public Limits knee(float frac) { kneeFrac = frac; return this; }
        public Limits torso(float frac) { torsoFrac = frac; return this; }
        public Limits stretch(float frac) { stretch = frac; return this; }
    }

    public static final class Result {
        public final String name;
        public int frames, nan, clip, knee, torso, pops;
        public float pop, stretch, life, startupPeak;
        public int gaps;
        public String popJoint = "-", stretchBone = "-", clipJoint = "-";
        public double popAt;
        /** Game time of the first sample (popAt counts from here). */
        public double t0;
        public final List<String> faults = new ArrayList<>();
        Result(String name) { this.name = name; }
        public boolean ok() { return faults.isEmpty(); }
        @Override public String toString() {
            return String.format("%-34s %4d frames  pop %6.0f m/s2 (%s at +%.2f s, %d over)  stretch %4.1f%% (%s)  clip %3d (%s)  knee %3d  torso %3d  life %5.2f m/s  nan %d  first 600ms %.0f m/s2  gaps %d%s",
                    name, frames, pop, popJoint, popAt, pops, stretch * 100, stretchBone, clip, clipJoint, knee, torso, life, nan, startupPeak, gaps, faults.isEmpty() ? "" : "  FAULTS " + faults);
        }
    }

    /** One figure being recorded. */
    public final class Track {
        final String name; final Actor a; final Limits lim;
        final List<float[]> pts = new ArrayList<>(); final List<Double> at = new ArrayList<>(); final List<float[]> body = new ArrayList<>();
        double lastPose = -9;
        Track(String name, Actor a, Limits lim) { this.name = name; this.a = a; this.lim = lim; }
        boolean physics;
        /** Ground-contact checks sample the physics body, even when the standing rig isn't drawn. */
        void sample() {
            if (physics && a.ragdoll != 0 && g.lastBodies != null) {
                var rd = g.lastBodies.ragdoll(a.ragdoll);
                if (rd == null) return;
                pts.add(Arrays.copyOf(rd.p, rd.p.length));
                at.add(g.time);
                body.add(new float[]{a.yaw, a.proneTilt});
                return;
            }
            if (a.posePts == null || a.poseAt == lastPose || a.ragdoll != 0) return;
            lastPose = a.poseAt;
            pts.add(Arrays.copyOf(a.posePts, a.posePts.length));
            at.add(g.time);
            body.add(new float[]{a.yaw, a.proneTilt});
        }
        /** Stops recording and scores what was recorded against the limits. */
        public Result report() {
            tracks.remove(this);
            Result r = new Result(name);
            int n = pts.size();
            r.frames = n;
            if (n > 0) r.t0 = at.get(0);
            if (n < 4) { r.faults.add("too few frames drawn (" + n + ")"); log(r); return r; }
            // the usual length of each bone (its median)
            float[] usual = new float[BONES.length];
            for (int b = 0; b < BONES.length; b++) {
                float[] l = new float[n];
                for (int i = 0; i < n; i++) l[i] = dist(pts.get(i), BONES[b][0], BONES[b][1]);
                float[] s = l.clone(); Arrays.sort(s); usual[b] = s[n / 2];
            }
            double travel = 0, span = at.get(n - 1) - at.get(0);
            for (int i = 0; i < n; i++) {
                float[] p = pts.get(i);
                boolean bad = false;
                for (float v : p) if (Float.isNaN(v) || Float.isInfinite(v)) bad = true;
                if (bad) { r.nan++; continue; }
                for (int b = 0; b < BONES.length; b++) {
                    if (usual[b] < 0.05f) continue;
                    float dev = Math.abs(dist(p, BONES[b][0], BONES[b][1]) - usual[b]) / usual[b];
                    if (dev > r.stretch) { r.stretch = dev; r.stretchBone = JOINT[BONES[b][0]] + "-" + JOINT[BONES[b][1]]; }
                }
                // a hand or foot inside a solid block (a little in from the joint centre: contact is allowed, burying is not)
                for (int j : new int[]{RD_L_WRIST, RD_R_WRIST, RD_L_ANKLE, RD_R_ANKLE}) {
                    float x = p[j * 3], y = p[j * 3 + 1] + (j == RD_L_ANKLE || j == RD_R_ANKLE ? 0.04f : 0), z = p[j * 3 + 2];
                    if (g.vox.solid((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))) { r.clip++; r.clipJoint = JOINT[j]; break; }
                }
                // a bent knee pointing backwards, upright
                float yaw = body.get(i)[0], tilt = body.get(i)[1];
                if (tilt < 0.3f) {
                    float fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw);
                    for (int[] leg : new int[][]{{RD_L_HIP, RD_L_KNEE, RD_L_ANKLE}, {RD_R_HIP, RD_R_KNEE, RD_R_ANKLE}}) {
                        float straight = dist(p, leg[0], leg[1]) + dist(p, leg[1], leg[2]), reach = dist(p, leg[0], leg[2]);
                        if (reach > straight * 0.93f) continue;   // near straight: no direction to judge
                        float mx = (p[leg[0] * 3] + p[leg[2] * 3]) / 2, mz = (p[leg[0] * 3 + 2] + p[leg[2] * 3 + 2]) / 2;
                        float fwd = (p[leg[1] * 3] - mx) * fx + (p[leg[1] * 3 + 2] - mz) * fz;
                        if (fwd < -0.04f) { r.knee++; break; }
                    }
                }
                // a hand through the body: the wrist within a hand's breadth of the spine, between neck and pelvis
                for (int w : new int[]{RD_L_WRIST, RD_R_WRIST}) if (toSegment(p, w, RD_NECK, RD_PELVIS) < 0.05f) { r.torso++; break; }
                // pops: the second difference of each joint about the pelvis
                if (i >= 2) {
                    float[] q = pts.get(i - 1), o = pts.get(i - 2);
                    float framePeak = 0;
                    double dt1 = at.get(i) - at.get(i - 1), dt0 = at.get(i - 1) - at.get(i - 2);
                    if (dt1<=0 || dt1>.05) r.gaps++;
                    if (dt1 <= 0 || dt0 <= 0 || dt1 > 0.2 || dt0 > 0.2) continue;
                    for (int j = 0; j < RD_PARTICLES; j++) {
                        if (j == RD_PELVIS) continue;
                        float acc = 0;
                        for (int k = 0; k < 3; k++) {
                            float v1 = ((p[j * 3 + k] - p[RD_PELVIS * 3 + k]) - (q[j * 3 + k] - q[RD_PELVIS * 3 + k])) / (float) dt1;
                            float v0 = ((q[j * 3 + k] - q[RD_PELVIS * 3 + k]) - (o[j * 3 + k] - o[RD_PELVIS * 3 + k])) / (float) dt0;
                            float d = (v1 - v0) / (float) ((dt1 + dt0) / 2);
                            acc += d * d;
                        }
                        acc = (float) Math.sqrt(acc);
                        framePeak = Math.max(framePeak, acc);
                        if (acc > r.pop) { r.pop = acc; r.popJoint = JOINT[j]; r.popAt = at.get(i) - at.get(0); }
                    }
                    if (at.get(i)-at.get(0)<=.6) r.startupPeak=Math.max(r.startupPeak,framePeak);
                    if (framePeak > lim.pop) r.pops++;
                }
                if (i >= 1) {
                    float[] q = pts.get(i - 1);
                    for (int j = 0; j < RD_PARTICLES; j++) {
                        if (j == RD_PELVIS) continue;
                        float d = 0;
                        for (int k = 0; k < 3; k++) { float v = (p[j * 3 + k] - p[RD_PELVIS * 3 + k]) - (q[j * 3 + k] - q[RD_PELVIS * 3 + k]); d += v * v; }
                        travel += Math.sqrt(d);
                    }
                }
            }
            r.life = span > 0 ? (float) (travel / (RD_PARTICLES - 1) / span) : 0;
            if(name.startsWith("walk ") && (n<120 || r.gaps>0))
                r.faults.add("incomplete locomotion capture: "+n+" frames, "+r.gaps+" gaps");
            if (r.nan > 0) r.faults.add("nan");
            if (r.pop > lim.pop) r.faults.add(String.format("pop %.0f > %.0f at %s", r.pop, lim.pop, r.popJoint));
            if (r.stretch > lim.stretch) r.faults.add(String.format("stretch %.0f%% at %s", r.stretch * 100, r.stretchBone));
            if (r.clip > n * lim.clipFrac) r.faults.add("clip " + r.clip + "/" + n + " (" + r.clipJoint + ")");
            if (r.knee > n * lim.kneeFrac) r.faults.add("knee backwards " + r.knee + "/" + n);
            if (r.torso > n * lim.torsoFrac) r.faults.add("hand through torso " + r.torso + "/" + n);
            if (r.life < lim.minLife) r.faults.add(String.format("stiff (life %.2f < %.2f)", r.life, lim.minLife));
            if (r.life > lim.maxLife) r.faults.add(String.format("jittery (life %.2f > %.2f)", r.life, lim.maxLife));
            log(r);
            return r;
        }
    }

    private final Rpg g;
    final List<Track> tracks = new ArrayList<>();
    public final Map<String, Result> results = new LinkedHashMap<>();
    public MotionQa(Rpg g) { this.g = g; }

    public Track track(String name, Actor a) { return track(name, a, new Limits()); }
    public Track track(String name, Actor a, Limits lim) { Track t = new Track(name, a, lim); tracks.add(t); return t; }
    /** Every frame (CityAcceptance.frames calls it after drawing). */
    public void sample() { for (Track t : new ArrayList<>(tracks)) t.sample(); }
    public boolean recording() { return !tracks.isEmpty(); }

    void log(Result r) {
        results.put(r.name, r);
        System.out.println("    (motion) " + r);
    }
    /** The table of every result this run (appended to by each run's scenarios). */
    public void write(java.io.File out) {
        StringBuilder b = new StringBuilder("scenario\tframes\tpop\tpop_joint\tstretch\tclip\tknee\ttorso\tlife\tnan\tstartup_peak\tgaps\tpeak_time\tfaults\n");
        for (Result r : results.values())
            b.append(r.name).append('\t').append(r.frames).append('\t').append(String.format("%.0f", r.pop)).append('\t').append(r.popJoint).append('\t')
                    .append(String.format("%.3f", r.stretch)).append('\t').append(r.clip).append('\t').append(r.knee).append('\t').append(r.torso).append('\t')
                    .append(String.format("%.3f", r.life)).append('\t').append(r.nan).append('\t').append(r.startupPeak).append('\t').append(r.gaps).append('\t').append(r.popAt).append('\t').append(String.join("; ", r.faults)).append('\n');
        try { out.getParentFile().mkdirs(); java.nio.file.Files.writeString(out.toPath(), b.toString()); }
        catch (java.io.IOException e) { System.out.println("    (motion) table not written: " + e.getMessage()); }
    }

    static float dist(float[] p, int a, int b) {
        float x = p[a * 3] - p[b * 3], y = p[a * 3 + 1] - p[b * 3 + 1], z = p[a * 3 + 2] - p[b * 3 + 2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
    /** Distance from joint j to the segment between joints a and b. */
    static float toSegment(float[] p, int j, int a, int b) {
        float ax = p[a * 3], ay = p[a * 3 + 1], az = p[a * 3 + 2];
        float bx = p[b * 3] - ax, by = p[b * 3 + 1] - ay, bz = p[b * 3 + 2] - az;
        float px = p[j * 3] - ax, py = p[j * 3 + 1] - ay, pz = p[j * 3 + 2] - az;
        float ll = bx * bx + by * by + bz * bz;
        float t = ll < 1e-6f ? 0 : Math.max(0, Math.min(1, (px * bx + py * by + pz * bz) / ll));
        float dx = px - bx * t, dy = py - by * t, dz = pz - bz * t;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
