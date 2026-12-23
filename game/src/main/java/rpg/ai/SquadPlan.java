package rpg.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Who does what. No world in here, just people and jobs, so it can be tested without starting the whole bloody game. */
public final class SquadPlan {
    private SquadPlan() {}

    /** What sort of fight this is for them. The first five are who they are, the last four are the mess they're in. */
    public enum Play { PATROL, TACTICAL, MILITARY, STICKUP, CREW, PROTECT, HOLDOUT, AMBUSH, MANHUNT }

    /** Ten jobs, and nobody has two. */
    public enum Post {
        /** Stays put and shoots. Everyone else is measured off them. */
        ANCHOR,
        /** First one forward. */
        POINT,
        /** Round the side. */
        FLANKER,
        /** Keeps heads down, seen or not. */
        SUPPRESSOR,
        /** Far back, on a knee, one at a time. */
        MARKSMAN,
        /** Gets behind them and shuts the way out. */
        CUTOFF,
        /** Looks the other way so nobody else has to. */
        REARGUARD,
        /** Hands on whoever's bleeding. */
        MEDIC,
        /** Tells the rest where he went. */
        CALLER,
        /** Stands between the gun and the boss. */
        GUARDIAN
    }
    /** What they've got in their hands, as far as a job cares. */
    public enum Arm { NONE, HANDGUN, SHOTGUN, SMG, RIFLE, PRECISION, MACHINE_GUN }

    /** One of them. hp 0..1; flank and suppress are the fight style levers; aid: how far the nearest one they could save is (m, big = nobody). */
    public record Member(long id, float hp, float armour, Arm arm, float flank, float suppress, float toFoe, float toPrincipal, float aid) {}
    public record Job(Post duty, int side) {}

    private static final Map<Play, Post[]> SLOTS = new HashMap<>();
    static {
        SLOTS.put(Play.PATROL, new Post[]{Post.ANCHOR, Post.SUPPRESSOR, Post.FLANKER, Post.CALLER, Post.CUTOFF, Post.MARKSMAN, Post.REARGUARD});
        SLOTS.put(Play.TACTICAL, new Post[]{Post.ANCHOR, Post.POINT, Post.SUPPRESSOR, Post.FLANKER, Post.MARKSMAN, Post.REARGUARD, Post.CALLER});
        SLOTS.put(Play.MILITARY, new Post[]{Post.ANCHOR, Post.SUPPRESSOR, Post.FLANKER, Post.MARKSMAN, Post.CALLER, Post.POINT, Post.CUTOFF, Post.REARGUARD});
        SLOTS.put(Play.STICKUP, new Post[]{Post.ANCHOR, Post.FLANKER, Post.CUTOFF, Post.POINT});
        SLOTS.put(Play.CREW, new Post[]{Post.ANCHOR, Post.FLANKER, Post.SUPPRESSOR, Post.POINT, Post.CUTOFF, Post.MARKSMAN, Post.CALLER});
        SLOTS.put(Play.PROTECT, new Post[]{Post.GUARDIAN, Post.ANCHOR, Post.GUARDIAN, Post.SUPPRESSOR, Post.FLANKER, Post.REARGUARD});
        SLOTS.put(Play.HOLDOUT, new Post[]{Post.ANCHOR, Post.REARGUARD, Post.SUPPRESSOR, Post.MARKSMAN, Post.CALLER});
        SLOTS.put(Play.AMBUSH, new Post[]{Post.ANCHOR, Post.FLANKER, Post.CUTOFF, Post.SUPPRESSOR, Post.MARKSMAN});
        SLOTS.put(Play.MANHUNT, new Post[]{Post.CALLER, Post.POINT, Post.FLANKER, Post.FLANKER, Post.CUTOFF, Post.REARGUARD});
    }
    /** Nobody goes for the wounded further off than this. */
    static final float AID = 14;

    /** Hand the jobs out. before: what they were doing a moment ago (they keep it unless somebody's plainly better). */
    public static Map<Long, Job> assign(Play play, List<Member> crew, Map<Long, Job> before) {
        Map<Long, Job> out = new HashMap<>();
        List<Member> left = new ArrayList<>(crew);
        int[] sides = {0, 0};
        // somebody's bleeding: the closest one who's fit goes, as long as that doesn't leave one man fighting
        if (crew.size() >= 3 && play != Play.MANHUNT) {
            Member best = null;
            for (Member m : left) if (m.aid <= AID && m.hp >= .5f && (best == null || m.aid - keep(before, m, Post.MEDIC) * 6 < best.aid - keep(before, best, Post.MEDIC) * 6)) best = m;
            if (best != null) { out.put(best.id, new Job(Post.MEDIC, 1)); left.remove(best); }
        }
        // a scope makes the job, not the other way round: whoever's got one is sat at the back with it
        if (crew.size() >= 3 && List.of(SLOTS.get(play)).contains(Post.MARKSMAN))
            left.stream().filter(m -> m.arm == Arm.PRECISION).max(java.util.Comparator.<Member>comparingDouble(m -> keep(before, m, Post.MARKSMAN)).thenComparing(m -> -m.id))
                .ifPresent(m -> { out.put(m.id, new Job(Post.MARKSMAN, 1)); left.remove(m); });
        for (Post d : SLOTS.get(play)) {
            if (d == Post.MARKSMAN && out.values().stream().anyMatch(j -> j.duty == Post.MARKSMAN)) continue;
            if (left.isEmpty()) break;
            if (!wanted(d, crew.size())) continue;
            Member best = null; float top = 0;
            for (Member m : left) {
                float s = fit(d, m);
                if (s <= 0) continue;
                s += .35f * keep(before, m, d);
                if (best == null || s > top || s == top && m.id < best.id) { best = m; top = s; }
            }
            if (best == null) continue;
            out.put(best.id, new Job(d, side(before, best, d, sides))); left.remove(best);
        }
        // more bodies than jobs: the keen go round, the rest pour it on. Hunting, they just widen the line
        for (Member m : left) {
            Post d = play == Play.MANHUNT || play != Play.HOLDOUT && play != Play.PROTECT && m.hp >= .65f && m.flank > .5f && !heavy(m) ? Post.FLANKER : Post.SUPPRESSOR;
            out.put(m.id, new Job(d, side(before, m, d, sides)));
        }
        return out;
    }
    private static float keep(Map<Long, Job> before, Member m, Post d) { Job j = before == null ? null : before.get(m.id); return j != null && j.duty == d ? 1 : 0; }
    private static int side(Map<Long, Job> before, Member m, Post d, int[] sides) {
        int i = d == Post.FLANKER ? 0 : 1, next = sides[i]++ % 2 == 0 ? 1 : -1;
        // swapping sides halfway round means running across the front of the thing
        if (d == Post.FLANKER && keep(before, m, d) > 0 && before.values().stream().filter(j -> j.duty == Post.FLANKER).count() < 2) return before.get(m.id).side;
        return next;
    }
    /** Some jobs only make sense with enough people left to do the shooting. */
    private static boolean wanted(Post d, int crew) {
        return switch (d) { case CALLER, CUTOFF, MARKSMAN -> crew >= 4; case REARGUARD -> crew >= 5; case POINT -> crew >= 3; default -> true; };
    }
    /** Not something you run round the side with. */
    private static boolean heavy(Member m) { return m.arm == Arm.PRECISION || m.arm == Arm.MACHINE_GUN; }
    /** How good somebody'd be at it. 0: not them. */
    static float fit(Post d, Member m) {
        boolean fit = m.hp >= .65f;
        float close = 1 - Math.min(1, m.toFoe / 40);
        return switch (d) {
            case ANCHOR -> .3f + m.hp * .5f + Math.min(1, m.armour / 40) + (m.arm == Arm.HANDGUN ? 0 : .15f);
            case POINT -> !fit || heavy(m) ? 0 : .4f + Math.min(1, m.armour / 40) * .5f + (m.arm == Arm.SHOTGUN ? .7f : m.arm == Arm.SMG ? .45f : 0) + close * .3f;
            case FLANKER -> !fit || heavy(m) || m.flank < .1f ? 0 : .2f + m.flank + (m.arm == Arm.SMG ? .3f : 0);
            case SUPPRESSOR -> .2f + m.suppress * .5f + (m.arm == Arm.MACHINE_GUN ? 1.2f : m.arm == Arm.RIFLE ? .6f : m.arm == Arm.SMG ? .5f : 0);
            case MARKSMAN -> m.arm == Arm.PRECISION ? 2 : m.arm == Arm.RIFLE ? .5f : 0;
            case CUTOFF -> !fit || heavy(m) || m.flank < .25f ? 0 : .2f + m.flank * .8f + (m.arm == Arm.SHOTGUN || m.arm == Arm.SMG ? .2f : 0);
            case REARGUARD -> .3f + (1 - close) * .4f + (m.arm == Arm.SHOTGUN ? .3f : 0);
            case CALLER -> .4f + (1 - close) * .3f + (m.arm == Arm.HANDGUN ? .4f : 0);
            case GUARDIAN -> .3f + m.hp * .3f + 1.5f * (1 - Math.min(1, m.toPrincipal / 14)) + Math.min(1, m.armour / 40) * .4f;
            case MEDIC -> 0;
        };
    }
}
