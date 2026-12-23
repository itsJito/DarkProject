package dark;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Npc;

/** Follows everybody awake in town and writes down the dumb shit: statues, spinners, wall-starers, people changing their minds. */
final class TownWatch {
    static final float STEP = 0.1f;
    private final Rpg g;
    private final String hour;
    private final Map<Long, Track> tracks = new HashMap<>();
    /** Kind of nonsense -> who did it and what they were up to. One entry a person, however often they do it. */
    final Map<String, Map<Long, String>> seen = new LinkedHashMap<>();
    /** Seconds people spent awake and watched, and how many of those they just stood there. */
    double watched, idle;
    /** What people were seen doing with their time, and by how many. */
    final Map<String, Set<Long>> pastimes = new java.util.TreeMap<>();
    private final long meals;
    private final List<Object[]> lines = new ArrayList<>();
    /** Second -> people who changed what they were at in it. */
    private final Map<Integer, Integer> turns = new HashMap<>();
    private final double began;

    private static final class Track {
        float anchorX, anchorZ, yaw, spun, path, pathX, pathZ, lastX, lastZ;
        double stillSince, spinSince, pathSince, treadSince = -1, wallSince = -1, seatSince = -1, stuckSince = -1, changedAt;
        String goal = "", before = "", activity = "", spoke;
    }

    TownWatch(Rpg g, String hour) {
        this.g = g; this.hour = hour; began = g.time; meals = g.city.life.mealsBought;
        for (String k : new String[]{"statue", "mind-changer", "spinner", "treadmill", "pacer", "wall-starer", "inside somebody", "seat that isn't", "lost", "parrot"}) seen.put(k, new LinkedHashMap<>());
    }

    private void note(String kind, Npc n, String detail) {
        seen.get(kind).putIfAbsent(n.id, String.format("%s\t%s\t%s\t%.0f,%.0f\t%s\t%s\t%s", hour, kind, n.name, n.x, n.z, n.goal, n.routine == null ? "" : n.routine.doing, detail));
    }

    void sample() {
        double now = g.time;
        List<Npc> about = new ArrayList<>();
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.offstage || n.asleep() || n.ragdoll != 0 || g.law.inCustody(n) || g.city.consciousness.unconscious(n) || g.city.recovery.isDowned(n)) { tracks.remove(n.id); continue; }
            about.add(n);
            Track t = tracks.get(n.id);
            if (t == null) {
                t = new Track();
                t.anchorX = t.pathX = t.lastX = n.x; t.anchorZ = t.pathZ = t.lastZ = n.z; t.yaw = n.yaw; t.stillSince = t.spinSince = t.pathSince = now; t.goal = n.goal.name(); t.changedAt = now;
                t.activity = activity(n);
                tracks.put(n.id, t);
                continue;
            }
            watched += STEP;
            if (n.leisure != Npc.Leisure.NONE && n.leisureBlend > 0.9f) pastimes.computeIfAbsent(n.leisure.name().toLowerCase(), k -> new HashSet<>()).add(n.id);
            if (n.routine != null && now < n.routine.eatingUntil) pastimes.computeIfAbsent(n.seated ? "eating sat down" : "eating", k -> new HashSet<>()).add(n.id);
            if (n.seated) pastimes.computeIfAbsent("sitting", k -> new HashSet<>()).add(n.id);
            if (n.reply != null && now - n.replyAt < 1) pastimes.computeIfAbsent("answering", k -> new HashSet<>()).add(n.id);
            float speed = (float) Math.hypot(n.vx, n.vz), moved = (float) Math.hypot(n.x - t.lastX, n.z - t.lastZ);
            boolean busy = n.seated || n.seatFurniture != 0 || n.leisure != Npc.Leisure.NONE || n.leisureBlend > 0 || n.phoneUp > 0 || n.smoking != null || n.drugAction != null
                    || n.speech != null && now < n.speechUntil || g.interact.of(n) != null;
            // stood like a lemon
            if (busy || Math.hypot(n.x - t.anchorX, n.z - t.anchorZ) > 0.5) { t.anchorX = n.x; t.anchorZ = n.z; t.stillSince = now; }
            else if (now - t.stillSince > 4) idle += STEP;
            if (now - t.stillSince > 30) note("statue", n, "30 s without a thing to do with their hands");
            // can't decide
            String goal = n.goal.name();
            if (!goal.equals(t.goal)) {
                if (goal.equals(t.before) && now - t.changedAt < 4 && (n.routine == null || now - n.routine.lastSnack > 6)) note("mind-changer", n, t.before + " > " + t.goal + " > " + goal + String.format(" in %.1f s", now - t.changedAt));
                t.before = t.goal; t.goal = goal; t.changedAt = now;
            }
            String activity = activity(n);
            if (!activity.equals(t.activity)) { turns.merge((int) (now - began), 1, Integer::sum); t.activity = activity; }
            // turning on the spot
            float turn = Math.abs((float) Math.IEEEremainder(n.yaw - t.yaw, Math.PI * 2));
            t.yaw = n.yaw;
            if (speed > 0.4f || now - t.spinSince > 10) { t.spun = 0; t.spinSince = now; } else t.spun += turn;
            if (t.spun > Math.PI * 3) note("spinner", n, String.format("%.0f degrees on the spot in %.0f s", Math.toDegrees(t.spun), now - t.spinSince));
            // legs going, nobody getting anywhere
            if (speed > 0.6f && moved < speed * STEP * 0.2f) { if (t.treadSince < 0) t.treadSince = now; if (now - t.treadSince > 1.5) note("treadmill", n, n.lastOutcome); } else t.treadSince = -1;
            t.path += moved;
            if (now - t.pathSince > 20) {
                if (t.path > 14 && Math.hypot(n.x - t.pathX, n.z - t.pathZ) < 2) note("pacer", n, String.format("%.0f m walked in 20 s to end up where they started", t.path));
                t.path = 0; t.pathX = n.x; t.pathZ = n.z; t.pathSince = now;
            }
            if (!busy && speed < 0.2f && staring(n)) { if (t.wallSince < 0) t.wallSince = now; if (now - t.wallSince > 6) note("wall-starer", n, n.lastOutcome); } else t.wallSince = -1;
            if (n.routine != null && n.routine.doing.contains("sitting") && speed < 0.2f && !n.seated && n.seatFurniture == 0) { if (t.seatSince < 0) t.seatSince = now; if (now - t.seatSince > 6) note("seat that isn't", n, n.lastOutcome); } else t.seatSince = -1;
            if (n.failStreak > 2) { if (t.stuckSince < 0) t.stuckSince = now; if (now - t.stuckSince > 10) note("lost", n, String.format("%s, streak %d, wants %.0f,%.0f (home %.0f,%.0f %s) %s", n.lastOutcome, n.failStreak, n.gx, n.gz, n.homeX, n.homeZ, n.routine == null ? "" : n.routine.home, n.routeNote)); } else t.stuckSince = -1;
            if (n.speech != null && now < n.speechUntil && !n.speech.equals(t.spoke)) {
                t.spoke = n.speech;
                for (Object[] l : lines) if (n.speech.equals(l[0]) && now - (double) l[1] < 20 && (long) l[4] != n.id && Math.hypot(n.x - (float) l[2], n.z - (float) l[3]) < 15) note("parrot", n, "\"" + n.speech + "\" heard " + String.format("%.0f s ago", now - (double) l[1]));
                lines.add(new Object[]{n.speech, now, n.x, n.z, n.id});
            }
            t.lastX = n.x; t.lastZ = n.z;
        }
        lines.removeIf(l -> now - (double) l[1] > 20);
        for (int i = 0; i < about.size(); i++) for (int k = i + 1; k < about.size(); k++) {
            Npc a = about.get(i), b = about.get(k);
            if (Math.abs(a.x - b.x) < 0.4f && Math.abs(a.z - b.z) < 0.4f && Math.abs(a.y - b.y) < 1 && Math.hypot(a.x - b.x, a.z - b.z) < 0.4 && a.duty == null && b.duty == null
                    && Math.hypot(a.vx, a.vz) < 0.3 && Math.hypot(b.vx, b.vz) < 0.3)   // both stood there. brushing past in a narrow aisle is just life
                note("inside somebody", a, String.format("%s (%s, %s), %.2f m apart", b.name, b.goal, b.routine == null ? "" : b.routine.doing, Math.hypot(a.x - b.x, a.z - b.z)));
        }
    }
    private static String activity(Npc n) { return n.routine == null ? n.goal.name() : n.goal + "/" + n.routine.activity; }
    private boolean staring(Npc n) {
        float fx = -(float) Math.sin(n.yaw), fz = -(float) Math.cos(n.yaw);
        int y = (int) Math.floor(n.y + 1.5f);
        for (float d = 0.35f; d <= 0.75f; d += 0.2f) if (g.vox.solid((int) Math.floor(n.x + fx * d), y, (int) Math.floor(n.z + fz * d))) return true;
        return false;
    }
    /** The most people who changed what they were at inside any three seconds. */
    int rush() {
        int most = 0;
        for (int s : turns.keySet()) most = Math.max(most, turns.get(s) + turns.getOrDefault(s + 1, 0) + turns.getOrDefault(s + 2, 0));
        return most;
    }
    int people() { return tracks.size(); }
    String summary() {
        StringBuilder b = new StringBuilder(String.format("%s: %d awake, stood idle %.0f%% of the time, busiest 3 s had %d people change activity;", hour, people(), idle * 100 / Math.max(1, watched), rush()));
        seen.forEach((k, m) -> { if (!m.isEmpty()) b.append(' ').append(k).append(' ').append(m.size()).append(','); });
        b.append(" meals ").append(g.city.life.mealsBought - meals).append(';');
        pastimes.forEach((k, m) -> b.append(' ').append(k).append(' ').append(m.size()).append(','));
        return b.toString();
    }
    static void write(Path file, List<TownWatch> all) {
        List<String> out = new ArrayList<>(List.of("hour\tkind\twho\tat\tgoal\tdoing\tdetail"));
        for (TownWatch w : all) w.seen.values().forEach(m -> out.addAll(m.values()));
        try { Files.createDirectories(file.getParent()); Files.write(file, out); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
