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

    /** Compare the same view after warmup, measuring CPU wall time for frame submission. */
    static void rainLook() {
        t.section("QA: dry and wet street render time by precipitation budget");
        var p = g.player;
        float x = DevCity.road(3) + 4, z = DevCity.road(4) + 4;
        g.teleport(p, x, DevCity.FLOOR, z);
        CityChecks.daytime();
        int original = g.cfg.quality;
        try {
            g.reviewCam = new float[]{x + 1, DevCity.FLOOR + 1.75f, z + 3, x + 9, DevCity.FLOOR + 1, z + 22};
            for (int quality = 0; quality <= 2; quality++) {
                g.cfg.quality = quality;
                for (String sky : new String[]{"Sunny", "Rain", "Thunderstorm"}) {
                    t.need("apply " + sky, g.weatherSystem.force(sky, x, z, 3));
                    t.frames(20);
                    for (int i = 0; i < 6; i++) t.draw();
                    long[] frames = new long[36];
                    for (int i = 0; i < frames.length; i++) {
                        long start = System.nanoTime();
                        t.draw();
                        frames[i] = System.nanoTime() - start;
                    }
                    java.util.Arrays.sort(frames);
                    System.out.printf("    [rain] quality %d %s median %.2f ms p95 %.2f ms%n",
                            quality, sky, frames[18] / 1e6, frames[34] / 1e6);
                    t.shot("street-" + quality + "-" + sky);
                }
            }
        } finally {
            g.reviewCam = null;
            g.cfg.quality = original;
            CityChecks.daytime();
        }
    }

    static void coastLook() {
        t.section("QA: county shoreline, surf and sunset");
        var p = g.player;
        int width = g.vox.sizeX(), depth = g.vox.sizeZ();
        for (String[] entry : new String[][]{{"sunrise","6.2","Sunny"}, {"day","12","Clouds"},
                {"sunset","18.3","Clouds"}, {"dusk","19.2","Overcast"}, {"cloudy","12","Overcast"},
                {"storm","14","Thunderstorm"}}) {
            double hour = Double.parseDouble(entry[1]);
            int dir = hour < 12 ? 1 : -1;
            float x = dir > 0 ? width - 4.5f : 4.5f, z = depth * 0.5f;
            g.teleport(p, x, DevCity.FLOOR, z);
            g.state.minutes = Math.floor(g.state.minutes / 1440) * 1440 + hour * 60;
            t.need("weather preset " + entry[2], g.weatherSystem.force(entry[2], x, z, 3));
            t.frames(60);
            t.need("sand underfoot at " + entry[0], g.vox.block((int)x, DevCity.FLOOR - 1, (int)z) == rpg.world.Blocks.SAND);
            try {
                g.reviewCam = new float[]{x + dir, DevCity.FLOOR + 2, z + .5f, x + dir * 42, DevCity.FLOOR + 4, z + 19};
                t.shot("coast-" + entry[0]);
                g.reviewCam = new float[]{x, DevCity.FLOOR + 5, z, x + dir * 9, DevCity.FLOOR, z + 18};
                t.shot("beach-" + entry[0]);
            } finally { g.reviewCam = null; }
        }
        CityChecks.daytime();
    }

    /**
     * The county's sky through the day, shot from the same high spot and down a street toward the sun: sunrise, day,
     * golden, sunset, dusk, night, and cloud at noon. Compare against Asset Queue/Reference Photos. CITY_ONLY=skyLook.
     * CITY_SKY_HOURS=6.2,12 picks hours; the sky's sampled colours go to build/logs/sky-look.tsv.
     */
    static void skyLook() {
        t.section("QA: the sky's look through the day");
        var p = g.player;
        float[] spot = CityChecks005.clearSpot(p.x, p.z, 4, 20);
        g.teleport(p, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        double day0 = Math.floor(g.state.minutes / 1440) * 1440 + 1440;
        String[][] plan = {{"sunrise", "6.2", "Sunny"}, {"morning", "8.5", "Sunny"}, {"day", "12", "Clouds"}, {"golden", "17.2", "Sunny"},
                {"sunset", "18.3", "Clouds"}, {"dusk", "19.2", "Overcast"}, {"night", "23", "Sunny"}, {"cloudy", "12", "Overcast"}, {"rain", "13", "Rain"}};
        String pick = System.getenv("CITY_SKY_HOURS");
        var tsv = new StringBuilder("look\thour\tweather\tzenith\thorizon\tsun\n");
        float drawn = Gfx_reviewFog();
        try {
            for (String[] row : plan) {
                double hour = Double.parseDouble(row[1]);
                if (pick != null && !java.util.Arrays.asList(pick.split(",")).contains(row[1]) && !java.util.Arrays.asList(pick.split(",")).contains(row[0])) continue;
                g.state.minutes = day0 + hour * 60;
                g.weatherSystem.force(row[2], p.x, p.z, 3);
                t.frames(30);
                // the sun: east in the morning, west in the evening; look toward it, a touch up
                float dir = hour < 12 ? 1 : -1;
                g.reviewCam = new float[]{p.x - dir * 4, DevCity.FLOOR + 26, p.z - 3, p.x + dir * 60, DevCity.FLOOR + 30, p.z + 8};
                t.shot("sky-" + row[0] + "-high");
                g.reviewCam = new float[]{p.x - dir * 2, DevCity.FLOOR + 1.7f, p.z, p.x + dir * 40, DevCity.FLOOR + 5, p.z + 2};
                t.shot("sky-" + row[0] + "-street");
                g.reviewCam = null;
                var k = rpg.render.Look.at(rpg.render.Look.countyAt(p.x, p.z), hour, g.timeSystem.weather);
                tsv.append(row[0]).append('\t').append(row[1]).append('\t').append(row[2]).append('\t').append(hex(k.zenith())).append('\t').append(hex(k.horizon())).append('\t').append(hex(k.sun())).append('\n');
            }
        } finally { g.reviewCam = null; rpg.render.Gfx.reviewFogScale = drawn; }
        try { java.nio.file.Files.writeString(java.nio.file.Path.of("build/logs/sky-look.tsv"), tsv); } catch (java.io.IOException ignored) {}
        System.out.print(tsv);
        CityChecks.daytime();
        t.need("the sky gallery was shot", true);
    }
    private static float Gfx_reviewFog() { return rpg.render.Gfx.reviewFogScale; }
    private static String hex(float[] c) { return String.format("#%02x%02x%02x", (int) (Math.min(1, c[0]) * 255), (int) (Math.min(1, c[1]) * 255), (int) (Math.min(1, c[2]) * 255)); }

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
