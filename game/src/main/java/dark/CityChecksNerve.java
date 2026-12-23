package dark;

import static dark.CityChecks.*;

import dark.social.Temperament;
import dark.social.Ways;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import rpg.ai.Npc;

/** Nineteen sorts of people, and none of them the same sort. CITY_ONLY=nineteenWays */
final class CityChecksNerve {
    private CityChecksNerve() {}

    static void nineteenWays() {
        t.section("Temperaments: nineteen different people");
        var plans = new HashSet<Ways.Plan>(); var lines = new HashSet<String>(); int said = 0;
        var twins = new StringBuilder();
        for (Temperament a : Temperament.values()) {
            Ways w = Ways.of(a); plans.add(w.plan());
            for (var l : w.lines().values()) for (String s : l) { said++; lines.add(s); }
            for (Temperament b : Temperament.values()) if (b.ordinal() > a.ordinal()) {
                Ways v = Ways.of(b);
                double d = Math.abs(w.touchy() - v.touchy()) / 2 + Math.abs(w.delay() - v.delay()) / 3 + Math.abs(w.give() - v.give()) + Math.abs(w.run() - v.run()) + Math.abs(w.stand() - v.stand())
                        + Math.abs(w.window() - v.window()) + Math.abs(a.flee - b.flee) + Math.abs(a.fight - b.fight);
                if (d < .12) twins.append(a).append('/').append(b).append(String.format(" %.2f; ", d));
            }
        }
        t.need("each has its own first move when the door goes (" + plans.size() + ")", plans.size() == Temperament.values().length);
        t.need("nobody's borrowing anybody's lines (" + lines.size() + " of " + said + ")", lines.size() == said && said == 190);
        t.need("no two are the same person with a different name (" + twins + ")", twins.isEmpty());
        // and it reaches the street: how close is too close
        var room = new HashMap<Temperament, Npc>();
        for (Npc n : g.npcs) if (n.alive && !n.watch() && !n.soldier && !rpg.ai.Squads.crewed(n)) room.putIfAbsent(Temperament.of(n), n);
        t.need("all nineteen live in town (" + room.size() + ")", room.size() == Temperament.values().length);
        Map<String, Integer> heard = new HashMap<>();
        for (Npc n : room.values()) heard.merge(Ways.line(n, "cops", "Alright, alright! I give up."), 1, Integer::sum);
        t.need("told to put their hands up, nineteen different answers (" + heard.size() + ")", heard.size() == room.size());
        Npc cop = g.npcs.stream().filter(Npc::watch).findFirst().orElse(null);
        t.need("a copper still talks like a copper", cop != null && Ways.line(cop, "cops", "x").equals("x"));
    }

    /** Three of them after one of him. CITY_ONLY=footChase */
    static void footChase() {
        t.section("Police: a chase with more than one idea in it");
        java.util.List<Npc> crowd = new java.util.ArrayList<>(), cops = new java.util.ArrayList<>();
        float[] p = CityChecksStress.scene(6, crowd);
        Npc crook = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 3, p[1] - 3, 0);
        for (int i = 0; i < 3; i++) { Npc o = dark.ai.People.make(g, dark.ai.People.Kind.POLICE, crook.x - 9 - i * 2, crook.z + i * 2, 0); o.duty = null; cops.add(o); }
        t.frames(40);
        g.law.crime(crook, "THEFT", crowd.getFirst().id, 60, null, g.state.newRequestId());
        dark.law.Apprehension.Case k = null;
        for (int i = 0; i < 60 * 12 && (k = c.apprehension.cases.get(crook.id)) == null; i++) t.frames(1);
        t.need("there's a case", k != null);
        if (k == null) return;
        for (Npc o : cops) if (!k.officers.contains(o.id)) k.officers.add(o.id);
        k.step = dark.law.Apprehension.Step.FLEE; k.stepAt = g.time;
        int flips = 0, same = 0, frames = 0; var why = new HashMap<Long, String>(); boolean over = false;
        for (int i = 0; i < 60 * 60 && !over; i++) {
            t.frames(1); over = g.law.inCustody(crook) || !crook.alive;
            if (k.step != dark.law.Apprehension.Step.FLEE) continue;
            frames++; int direct = 0;
            for (Npc o : cops) if (o.duty != null) { String w = o.duty.why; if (!w.equals(why.put(o.id, w))) flips++; if (w.equals("apprehending a suspect")) direct++; }
            if (direct == cops.size()) same++;
        }
        System.out.println("    (chase) cut off " + k.cutOffs + ", out of breath " + k.winded.size() + ", tips " + k.tips + ", changes of mind " + flips + " in " + frames + " frames, " + c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 8), c.apprehension.log.size()));
        t.need("one of them goes round (" + k.cutOffs + ")", k.cutOffs >= 1);
        t.need("they don't all run at his back the whole way (" + same + " of " + frames + ")", frames > 0 && same < frames * .7);
        t.need("they make a decision and stick to it (" + flips + " changes)", flips <= 6 + frames / 60);
        t.need("they get him, breathing", crook.alive && (g.law.inCustody(crook) || k.step == dark.law.Apprehension.Step.SURRENDER));
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
        for (Npc n : cops) if (n.alive) g.ai.discard(n);
    }
}
