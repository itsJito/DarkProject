package dark;

import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.ai.Npc;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

/**
 * Quality assurance out of the gate (MotionQa): the animations measured every frame against limits, so a change that
 * makes one pop, stretch, clip, bend a knee the wrong way, pass a hand through the body or go stiff fails here before
 * anyone sees it. CITY_ONLY=animQa runs it; build/logs/anim-qa.tsv keeps the numbers to compare a change against.
 * <ul>
 * <li>The player's five walks, walking and then sprinting.</li>
 * <li>An officer and a passer-by walking.</li>
 * <li>Every contextual takedown: the officer and the suspect from the grab to the struggle in the window.</li>
 * </ul>
 */
final class CityChecksQa {
    private CityChecksQa() {}

    static void animQa() {
        t.section("QA: motion quality of the animations");
        CityChecks.daytime();
        t.drawAll = true;
        List<MotionQa.Result> all = new ArrayList<>();
        try {
            walks(all);
            npcWalks(all);
            takedowns(all);
        } finally { t.drawAll = false; }
        t.motion.write(new java.io.File("build/logs/anim-qa.tsv"));
        List<String> faults = new ArrayList<>();
        for (MotionQa.Result r : all) if (!r.ok()) faults.add(r.name + ": " + r.faults);
        System.out.println("    (motion) " + all.size() + " recordings, " + faults.size() + " with faults");
        t.need("every recorded animation is free of pops, stretching, clipping, backward knees and hands through the body " + faults, faults.isEmpty() && all.size() > 10);
    }

    /** The player's walks: a few strides, a sprint, a stop - on open ground. */
    static void walks(List<MotionQa.Result> all) {
        var p = g.player;
        for (rpg.actor.Gait.Style style : new rpg.actor.Gait.Style[]{rpg.actor.Gait.Style.CIVILIAN, rpg.actor.Gait.Style.GANGSTER, rpg.actor.Gait.Style.FEMININE, rpg.actor.Gait.Style.SWAGGER, rpg.actor.Gait.Style.POSH}) {
            float[] spot = CityChecks005.clearSpot(p.x + 3, p.z + 3, 3, 14);
            g.teleport(p, spot[0], DevCity.FLOOR, spot[1] + 6); g.controller.snapTo(0);
            p.gaitStyle = style;
            t.frames(20);
            var tr = t.motion.track("walk " + style.name().toLowerCase(), p, new MotionQa.Limits().life(0.15f));
            for (int i = 0; i < 150; i++) { g.controller.in.forward = 1; t.frames(1); }
            for (int i = 0; i < 80; i++) { g.controller.in.forward = 1; g.controller.in.sprint = true; t.frames(1); }
            g.controller.in.forward = 0; g.controller.in.sprint = false;
            t.frames(50);
            all.add(tr.report());
        }
        p.gaitStyle = rpg.actor.Gait.Style.CIVILIAN;
    }

    /** An officer and a passer-by walking toward the player, framed so they are drawn every frame. */
    static void npcWalks(List<MotionQa.Result> all) {
        var p = g.player;
        float[] spot = CityChecks005.clearSpot(p.x, p.z, 4, 20);
        g.teleport(p, spot[0], DevCity.FLOOR, spot[1] - 9); g.controller.snapTo(0);
        t.frames(10);
        Npc cop = CityChecksStress.officerNear(spot[0], spot[1]);
        Npc walker = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0] + 2, spot[1] + 9, 0);
        for (Npc n : new Npc[]{cop, walker}) {
            if (n == null) continue;
            n.duty = null; n.hunt = null; g.ai.calm(n);
            g.teleport(n, spot[0] + (n == cop ? -1.5f : 1.5f), DevCity.FLOOR, spot[1] + 9);
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, spot[0] + (n == cop ? -1.5f : 1.5f), spot[1] - 6, 0, false, g.time + 30, "walking past");
            n.nextThink = 0;
        }
        g.reviewCam = new float[]{spot[0] + 6, DevCity.FLOOR + 2.2f, spot[1] + 2, spot[0], DevCity.FLOOR + 1, spot[1] + 1};
        var tc = cop == null ? null : t.motion.track("walk officer", cop, new MotionQa.Limits().life(0.12f));
        var tw = walker == null ? null : t.motion.track("walk passer-by", walker, new MotionQa.Limits().life(0.12f));
        t.frames(60 * 6);
        g.reviewCam = null;
        if (tc != null) all.add(tc.report());
        if (tw != null) all.add(tw.report());
        for (Npc n : new Npc[]{cop, walker}) if (n != null) n.duty = null;
    }

    /** Every contextual takedown, both bodies, from the grab through two seconds of the struggle. */
    static void takedowns(List<MotionQa.Result> all) {
        for (CityChecksStress.Trial tr : CityChecksStress.TRIALS) {
            List<Npc> helpers = new ArrayList<>();
            Npc o = CityChecksStress.stageTrial(tr, helpers);
            if (o == null) continue;
            String name = "takedown " + tr.kind().name().toLowerCase() + " from " + tr.from().name().toLowerCase();
            if (tr.prep() == CityChecksStress.Prep.RUNNING) { g.controller.in.forward = 1; g.controller.in.sprint = true; }
            c.arrests.player(o, tr.surrender());
            MotionQa.Track ts = null, to = null;
            double window = -1, next = 0;
            boolean lying = tr.kind().lying();
            // a fall is Sydney's (a ragdoll is not graded); what is graded is the rig either side of it. A hold on the ground
            // has the hands and feet on the ground (contact allowed more often), a slam's impact a sharper peak
            MotionQa.Limits lim = new MotionQa.Limits().pop(lying ? 1600 : 1100).clip(lying ? 0.15f : 0.03f).knee(lying ? 1 : 0.03f).torso(0.03f).life(0.08f);
            for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) {
                if (c.arrests.phase == dark.law.Arrests.Phase.GRAPPLE && ts == null) {
                    CityChecksStress.prep(CityChecksStress.Prep.NONE); g.controller.in.forward = 0;
                    ts = t.motion.track(name + " (suspect)", g.player, lim);
                    to = t.motion.track(name + " (officer)", o, lim);
                }
                if (c.arrests.phase == dark.law.Arrests.Phase.RESIST) {
                    if (window < 0) window = g.time;
                    if (g.time >= next) { c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); next = g.time + 1 / 4.0; }   // struggling, not enough to break free
                    if (g.time - window > 2.5) break;
                }
                t.frames(1);
            }
            if (ts != null) { MotionQa.Result r = ts.report(); all.add(r); }
            if (to != null) { MotionQa.Result r = to.report(); all.add(r); }
            if (c.arrests.busy()) c.arrests.reset();
            if (c.law.state == dark.law.CityLaw.State.INCARCERATED) c.law.release();
            c.enforcement.devWanted(0);
            for (Npc n : helpers) n.duty = null;
            CityChecksStress.prep(CityChecksStress.Prep.NONE); g.controller.in.forward = 0; g.controller.in.sprint = false;
            if (o.alive) { o.duty = null; g.ai.calm(o); }
            g.player.proneTilt = 0; g.player.restraintStyle = 0; g.player.restraint = 0;
            t.frames(20);
        }
    }
}
