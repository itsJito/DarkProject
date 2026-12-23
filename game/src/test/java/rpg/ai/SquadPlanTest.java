package rpg.ai;

import static org.junit.jupiter.api.Assertions.*;
import static rpg.ai.SquadPlan.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class SquadPlanTest {
    private static Member m(long id, float hp, Arm arm, float principal, float aid) { return new Member(id, hp, id == 3 ? 40 : 10, arm, .6f, .6f, 12, principal, aid); }
    private static List<Member> five() { return new ArrayList<>(List.of(m(1, 1, Arm.HANDGUN, 9, 99), m(2, 1, Arm.SMG, 2, 99), m(3, 1, Arm.SHOTGUN, 3, 99), m(4, 1, Arm.RIFLE, 8, 99), m(5, 1, Arm.PRECISION, 12, 99))); }
    private static long count(Map<Long, Job> j, Post d) { return j.values().stream().filter(x -> x.duty() == d).count(); }

    @Test void everybodyGetsExactlyOneJob() {
        for (Play p : Play.values()) for (int n = 2; n <= 12; n++) {
            List<Member> crew = new ArrayList<>(); for (int i = 1; i <= n; i++) crew.add(m(i, 1, Arm.values()[1 + i % 6], i, 99));
            var jobs = assign(p, crew, Map.of());
            assertEquals(n, jobs.size(), p + " " + n);
            assertTrue(count(jobs, Post.ANCHOR) <= 1 && count(jobs, Post.CALLER) <= 1 && count(jobs, Post.POINT) <= 1, p + " " + jobs);
            if (p != Play.MANHUNT) assertEquals(1, count(jobs, Post.ANCHOR), p + " " + n);
        }
    }
    @Test void everyDutyIsUsedBySomebody() {
        Set<Post> seen = EnumSet.noneOf(Post.class);
        for (Play p : Play.values()) {
            List<Member> crew = new ArrayList<>(); for (int i = 1; i <= 8; i++) crew.add(m(i, 1, Arm.values()[1 + i % 6], i, i == 2 ? 5 : 99));
            for (Job j : assign(p, crew, Map.of()).values()) seen.add(j.duty());
        }
        assertEquals(EnumSet.allOf(Post.class), seen);
        assertEquals(10, Post.values().length);
    }
    @Test void theRightHandsGetTheRightJob() {
        assertEquals(Post.MARKSMAN, assign(Play.MILITARY, five(), Map.of()).get(5L).duty());
        assertEquals(Post.GUARDIAN, assign(Play.PROTECT, five(), Map.of()).get(3L).duty());   // the vest, two steps off the boss
        var hurt = five(); hurt.set(1, m(2, .2f, Arm.SMG, 2, 99));
        Post d = assign(Play.CREW, hurt, Map.of()).get(2L).duty();
        assertTrue(d != Post.FLANKER && d != Post.POINT && d != Post.CUTOFF, "somebody half dead was sent running: " + d);
    }
    @Test void nobodySprintsWithAMachineGun() {
        for (Play p : Play.values()) if (p != Play.MANHUNT) for (Arm heavy : List.of(Arm.PRECISION, Arm.MACHINE_GUN)) for (int n = 2; n <= 8; n++) {
            List<Member> crew = new ArrayList<>(); for (int i = 1; i <= n; i++) crew.add(m(i, 1, i % 2 == 0 ? heavy : Arm.SMG, i, 99));
            assign(p, crew, Map.of()).forEach((id, j) -> assertTrue(id % 2 == 1 || j.duty() != Post.POINT && j.duty() != Post.FLANKER && j.duty() != Post.CUTOFF, p + " " + heavy + " " + j));
        }
    }
    @Test void oneMedicAndNeverTheLastPair() {
        var crew = five(); crew.set(0, m(1, 1, Arm.HANDGUN, 9, 4)); crew.set(3, m(4, 1, Arm.RIFLE, 8, 6));
        var jobs = assign(Play.CREW, crew, Map.of());
        assertEquals(1, count(jobs, Post.MEDIC)); assertEquals(Post.MEDIC, jobs.get(1L).duty());
        assertEquals(0, count(assign(Play.CREW, crew.subList(0, 2), Map.of()), Post.MEDIC));
    }
    @Test void nobodySwapsJobsForNoReason() {
        for (Play p : Play.values()) {
            var first = assign(p, five(), Map.of()); var crew = five();
            for (int i = 0; i < 5; i++) { Member o = crew.get(i); crew.set(i, new Member(o.id(), o.hp() - .04f * (i % 2), o.armour(), o.arm(), o.flank(), o.suppress(), o.toFoe() + (i - 2), o.toPrincipal() + (i % 2), o.aid())); }
            assertEquals(first, assign(p, crew, first), p.toString());
        }
    }
}
