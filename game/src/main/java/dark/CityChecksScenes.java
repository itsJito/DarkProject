package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import astratto.cam.AstrattoCam;
import dark.ai.People;
import dark.ai.Routine;
import dark.social.Temperament;
import dark.world.DevCity;
import java.util.*;
import rpg.actor.Actor;
import rpg.ai.Brain;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.combat.Gore;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * Jim: something awful happens, and we watch the people who have to look at it. One scene a method, short, filmed, same
 * order same people every time. A resident does the crime with his own hands wherever that's possible.
 * CITY_ONLY=crimeFound. The numbers underneath each film say who saw what, with what, and what they did about it.
 */
final class CityChecksScenes {
    private CityChecksScenes() {}

    // ------------------------------------------------------------------ the place
    /** Where it happens (x, z), and up to two ways in from round a corner: start x, z, then the corner itself x, z. */
    private record Site(float x, float z, List<float[]> ways) {}
    private static Site site;
    private static float y() { return DevCity.FLOOR; }
    private static boolean see(float ax, float az, float bx, float bz, float h) { return g.vox.sight(ax, y() + 1.6f, az, bx, y() + h, bz); }
    private static boolean room(float x, float z) { return g.vox.navigation.validPoint(x, y(), z, d -> false) && g.vox.sight(x, y() + 1.9f, z, x, y() + 14, z); }

    /** The nearest bit of pavement with a wall to come round on two sides of it. Nothing about it is DevCity's, it only asks the map. */
    private static Site find() {
        if (site != null) return site;
        for (int r = 12; r < 120; r += 6) for (int k = 0; k < 16; k++) {
            float x = DevCity.spawnX + r * (float) Math.cos(k * Math.PI / 8), z = DevCity.spawnZ + r * (float) Math.sin(k * Math.PI / 8);
            float[] p = CityChecks005.clearSpot(x, z, 2, 2);
            if (Math.hypot(p[0] - x, p[1] - z) > 5 || !room(p[0], p[1])) continue;
            var ways = new ArrayList<float[]>();
            for (int a = 0; a < 32 && ways.size() < 2; a++) {
                float ang = a * (float) Math.PI / 16, cx = p[0] + 7.5f * (float) Math.cos(ang), cz = p[1] + 7.5f * (float) Math.sin(ang);
                if (!room(cx, cz) || !see(cx, cz, p[0], p[1], .4f)) continue;
                for (int b = -6; b <= 6; b++) {
                    float turn = ang + b * (float) Math.PI / 12, wx = cx + 7 * (float) Math.cos(turn), wz = cz + 7 * (float) Math.sin(turn);
                    if (Math.abs(b) < 3 || !room(wx, wz) || !see(wx, wz, cx, cz, 1) || see(wx, wz, p[0], p[1], 1.6f) || see(wx, wz, p[0], p[1], .4f)) continue;
                    if (!ways.isEmpty() && Math.hypot(ways.getFirst()[2] - cx, ways.getFirst()[3] - cz) < 5) continue;
                    ways.add(new float[]{wx, wz, cx, cz}); break;
                }
            }
            if (ways.size() == 2) { System.out.printf(Locale.ROOT, "    (scene) at %.1f,%.1f, in by %s and %s%n", p[0], p[1], Arrays.toString(ways.get(0)), Arrays.toString(ways.get(1))); return site = new Site(p[0], p[1], ways); }
        }
        return null;
    }

    /** Swept, dry, one o'clock, nobody about who isn't in it, and the player's not here. */
    private static Site stage(String title, double hour, String sky) {
        t.section("Crime scene: " + title);
        CityChecksEvents.bind(); CityChecks004.fresh(); CityChecksEvents.jump(hour);
        g.ui.console.core.set("ai_ignore_player", "1");   // he's holding the camera
        for (Npc n : cast) if (g.npcs.contains(n)) g.ai.discard(n);
        cast.clear(); wits.clear(); victim = killer = null; mopUp();
        Site s = find();
        if (!t.need("a pavement with a corner to come round", s != null)) return null;
        g.weatherSystem.force(sky, s.x, s.z, 5);
        t.at(s.x + 3, y(), s.z + 3, 0); clear(); t.run(1);
        for (int i = 1; i < SEED; i++) for (int k = 0; k < 137; k++) { g.state.newRequestId(); g.state.newEntityId(); }
        System.out.println("    (seed) " + SEED);
        return s;
    }
    /** Whoever else is around gets moved on. Checked again later: they walk back. */
    private static void clear() {
        for (Npc n : g.npcs) if (n.alive && !cast.contains(n) && Math.hypot(n.x - site.x, n.z - site.z) < 48) {
            float[] out = CityChecks005.clearSpot(site.x + 95 + (n.id % 7) * 3, site.z + 70, 1, 1); g.teleport(n, out[0], y(), out[1]);
        }
    }
    /** Nothing from the last scene comes along: not its blood, its police, its phone calls, its crowd or anybody's nerves. */
    private static void mopUp() {
        if (g.gore != null) g.gore.evidence.clear();
        c.enforcement.incidents.clear(); c.enforcement.perimeters.clear(); c.ems.scenes.clear(); c.remains.bodies.clear(); c.firearms.gunfire.clear();
        c.life.onlookers.forget(); c.life.motives.forget(); c.life.wary.forget(); c.life.drives.forget(); broken = false;
        for (Npc n : g.npcs) if (n.watch() || n.role == Npc.Role.MEDIC) { n.hunt = null; if (n.duty != null && n.duty.incident != 0) n.duty = null; }
    }
    /** Killed before the curtain went up. Whoever got wind of it while we were setting up didn't. */
    private static void unfound() {
        var b = c.remains.bodies.get(victim.id); if (b != null) { if (b.phase != dark.life.Remains.Phase.LYING) System.out.println("    (scene) somebody had already called him in while we set up; put back"); b.phase = dark.life.Remains.Phase.LYING; b.unit = 0; }
        for (var in : c.enforcement.incidents.values()) { in.reports.clear(); in.tasks.clear(); in.discovered = false; in.pursuit = dark.law.Enforcement.Pursuit.UNDETECTED; }
        c.enforcement.perimeters.clear(); c.ems.scenes.clear(); c.life.onlookers.forget();
        for (Npc n : g.npcs) if (n.watch() || n.role == Npc.Role.MEDIC) { n.hunt = null; n.duty = null; }
    }
    /** What we came to film never happened. Loudly, and not one number about how anybody took it. */
    private static boolean flop(String what) {
        if (t.reel != null) t.cut();
        System.out.println("    (VOID) " + what + ": no scene, no figures"); t.need("the scene happened at all: " + what, false); wits.clear(); return true;
    }

    /** Everybody where the scene needs them, or it isn't played: a clear line instead of a page of figures about nothing. */
    private static boolean given(String what, boolean ok) { return ok || !flop("didn't start right, " + what); }
    private static boolean loose(Npc n) { return n != null && n.alive && n.loaded && n.duty == null && n.fearOf == 0 && n.fightTarget == 0 && n.ragdoll == 0 && n.restraint == 0; }

    // ------------------------------------------------------------------ the people
    private static final List<Npc> cast = new ArrayList<>();
    private static Npc victim, killer; private static double at;

    /** A resident with somewhere to be (toX, toZ) and a temperament of our choosing: the trait that reads as it, and an id that lands on it. */
    private static Npc resident(Temperament want, String trait, float x, float z, float toX, float toZ) {
        for (int i = 0; i < 40; i++) {
            Npc n = People.make(g, People.Kind.CIVILIAN, x, z, 0);
            for (Npc o : g.npcs) if (o.routine != null && o.routine.postPlace != null && !o.watch()) {
                double h = g.state.hourOfDay();
                var r = new Routine("scene:" + n.id, "Local", h > 9.8 && h < 16 ? Routine.Schedule.IDLE : Routine.Schedule.LATE, o.routine.postPlace, o.routine.postPoint, null, trait, "");
                r.postX = toX; r.postY = y(); r.postZ = toZ; r.home = o.routine.home; n.routine = r; break;
            }
            n.hunger = n.fatigue = n.social = 0;
            if (want == null || Temperament.of(n) == want) { n.yaw = n.wantYaw = (float) Math.atan2(-(toX - x), -(toZ - z)); cast.add(n); return n; }
            g.ai.discard(n);
        }
        throw new IllegalStateException("nobody in town's " + want);
    }
    /** In the shop to shop. Without this they're somebody who works across town and is stood in the wrong building. */
    private static Npc customer(Npc n) { var r = n.routine; r.visitor = "LOCAL"; r.postPlace = "jeweler"; r.zoneSince = g.time; return n; }
    /** No police in the shop to begin with. The ones who come because of it are welcome. */
    private static void noPolice(dark.world.DevCity.Place shop) {
        for (Npc q : g.npcs) if (q.alive && q.loaded && q.watch() && !cast.contains(q) && shop.inside(q.x, q.z)) { float[] out = CityChecks005.clearSpot(site.x + 95, site.z + 70, 1, 1); System.out.println("    (inside) " + q.name + " is on the police, sent on his way first"); g.teleport(q, out[0], y(), out[1]); }
    }
    private static void smash(rpg.objects.Furniture box, int i) {
        float[] o = box.front(); g.wreckage.strike(box, i, box.x + o[0] * .25f + (i % 5 - 2) * .4f * Math.abs(o[1]), box.floor + 1.02f, box.z + o[1] * .25f + (i % 5 - 2) * .4f * Math.abs(o[0]), 30, -o[0], -.4f, -o[1], ItemDef.DamageType.BLUNT, killer);
    }
    private static dark.law.Enforcement.Incident theSmash() { long her = killer.id; return c.enforcement.incidents.values().stream().filter(k -> k.kind.equals("VANDALISM") && k.truth() == her).reduce((a, b) -> b).orElse(null); }
    /** How often a policeman's held them and asked, for this one. Off the city's own log, not off what he said. */
    private static long asked(Npc n) { var in = theSmash(); return in == null ? 0 : g.state.recent(2000).stream().filter(e -> e.type().equals("SceneQuestioned") && e.actor() == n.id && e.cause() == in.id).count(); }
    private static void look(Npc n, float x, float z) { n.yaw = n.wantYaw = (float) Math.atan2(-(x - n.x), -(z - n.z)); }
    private static void arm(Npc n, ItemDef d) {
        var it = new ItemStack(d, 1); if (dark.item.CityItems.firearm(d)) it.charges = dark.item.Guns.magazine(it);
        n.eq.set(d.slot, it); g.state.mint(d, 1); n.sheathed = false;
    }

    /** He goes for him and keeps going until it's done. False: he couldn't, and that's a finding, not something to fake. */
    private static boolean kill(int seconds, boolean filmed) {
        killer.provokedBy = victim.id;
        for (int i = 0; i < seconds * 60 && victim.alive; i++) {
            if (killer.fightTarget != victim.id || killer.goal != Brain.Goal.FIGHT) { killer.fightTarget = victim.id; killer.provokedBy = victim.id; killer.provokedUntil = g.time + 60; killer.goal = Brain.Goal.FIGHT; killer.hunt = null; }
            if (killer.main() != null && dark.item.CityItems.firearm(killer.main())) c.policeArms.ready(killer, victim);
            // one's enough. Healthy ones ran, and died three streets from the camera. Not before he swings, though: a man on his last legs draws his own crowd
            if (frail && (killer.cs.phase != rpg.actor.Actor.Combat.Phase.IDLE || victim.hp < victim.maxHp())) victim.hp = Math.min(victim.hp, victim.maxHp() * .12f);
            if (filmed) watch(1); else t.frames(1);
        }
        return !victim.alive;
    }
    /** Whose case is it. The same one gets smashed by an officer, everybody on the shop's payroll, somebody fighting back, and a thief. */
    static void crimeWhose() {
        Site s = stage("who gets in trouble for a broken case", 11, "Sunny"); if (s == null) return;
        var box = dark.world.CityFixtures.FURNITURE.get("jeweler/Jewelry case"); var shop = c.stores.get("jeweler"); if (!t.need("a case and a shop", box != null && shop != null)) return;
        float[] o = box.front(); float x = box.x + o[0], z = box.z + o[1]; t.at(box.x + o[0] * 4, box.floor, box.z + o[1] * 4, 0);
        Npc cop = People.make(g, People.Kind.POLICE, x, z, 0), thief = resident(null, "stern", x, z, x, z), fighter = resident(null, "calm", x, z, x, z), bully = resident(null, "restless", x + 2, z, x + 2, z); cast.add(cop);
        var who = new LinkedHashMap<String, Actor>(); who.put("officer", cop);
        for (long id : c.staffOf(shop)) if (g.actor(id) instanceof Npc n) who.put(id == shop.clerk ? "clerk" : "staff, not the clerk", n);
        // nobody second on the payroll here? Then the assigned clerk steps down and somebody else is it: he still works there
        long was = shop.clerk; if (!who.containsKey("staff, not the clerk") && who.get("clerk") != null) { shop.clerk = 0; System.out.println("    (whose) only one on the payroll, tried with the clerk's post empty: still staff " + c.staffOf(shop).contains(was)); shop.clerk = was; }
        fighter.fightTarget = bully.id; fighter.cs.lastAttacker = bully.id; fighter.cs.lastHurt = g.time; who.put("fighting back", fighter); who.put("nobody, it fell over", null); who.put("thief", thief);
        for (var e : who.entrySet()) {
            Actor by = e.getValue(); g.wreckage.restore(box); int before = 0, after = 0; for (var in : c.enforcement.incidents.values()) if (in.kind.equals("VANDALISM")) before++;
            for (int i = 0; i < 40 && !g.wreckage.damaged(box); i++) g.wreckage.strike(box, i % 10, box.x + o[0] * .25f, box.floor + 1.02f, box.z + o[1] * .25f, 60, -o[0], -.4f, -o[1], ItemDef.DamageType.BLUNT, by);
            for (int i = 0; i < 60 && box.placed; i++) g.wreckage.strike(box, i % 14, box.x + o[0] * .25f, box.floor + .5f, box.z + o[1] * .25f, 200, -o[0], -.4f, -o[1], ItemDef.DamageType.BLUNT, by);
            for (var in : c.enforcement.incidents.values()) if (in.kind.equals("VANDALISM")) after++;
            boolean thiefs = e.getKey().equals("thief"); t.need(e.getKey() + ": broke it, " + (after - before) + " crimes, " + (thiefs ? "one wanted" : "none wanted"), g.wreckage.damaged(box) && (after > before) == thiefs);
        }
        g.wreckage.restore(box); fighter.fightTarget = 0;
    }
    private static boolean frail = true;
    /** Is it my staging or is it the blood? The same knife on a man I've left at death's door and on one who's fine. */
    static void crimeBlood() {
        for (boolean weak : new boolean[]{true, false}) {
            Site s = stage("how much a stab bleeds, " + (weak ? "my way, one blow left in him" : "healthy, as in the real game"), 13, "Sunny"); if (s == null) return;
            victim = resident(null, "calm", s.x, s.z, s.x, s.z); killer = resident(Temperament.UNYIELDING, "stern", s.x + 1.2f, s.z, s.x + 1.2f, s.z); arm(killer, rpg.item.Items.find("knife"));
            CityChecksReel.film(weak ? "weak" : "healthy", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(victim), List.of(killer)); begin(s.x, s.z); frail = weak;
            float was = victim.hp; int blows = 0; double first = -1; killer.provokedBy = victim.id;
            for (int i = 0; i < 60 * 25; i++) {
                if (victim.alive && (killer.fightTarget != victim.id || killer.goal != Brain.Goal.FIGHT)) { killer.fightTarget = victim.id; killer.provokedBy = victim.id; killer.provokedUntil = g.time + 60; killer.goal = Brain.Goal.FIGHT; killer.hunt = null; }
                if (weak && victim.alive && killer.cs.phase != rpg.actor.Actor.Combat.Phase.IDLE && blows == 0) { victim.hp = Math.min(victim.hp, victim.maxHp() * .12f); was = victim.hp; }
                t.frames(1);
                if (victim.hp < was - .5f) { blows++; if (first < 0) { first = g.time; t.reel.mark("first blow"); } var w = g.gore.wounds.get(victim.id); System.out.printf(Locale.ROOT, "    (blood) %s, blow %d at %.2f s took %.0f of %.0f, bleeding %.3f, alive %b%n", weak ? "weak" : "healthy", blows, g.time - first, was - victim.hp, victim.maxHp(), w == null ? 0 : w.bleed, victim.alive); }
                was = victim.hp;
                if (first >= 0 && (Math.abs(g.time - first - 2) < .009 || Math.abs(g.time - first - 10) < .009)) System.out.printf(Locale.ROOT, "    (blood) %s, %.0f s after: %.4f on the ground in %d marks%n", weak ? "weak" : "healthy", g.time - first, g.gore.flow.volume(), g.gore.evidence.size());
                if (first >= 0 && g.time - first > 11) break;
            }
            frail = true; t.cut(); killer.fightTarget = 0; killer.provokedBy = 0; g.reviewCam = null; t.need("somebody got stabbed", blows > 0);
        }
    }
    /** Past saving: the ambulance window's shut, so it's a body and not a casualty. */
    private static void forGood() {
        Double fell = c.recovery.downed.get(victim.id); if (fell != null) c.recovery.downed.put(victim.id, fell - dark.life.Recovery.WINDOW - 1);
        killer.fightTarget = 0; killer.provokedBy = 0; t.run(1);
    }
    /** Knifed by a neighbour with nobody looking. The witnesses aren't in town yet. */
    private static boolean body(Site s, boolean stays) {
        victim = resident(null, "calm", s.x, s.z, s.x, s.z); killer = resident(Temperament.UNYIELDING, "stern", s.x + 1.2f, s.z, s.x + 1.2f, s.z);
        ItemDef knife = rpg.item.Items.find("knife"); arm(killer, knife);
        boolean dead = kill(30, false); if (dead) forGood();
        if (!dead && flop("nobody got killed")) return false;
        t.need(String.format(Locale.ROOT, "and he's lying where we need him (%.1f m off)", Math.hypot(victim.x - s.x, victim.z - s.z)), Math.hypot(victim.x - s.x, victim.z - s.z) < 5);
        if (stays) killer.sheathed = false;
        else { float[] far = CityChecks005.clearSpot(s.x + 110, s.z + 80, 1, 1); g.teleport(killer, far[0], y(), far[1]); }
        t.run(3); clear(); unfound(); return true;
    }

    // ------------------------------------------------------------------ what everybody made of it
    /** One witness. What reached them, what they did, when. Nothing here changes them, it only watches. */
    private static final class Wit {
        final Npc n; final String role; final List<String> log = new ArrayList<>();
        double saw = -1, sawKiller = -1, heard = -1, first = -1, call = -1, told = -1, left = -1, calm = -1, still, worstStill;
        String how = "", was = "", hid = "", said = "", choice = "", stillAs = ""; float fear, before = -1, peak; int memories; double nearest = 99; float sx, sz, syaw; double tracedAt = -9, knew = -1; boolean knows;
        /** How far their own feet have taken them towards the killer since they got scared (m), the worst of it, and seconds spent hiding where he can see them. */
        double towards, worstTowards, inView; float px = Float.NaN, pz;
        Wit(Npc n, String role) { this.n = n; this.role = role; memories = n.memories.size(); sx = n.x; sz = n.z; }
        void note(String s) { if (log.size() < 140) log.add(String.format(Locale.ROOT, "%6.2f  %s", g.time - at, s)); }
    }
    private static final List<Wit> wits = new ArrayList<>();
    private static float[] scene; private static double callIn, shotsAt; private static final Map<Long, Integer> onFile = new HashMap<>(); private static String callHow; private static float crowding, lens;
    /** CRIME_SEED=2: same street, other people and other dice. One seed proves nothing. */
    private static final int SEED = System.getenv("CRIME_SEED") == null ? 1 : Integer.parseInt(System.getenv("CRIME_SEED"));
    private static Wit wit(Npc n, String role) { Wit w = new Wit(n, role); wits.add(w); return w; }

    private static void begin(float x, float z) {
        at = g.time; scene = new float[]{x, z}; callIn = shotsAt = -1; callHow = ""; crowding = lens = 99; onFile.clear(); for (var in : c.enforcement.incidents.values()) onFile.put(in.id, in.reports.size());   // the last scene's calls aren't this one's
        for (Wit w : wits) { w.memories = w.n.memories.size(); w.was = ""; w.fear = c.life.motives.fear(w.n); }
    }
    private static boolean inView(Npc n, float x, float yy, float z, float reach) {
        float dx = x - n.x, dz = z - n.z, d = (float) Math.hypot(dx, dz);
        return d < reach && (d < 1.5f || (-Math.sin(n.yaw) * dx - Math.cos(n.yaw) * dz) / d > .15) && g.vox.sight(n.x, n.eyeY(), n.z, x, yy, z);
    }
    private static void acts(Wit w, String what) { if (w.first < 0) { w.first = g.time; w.before = w.fear; w.how = w.saw >= 0 ? "eyes" : w.heard >= 0 ? "ears" : "NOTHING"; w.note("first reaction (" + w.how + "): " + what); } }

    private static void sample(double dt) {
        boolean shots = c.firearms.shotsNear(scene[0], scene[1], 30, 1) > 0; if (shots && shotsAt < 0) shotsAt = g.time;
        for (Wit w : wits) {
            Npc n = w.n; if (!n.alive || !g.npcs.contains(n)) continue;
            double d = Math.hypot(n.x - scene[0], n.z - scene[1]);
            if (w.saw < 0 && spill() && inView(n, scene[0], y() + .3f, scene[1], 18)) { w.saw = g.time; w.note(String.format(Locale.ROOT, "could see it from %.1f m", d)); }
            if (w.sawKiller < 0 && killer != null && killer.loaded && g.ai.canSee(n, killer)) { w.sawKiller = g.time; w.note("could see " + killer.name); }
            if (w.heard < 0 && brokeAt >= 0 && d < 18) { w.heard = g.time; w.note("heard it go"); }
            if (w.heard < 0) {
                if (shots && d < 60) { w.heard = g.time; w.note("a gun going off, " + Math.round(d) + " m"); }
                else for (Wit o : wits) if (o != w && o.first >= 0 && o.n.speech != null && o.n.distTo(n) < 14) { w.heard = g.time; w.note("heard " + o.n.name + ": " + o.n.speech); break; }
            }
            if (killer != null && killer.alive && killer.loaded && (n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.HIDE) && n.distTo(killer) < 25) {
                if (!Float.isNaN(w.px)) { w.towards += Math.hypot(w.px - killer.x, w.pz - killer.z) - Math.hypot(n.x - killer.x, n.z - killer.z); w.worstTowards = Math.max(w.worstTowards, w.towards); }
                w.px = n.x; w.pz = n.z;
                if (g.time - w.tracedAt > 1) { w.tracedAt = g.time; boolean k = c.smart.exits.knows(n, killer); if (k) w.knew = g.time;
                    w.note(String.format(Locale.ROOT, "  %.1f, %.1f, %s at %.1f, %.1f, %.1f m, knows where %b, thinks %.1f, %.1f, going to %.1f, %.1f; %+.1f m nearer so far", n.x, n.z, killer.name, killer.x, killer.z, n.distTo(killer), k, n.fearX, n.fearZ, n.gx, n.gz, w.towards)); }
                if (n.goal == Brain.Goal.HIDE && Math.hypot(n.vx, n.vz) < .3 && g.vox.sight(killer.x, killer.eyeY(), killer.z, n.x, n.chestY(), n.z)) w.inView += dt;
            } else w.px = Float.NaN;
            float f = c.life.motives.fear(n);
            if (f > w.fear + .04f) { acts(w, "fear"); w.note(String.format(Locale.ROOT, "fear %.2f to %.2f", w.fear, f)); }
            w.fear = f; w.peak = Math.max(w.peak, f);
            for (int i = w.memories; i < n.memories.size(); i++) { Memory m = n.memories.get(i); w.note("remembers " + m.kind + " (" + m.source + ", " + (m.subject == 0 ? "nobody named" : g.nameOf(m.subject)) + "): " + m.detail);
                if (killer != null && m.subject == killer.id && m.witnessed()) w.knows = true; if (m.source.startsWith("rumor")) { if (w.heard < 0) w.heard = g.time; } }
            w.memories = n.memories.size();
            String now = n.goal + (n.duty == null ? "" : "/" + n.duty.why) + (c.life.onlookers.watching(n) ? " [gawping]" : "") + (n.phoneUp > .5f ? " [phone up]" : "") + (n.cower > .5f ? " [cowering]" : "") + (n.handsUp > .5f ? " [hands up]" : "");
            if (n.goal == Brain.Goal.HIDE && !n.lastOutcome.equals(w.hid)) { w.hid = n.lastOutcome; w.note(String.format(Locale.ROOT, "(%s, %.1f m from %s, %s)", w.hid, killer == null ? 99 : n.distTo(killer), killer == null ? "nobody" : killer.name, killer != null && g.ai.canSee(n, killer) ? "in view" : "out of view")); }
            if (!now.equals(w.was)) {
                boolean fresh = !w.was.isEmpty(); w.was = now; w.note(now + (n.goal == Brain.Goal.CITY || n.goalReason == null ? "" : ": " + n.goalReason));
                if (fresh && (n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.HIDE || n.goal == Brain.Goal.REPORT_CRIME || n.goal == Brain.Goal.SEARCH || n.duty != null || c.life.onlookers.watching(n))) { acts(w, now); if (w.choice.isEmpty()) w.choice = now; }
            }
            if (n.speech == null) w.said = ""; else if (!n.speech.equals(w.said)) { w.said = n.speech; w.note("\"" + n.speech + "\""); if (w.saw >= 0 || w.heard >= 0) acts(w, "says something"); }
            boolean calling = n.goal == Brain.Goal.REPORT_CRIME || n.phoneEar && n.phoneUp > .5f; if (calling && w.call < 0) { w.call = g.time; w.note("starts to report it"); }
            if (w.first >= 0 && w.left < 0 && d > 22) { w.left = g.time; w.note("clear of it"); }
            if (w.peak >= .2f && f < .2f && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.HIDE) { if (w.calm < 0) { w.calm = g.time; w.note("calm again"); } } else w.calm = -1;
            if (victim != null && !victim.alive) w.nearest = Math.min(w.nearest, d);
            // looking round counts for something. A post doesn't turn its head
            boolean turned = Math.abs(rpg.actor.Actor.wrap(n.yaw - w.syaw)) > .4;
            if (Math.hypot(n.x - w.sx, n.z - w.sz) > .3 || turned || w.first < 0 || n.speech != null || calling || n.goal == Brain.Goal.HIDE && n.sneaking) { w.sx = n.x; w.sz = n.z; w.syaw = n.yaw; w.still = 0; } else if ((w.still += dt) > w.worstStill) { w.worstStill = w.still; w.stillAs = now + " '" + n.lastOutcome + "'" + (w.still > 6 ? String.format(Locale.ROOT, ", till %.0f s, at %.1f, %.1f, %s %.1f, %.1f, stuck %b, told to wait %.1f s, %s", g.time - at, n.x, n.z, n.hasGoalPos ? "off to" : "not going anywhere, last went to", n.gx, n.gz, n.stuck, Math.max(0, n.waitUntil - g.time), n.routine == null ? "" : n.routine.doing) : ""); }
            crowding = Math.min(crowding, (float) Math.hypot(n.x - g.player.x, n.z - g.player.z));
            // the lens is a different thing from the man holding it: he stands behind and nobody can see him
            if (t.reel != null && t.reel.rolling() && g.reviewCam != null) { float up = g.reviewCam[1] - Math.max(n.y, Math.min(n.eyeY(), g.reviewCam[1])); lens = Math.min(lens, (float) Math.sqrt(Math.pow(n.x - g.reviewCam[0], 2) + up * up + Math.pow(n.z - g.reviewCam[2], 2))); }
        }
        if (callIn < 0) {
            var b = victim == null ? null : c.remains.bodies.get(victim.id);
            if (b != null && b.reportedAt >= at) { callIn = g.time; callHow = "the ambulance knows about the body"; }
            else for (var in : c.enforcement.incidents.values()) if ((victim != null && in.victim == victim.id || !onFile.containsKey(in.id) && Math.hypot(in.x - scene[0], in.z - scene[1]) < 25) && in.reports.size() > onFile.getOrDefault(in.id, 0)) { callIn = g.time; callHow = "on the police's file, from " + in.reports.get(onFile.getOrDefault(in.id, 0)).source; }
            if (callIn >= 0) for (Wit w : wits) w.note("** " + callHow);
        }
    }
    private static boolean spill() { return !g.gore.evidence.isEmpty() || victim != null && !victim.alive || broken; }
    private static boolean broken; private static double brokeAt = -1;
    private static void watch(int frames) { for (int i = 0; i < frames; i++) { t.frames(1); sample(1 / 60.0); } }
    /** On film for a while, then without the camera until they've got over it or the time's up. */
    private static void play(int filmed, int after) {
        watch(filmed * 60); t.cut();
        for (int i = 0; i < after * 4; i++) { if (i % 8 == 7) t.frames(1); t.run(.25f); sample(.25); }
    }

    /** The lot, in plain words, and everything about it that's wrong. */
    private static void verdict(boolean police) {
        var wrong = new ArrayList<String>();
        for (Wit w : wits) {
            String who = w.role + " " + w.n.name;
            System.out.printf(Locale.ROOT, "    (witness) %s, %s: by %s, saw it %s, first reaction %s (%s after), fear %.2f to %.2f, chose %s, calling %s, calm %s, closest %.1f m%n", who, Temperament.of(w.n), w.how.isEmpty() ? "nothing" : w.how, when(w.saw), when(w.first),
                    w.first < 0 || w.saw < 0 && w.heard < 0 ? "-" : String.format(Locale.ROOT, "%.2f s", w.first - (w.saw < 0 ? w.heard : w.heard < 0 ? w.saw : Math.min(w.saw, w.heard))), Math.max(0, w.before), w.peak, w.choice.isEmpty() ? "nothing" : w.choice, when(w.call), when(w.calm), w.nearest);
            for (String l : w.log) System.out.println("        " + l);
            if (w.first < 0 && (w.saw >= 0 || w.heard >= 0)) wrong.add(who + " had it in front of them and did nothing");
            if (w.how.equals("NOTHING")) wrong.add(who + " reacted to something they'd neither seen nor heard");
            if (w.saw >= 0 && w.first >= 0 && w.first - w.saw < .2 && w.first >= w.saw) wrong.add(who + String.format(Locale.ROOT, " took %.2f s to understand it: nobody's that quick", w.first - w.saw));
            if (w.knows && w.sawKiller < 0) wrong.add(who + " knows who did it and never laid eyes on him");
            if (w.worstStill > 8) wrong.add(who + String.format(Locale.ROOT, " stood like a post for %.0f s (%s)", w.worstStill, w.stillAs));
            if (w.worstTowards > 1.5) wrong.add(who + String.format(Locale.ROOT, " was scared and went %.1f m nearer the killer", w.worstTowards));
            if (w.inView > 1.5) wrong.add(who + String.format(Locale.ROOT, " hid for %.1f s where the killer could see them", w.inView));
            if (w.nearest < .55) wrong.add(who + String.format(Locale.ROOT, " walked through the body (%.2f m)", w.nearest));
            if (w.peak >= .2f && w.calm < 0) wrong.add(who + String.format(Locale.ROOT, " never calmed down (still %.2f, %s)", w.fear, w.was));
        }
        for (int i = 0; i < wits.size(); i++) for (int j = i + 1; j < wits.size(); j++) { Wit a = wits.get(i), b = wits.get(j); if (a.first >= 0 && b.first >= 0 && Math.abs(a.first - b.first) < .034) wrong.add(a.n.name + " and " + b.n.name + " went off in the same frame"); }
        if (callIn >= 0 && !police && !callHow.contains("alarm:")) { double rang = wits.stream().mapToDouble(w -> w.call).filter(v -> v >= 0).min().orElse(-1); if (rang < 0 || callIn - rang < 3) wrong.add(String.format(Locale.ROOT, "word got out at %.1f s (%s) and %s", callIn - at, callHow, rang < 0 ? "nobody had rung anybody" : String.format(Locale.ROOT, "the call was %.1f s old", callIn - rang))); }
        System.out.printf(Locale.ROOT, "    (scene) word out %s %s; nearest anybody came to the lens %.1f m, to the invisible player %.1f m%n", when(callIn), callHow, lens, crowding);
        for (String s : wrong) System.out.println("    (wrong) " + s);
        t.need("the lens kept out of it (" + String.format(Locale.ROOT, "%.1f", lens) + " m)", lens > .8f);
        t.need("nothing a player would laugh at (" + wrong.size() + ")", wrong.isEmpty());
        g.reviewCam = null;
    }
    private static String when(double v) { return v < 0 ? "never" : String.format(Locale.ROOT, "at %.2f s", v - at); }

    // ------------------------------------------------------------------ the scenes
    /** Somebody comes round the corner and there he is. The one behind can't see him yet, only her. */
    private static void walkIn(Site s, String film, Temperament first, String trait, double friend, int seconds, int after) {
        float[] w = s.ways.getFirst(), o = s.ways.getLast();
        Npc one = resident(first, trait, w[0], w[1], o[2], o[3]);
        float dx = w[0] - w[2], dz = w[1] - w[3], l = (float) Math.hypot(dx, dz); float[] back = CityChecks005.clearSpot(w[0] + dx / l * 5, w[1] + dz / l * 5, 0, 0);
        Npc two = resident(Temperament.CURIOUS, "nosy", back[0], back[1], o[2], o[3]);
        if (friend > 0) { c.relations.nudge(one.id, victim.id, (float) friend, "old friends"); c.relations.nudge(victim.id, one.id, (float) friend, "old friends"); }
        wit(one, "first"); wit(two, "behind"); t.frames(2);
        boolean seen = CityChecksReel.film(film, AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(one), List.of(victim));
        begin(victim.x, victim.z);
        for (int i = 0; i < 60 * 14 && wits.getFirst().saw < 0; i++) watch(1);
        if (seen) t.reel.mark("sees him");
        t.need("she came round the corner and could see him", wits.getFirst().saw >= 0);
        play(seconds, after); verdict(false);
    }

    /** Nobody about but the dead man. */
    static void crimeFound() { Site s = stage("a body, and nobody else there", 13, "Sunny"); if (s != null && body(s, false)) walkIn(s, "found", Temperament.ANXIOUS, "nervous", 0, 20, 45); }
    /** Found, rung in, by whom, how long it took. The ambulance hearing about it some other way doesn't count. */
    static void crimeRung() {
        Site s = stage("does anybody ring it in", 13, "Sunny"); if (s == null || !body(s, false)) return;
        float[] w = s.ways.getFirst(), o = s.ways.getLast(); Npc one = resident(Temperament.ANXIOUS, "nervous", w[0], w[1], o[2], o[3]); Wit it = wit(one, "finder"); t.frames(2);
        CityChecksReel.film("rung", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(one), List.of(victim)); begin(victim.x, victim.z);
        Memory call = null; double through = -1;
        for (int i = 0; i < 60 * 90 && through < 0; i++) {
            if (i == 60 * 45) t.cut();
            // anybody with a badge or a medic's bag may find him too, they've got a radio. Not today, this is about her
            for (Npc n : g.npcs) if ((n.watch() || n.role == Npc.Role.MEDIC) && n.alive && Math.hypot(n.x - s.x, n.z - s.z) < 45) { float[] out = CityChecks005.clearSpot(s.x + 95 + (n.id % 7) * 3, s.z + 70, 1, 1); g.teleport(n, out[0], y(), out[1]); }
            watch(1);
            for (Memory m : one.memories) if (m.kind.equals("MURDER") && m.victim == victim.id && m.witnessed()) { call = m; if (m.reported) through = g.time; }
        }
        var b = c.remains.bodies.get(victim.id); String how = "nobody";
        for (var e : g.state.recent(600)) if (e.type().equals("BodyReported") && e.subject() == victim.id) how = e.payload();
        System.out.printf(Locale.ROOT, "    (rung) found by %s %s, on the phone %s, through %s; the ambulance: %s%n", one.name, when(it.saw), when(it.call), when(through), how);
        t.need("she found him", it.saw >= 0 && call != null); t.need("she rang it in herself", it.call >= 0 && through >= it.call); t.need("the ambulance has it from her and not before", b != null && b.reportedAt >= it.call && it.call >= 0);
        play(2, 20); verdict(false);
    }
    /** The same, and the one who did it hasn't gone anywhere. */
    static void crimeArmed() { Site s = stage("the killer's still there with the knife", 13, "Sunny"); if (s != null && body(s, true)) walkIn(s, "armed", Temperament.CAUTIOUS, "nervous", 0, 18, 40); }
    /** She knows him. */
    static void crimeFriend() { Site s = stage("it's somebody she knows", 13, "Sunny"); if (s != null && body(s, false)) walkIn(s, "friend", Temperament.PROTECTIVE, "generous", .9, 20, 40); }
    static void crimeNight() { Site s = stage("a body in the rain at night", 22, "Rain"); if (s != null && body(s, false)) walkIn(s, "night", Temperament.ANXIOUS, "nervous", 0, 20, 40); }

    /** An officer on his way past finds it before anybody else does. */
    static void crimeCop() {
        Site s = stage("an officer finds it first", 13, "Sunny"); if (s == null || !body(s, false)) return;
        float[] w = s.ways.getFirst(); Npc cop = People.make(g, People.Kind.POLICE, w[0], w[1], 0); cast.add(cop);
        cop.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, s.x + (s.x - w[2]) * .4f, s.z + (s.z - w[3]) * .4f, Float.NaN, false, g.time + 25, "walking his round");
        wit(cop, "officer"); t.frames(2);
        CityChecksReel.film("cop", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(cop), List.of(victim)); begin(victim.x, victim.z);
        for (int i = 0; i < 60 * 14 && wits.getFirst().saw < 0; i++) watch(1);
        t.reel.mark("sees him"); play(22, 15); verdict(true);
    }

    /** Stood about in the street when it happens, all at different distances, some of them looking the other way. */
    private static void bystanders(Site s, int many) {
        Temperament[] who = {Temperament.ANXIOUS, Temperament.CURIOUS, Temperament.PROTECTIVE, Temperament.AVOIDANT, Temperament.COMPOSED, Temperament.VOLATILE};
        String[] trait = {"nervous", "nosy", "generous", "quiet", "calm", "restless"};
        for (int i = 0; i < many; i++) {
            float a = i * 2 * (float) Math.PI / many + .4f, r = 4.5f + i % 3 * 2.5f; float[] p = CityChecks005.clearSpot(s.x + r * (float) Math.cos(a), s.z + r * (float) Math.sin(a), 0, 0);
            Npc n = resident(who[i % 6], trait[i % 6], p[0], p[1], p[0], p[1]); if (i % 2 == 0) look(n, s.x, s.z); else look(n, 2 * n.x - s.x, 2 * n.z - s.z);
            wit(n, "bystander " + (i + 1));
        }
    }
    private static List<Npc> people() { return wits.stream().map(w -> w.n).toList(); }

    /** Knifed in front of five people. */
    static void crimeKilling() {
        Site s = stage("killed in front of everybody", 13, "Sunny"); if (s == null) return;
        victim = resident(null, "calm", s.x, s.z, s.x, s.z); killer = resident(Temperament.UNYIELDING, "stern", s.x + 3, s.z, s.x + 3, s.z); bystanders(s, 5); t.run(1);
        for (Wit w : wits) if (!given(w.n.name + " should be standing about nearby", loose(w.n) && w.n.distTo(victim) < 16)) return;
        if (!given("he should be next to her", killer.distTo(victim) < 5 && loose(victim))) return;
        arm(killer, rpg.item.Items.find("knife"));
        // the film's about them, not him. CRIME_LENS=2 is the same thing again from close up on one of them
        String lensOn = System.getenv("CRIME_LENS");
        if (lensOn != null) CityChecksReel.film("killing", AstrattoCam.Size.FULL, AstrattoCam.Angle.FRONT, List.of(people().get(Integer.parseInt(lensOn) - 1)), List.of());
        else { CityChecksReel.film("killing", AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, people(), List.of(victim)); CityChecksReel.tripod = true; }
        begin(s.x, s.z);
        boolean dead = kill(25, true); if (!dead && flop("nobody got killed")) return; scene = new float[]{victim.x, victim.z}; t.reel.mark("he goes down");
        killer.fightTarget = 0; killer.provokedBy = 0; play(34, 22); verdict(false);
    }

    /** Round the corner and out of sight. All they get is the noise. */
    static void crimeShots() {
        Site s = stage("shots, and nothing to see", 13, "Sunny"); if (s == null) return;
        victim = resident(null, "calm", s.x, s.z, s.x, s.z); killer = resident(Temperament.UNYIELDING, "stern", s.x + 4, s.z, s.x + 4, s.z);
        Temperament[] who = {Temperament.ANXIOUS, Temperament.CURIOUS, Temperament.COMPOSED, Temperament.PROTECTIVE}; String[] trait = {"nervous", "nosy", "calm", "generous"};
        for (int i = 0; i < 4; i++) { float[] w = s.ways.get(i / 2), p = CityChecks005.clearSpot(w[0] + i % 2 * 1.5f, w[1] + i % 2 * 1.5f, 0, 0); Npc n = resident(who[i], trait[i], p[0], p[1], p[0], p[1]); wit(n, "round the corner " + (i + 1)); }
        t.run(1); arm(killer, dark.item.CityItems.PISTOL);
        CityChecksReel.film("shots", AstrattoCam.Size.FULL, AstrattoCam.Angle.ANY, people().subList(0, 2), List.of()); begin(s.x, s.z);
        boolean dead = kill(30, true); if (!dead && flop("nobody got shot")) return; t.reel.mark("shot"); scene = new float[]{victim.x, victim.z};
        killer.fightTarget = 0; killer.provokedBy = 0; play(16, 45); verdict(false);
    }

    /** An arm on the pavement, a trail going off, and nobody attached to it. */
    static void crimeLimb() {
        Site s = stage("an arm, blood, nobody", 13, "Sunny"); if (s == null || !body(s, false)) return;
        g.gore.sever(victim, Gore.Part.ARM_L, 1, 0, killer); t.run(2);
        for (int i = 1; i < 6; i++) g.gore.evidence(Gore.Kind.BLOOD, s.x + (s.x - s.ways.getFirst()[2]) * i * .12f, y(), s.z + (s.z - s.ways.getFirst()[3]) * i * .12f, .5f, victim.id, killer.id);
        Npc gone = victim; float[] far = CityChecks005.clearSpot(s.x + 110, s.z + 86, 1, 1); g.gore.evidence.removeIf(e -> e.kind == Gore.Kind.BODY);
        c.remains.bodies.remove(gone.id); g.ai.discard(gone); cast.remove(gone); victim = null;
        float[] w = s.ways.getFirst(), o = s.ways.getLast(); Npc one = resident(Temperament.PRAGMATIC, "nosy", w[0], w[1], o[2], o[3]); wit(one, "first"); t.frames(2);
        CityChecksReel.film("limb", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(one), List.of()); begin(s.x, s.z);
        for (int i = 0; i < 60 * 14 && wits.getFirst().saw < 0; i++) watch(1);
        t.reel.mark("sees it"); play(20, 30); verdict(false);
    }

    /** One of them robs another at knifepoint with people about. */
    static void crimeMugged() {
        Site s = stage("a mugging with people about", 13, "Sunny"); if (s == null) return;
        victim = resident(Temperament.TIMID, "timid", s.x, s.z, s.x, s.z); killer = resident(Temperament.UNYIELDING, "stern", s.x + 1.3f, s.z, s.x + 1.3f, s.z); bystanders(s, 4); t.run(1);
        arm(killer, rpg.item.Items.find("knife")); look(killer, victim.x, victim.z); look(victim, killer.x, killer.z);
        CityChecksReel.film("mugged", AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, List.of(victim), people()); begin(s.x, s.z); broken = true;
        // residents don't rob each other on their own yet, so the threat is put on by hand and the law's told what happened. What everybody does next is theirs
        victim.handsUpUntil = g.time + 4; g.ai.say(killer, "Wallet. Now."); g.law.crime(killer, "ROBBERY", victim.id, 40, null, g.state.newRequestId()); t.reel.mark("robbed");
        play(16, 35); broken = false; verdict(false);
    }

    /** Floor to stand on inside the same shop, nearest to there. The other one wants four blocks of headroom and puts customers in the road. */
    private static float[] indoors(rpg.objects.Furniture by, float x, float z) {
        var shop = DevCity.placeAt(by.x, by.z); float[] best = {x, z}; double d = 99;
        for (float dx = -5; dx <= 5; dx += .5f) for (float dz = -5; dz <= 5; dz += .5f) {
            double q = Math.hypot(dx, dz);
            if (q < d && shop != null && shop.inside(x + dx, z + dz) && g.vox.navigation.validPoint(x + dx, by.floor, z + dz, door -> false)) { d = q; best = new float[]{x + dx, z + dz}; }
        }
        return best;
    }
    /** The jeweller's case goes in with customers stood next to it. */
    static void crimeSmash() {
        Site s = stage("the jewelry case gets smashed", 11, "Sunny"); if (s == null) return;
        var box = dark.world.CityFixtures.FURNITURE.get("jeweler/Jewelry case"); if (!t.need("a case to smash", box != null)) return;
        float[] o = box.front(); float sx = o[1], sz = -o[0];
        t.at(box.x + o[0] * 3, box.floor, box.z + o[1] * 3, 0);
        killer = resident(Temperament.UNYIELDING, "stern", box.x + o[0], box.z + o[1], box.x + o[0], box.z + o[1]);
        Temperament[] who = {Temperament.ANXIOUS, Temperament.CURIOUS, Temperament.PROTECTIVE}; String[] trait = {"nervous", "nosy", "generous"};
        for (int i = 0; i < 3; i++) { float[] p = indoors(box, box.x + o[0] * (2.2f + i) + sx * (i - 1) * 1.8f, box.z + o[1] * (2.2f + i) + sz * (i - 1) * 1.8f); Npc n = customer(resident(who[i], trait[i], p[0], p[1], p[0], p[1])); if (i > 0) look(n, box.x, box.z); wit(n, "customer " + (i + 1)); }
        if (g.actor(c.stores.get("jeweler").clerk) instanceof Npc clerk && clerk.alive && clerk.loaded && clerk.distTo(box.x, box.z) < 15) wit(clerk, "clerk");
        var shop = dark.world.DevCity.place("jeweler"); noPolice(shop);
        t.run(1); arm(killer, rpg.item.Items.find("knife")); look(killer, box.x, box.z);
        if (!given("no police in the shop", g.npcs.stream().noneMatch(q -> q.alive && q.loaded && q.watch() && shop.inside(q.x, q.z)))) return;
        for (Wit w : wits) if (!given(w.n.name + " should be in the shop with nothing on their mind", loose(w.n) && shop.inside(w.n.x, w.n.z))) return;
        if (!given("she should be at the case", killer.distTo(box.x, box.z) < 2.5)) return;
        for (Npc q : g.npcs) if (q.alive && q.loaded && shop.inside(q.x, q.z)) System.out.printf("    (inside) %s: %s, posted at %s, visitor %s, %s%n", q.name, q.routine == null ? "no routine" : q.routine.schedule, q.routine == null ? "-" : q.routine.postPlace, q.routine == null ? "-" : q.routine.visitor, q.lastOutcome);
        CityChecksReel.film("smash", AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, people(), List.of(killer)); begin(box.x, box.z); watch(60); broken = true;
        for (int i = 0; i < 10; i++) { g.wreckage.strike(box, i, box.x + o[0] * .25f + (i % 5 - 2) * .4f * Math.abs(o[1]), box.floor + 1.02f, box.z + o[1] * .25f + (i % 5 - 2) * .4f * Math.abs(o[0]), 30, -o[0], -.4f, -o[1], ItemDef.DamageType.BLUNT, killer); if (i == 0) { t.reel.mark("smash"); brokeAt = g.time; } watch(8); }
        // done, and off out by the door. Stood there till the police came she was a shop dummy with a knife
        float[] off = DevCity.place("plaza").point("gather"); var r = killer.routine; r.visitor = "LOCAL"; r.postPlace = "plaza"; r.postX = off[0]; r.postY = off[1]; r.postZ = off[2]; r.zoneSince = -1; r.beatUntil = -1; killer.nextThink = 0;
        t.need("smashing up a shop is a crime", c.enforcement.incidents.values().stream().anyMatch(in -> in.kind.equals("VANDALISM") && in.truth() == killer.id));
        play(14, 46); g.wreckage.restore(box); broken = false; brokeAt = -1; verdict(false);
    }

    /** She's gone before anybody's turned round, and a customer's stood next to what's left. He's done nothing, and that's what the police get told. */
    static void crimeInnocent() {
        Site s = stage("an innocent man next to the wreckage", 11, "Sunny"); if (s == null) return;
        var box = dark.world.CityFixtures.FURNITURE.get("jeweler/Jewelry case"); if (!t.need("a case to smash", box != null)) return;
        float[] o = box.front(); var shop = dark.world.DevCity.place("jeweler"); t.at(box.x + o[0] * 4, box.floor, box.z + o[1] * 4, 0);
        killer = resident(Temperament.UNYIELDING, "stern", box.x + o[0], box.z + o[1], box.x + o[0], box.z + o[1]);
        float[] p = indoors(box, box.x + o[0] * 1.6f + o[1] * 1.5f, box.z + o[1] * 1.6f - o[0] * 1.5f); Npc innocent = customer(resident(Temperament.COMPOSED, "calm", p[0], p[1], p[0], p[1]));
        Npc clerk = g.actor(c.stores.get("jeweler").clerk) instanceof Npc q ? q : null;
        noPolice(shop);
        // the scene before this one may have sent him home
        if (clerk != null && loose(clerk) && !shop.inside(clerk.x, clerk.z)) { float[] c0 = indoors(box, clerk.routine.postX, clerk.routine.postZ); g.teleport(clerk, c0[0], box.floor, c0[1]); }
        t.run(1);
        g.teleport(innocent, p[0], box.floor, p[1]);   // he's a customer, he wanders
        System.out.printf(Locale.ROOT, "    (inside) %s is %.1f m from the case, duty %s, fears %d, %s%n", innocent.name, innocent.distTo(box.x, box.z), innocent.duty == null ? "none" : innocent.duty.why, innocent.fearOf, innocent.lastOutcome);
        if (!given("the clerk should be in the shop", loose(clerk) && shop.inside(clerk.x, clerk.z)) || !given("the customer should be next to the case", loose(innocent) && innocent.distTo(box.x, box.z) < 3.5)) return;
        wit(clerk, "clerk"); wit(innocent, "customer");
        // everybody's back to it, the other two on shift and whoever's going past the window as well. One pair of eyes and she's been seen, fair and square
        // camera first, that takes twenty frames and they'd all have turned round again by the time it breaks
        CityChecksReel.film("innocent", AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, List.of(clerk, innocent), List.of());
        var eyes = new ArrayList<Npc>(g.ai.witnesses(killer)); for (Npc n : List.of(clerk, innocent)) if (!eyes.contains(n)) eyes.add(n);
        for (int i = 0; i < 45; i++) { if (i < 25) for (Npc n : g.ai.witnesses(killer)) if (!eyes.contains(n)) eyes.add(n); for (Npc n : eyes) look(n, 2 * n.x - killer.x, 2 * n.z - killer.z); t.frames(1); }
        for (Npc n : g.ai.witnesses(killer)) System.out.printf(Locale.ROOT, "    (eyes) %s can still see her, %.1f m off, %s%n", n.name, n.distTo(killer), n.lastOutcome);
        System.out.println("    (eyes) turned round: " + eyes.stream().map(n -> n.name + " #" + n.id).toList());
        if (!given("nobody should have eyes on her", g.ai.witnesses(killer).isEmpty())) return;
        begin(box.x, box.z); broken = true;
        for (int i = 0; i < 10; i++) g.wreckage.strike(box, i, box.x + o[0] * .25f + (i % 5 - 2) * .4f * Math.abs(o[1]), box.floor + 1.02f, box.z + o[1] * .25f + (i % 5 - 2) * .4f * Math.abs(o[0]), 30, -o[0], -.4f, -o[1], ItemDef.DamageType.BLUNT, killer);
        brokeAt = g.time; t.reel.mark("smash"); g.teleport(killer, s.x + 90, y(), s.z + 70); long her = killer.id, him = innocent.id;
        play(20, 40); Memory call = null; for (Memory m : clerk.memories) if (m.kind.equals("VANDALISM") && m.witnessed()) call = m;
        var in = c.enforcement.incidents.values().stream().filter(k -> k.kind.equals("VANDALISM") && k.truth() == her).reduce((a, b) -> b).orElse(null);
        for (Npc n : g.npcs) for (Memory m : n.memories) if (m.kind.equals("VANDALISM") && m.subject == her) System.out.printf("    (named) %s #%d has her name for it: %s, %s%n", n.name, n.id, m.source, m.detail);
        if (in != null && in.links.get(her) != null) System.out.println("    (named) on file from " + in.links.get(her).sources.keySet());
        t.need("the clerk knows it's been smashed", call != null); t.need("and not by whom", call != null && call.subject == 0); t.need("and rang it in", call != null && call.reported);
        t.need("the police have a crime on file", in != null && in.pursuit != dark.law.Enforcement.Pursuit.UNDETECTED);
        // the shop's camera may have her. A person can't
        for (long who : new long[]{him, her}) { String name = who == him ? "the customer" : "whoever did it"; var l = in == null ? null : in.links.get(who); boolean lens = who == her && l != null && l.sources.keySet().stream().allMatch(k -> k.startsWith("camera:"));
            t.need(name + ": nobody's named them" + (lens ? " but the camera" : ", not wanted, no case"), lens || l == null && !g.law.wantedAnywhere(who) && c.law.casesAgainst(who).isEmpty()); }
        t.need("he isn't in cuffs either", innocent.restraint == 0 && !g.law.inCustody(innocent));
        g.wreckage.restore(box); broken = false; brokeAt = -1; verdict(false);
    }

    /** The other half of it: one customer who's looking right at her. Her name comes up, and it comes from him. */
    static void crimeEyewitness() {
        Site s = stage("one pair of eyes on it", 11, "Sunny"); if (s == null) return;
        var box = dark.world.CityFixtures.FURNITURE.get("jeweler/Jewelry case"); if (!t.need("a case to smash", box != null)) return;
        float[] o = box.front(); var shop = dark.world.DevCity.place("jeweler"); t.at(box.x + o[0] * 4, box.floor, box.z + o[1] * 4, 0); noPolice(shop);
        killer = resident(Temperament.UNYIELDING, "stern", box.x + o[0], box.z + o[1], box.x + o[0], box.z + o[1]);
        float[] p = indoors(box, box.x + o[0] * 2.8f + o[1] * 1.5f, box.z + o[1] * 2.8f - o[0] * 1.5f); Npc saw = customer(resident(Temperament.COMPOSED, "calm", p[0], p[1], p[0], p[1]));
        t.run(1); wit(saw, "eyewitness");
        for (Npc n : new ArrayList<>(g.ai.witnesses(killer))) if (n != saw) look(n, 2 * n.x - killer.x, 2 * n.z - killer.z);
        look(saw, killer.x, killer.z); var eyes = g.ai.witnesses(killer); System.out.println("    (eyes) on her: " + eyes.stream().map(n -> n.name + " #" + n.id).toList());
        if (!given("he's the only one looking at her", loose(saw) && eyes.size() == 1 && eyes.contains(saw))) return;
        begin(box.x, box.z); wits.getFirst().sawKiller = g.time; broken = true; for (int i = 0; i < 10; i++) smash(box, i); brokeAt = g.time;
        long her = killer.id; g.teleport(killer, s.x + 90, y(), s.z + 70); play(20, 70);
        var others = new ArrayList<String>(); boolean his = false;
        for (Npc n : g.npcs) for (Memory m : n.memories) if (m.kind.equals("VANDALISM") && m.subject == her) { System.out.printf("    (named) %s #%d: %s, first seen by #%d, reported %b%n", n.name, n.id, m.source, m.witness, m.reported); if (n == saw) his |= m.witnessed(); else if (m.witnessed() || m.witness != saw.id) others.add(n.name); }
        var in = theSmash(); var link = in == null ? null : in.links.get(her); System.out.println("    (named) on file from " + (link == null ? "nobody" : link.sources.keySet()) + ", he's #" + saw.id);
        t.need("he knows it was her", his); t.need("her name's on file", link != null); t.need("nobody else came up with it themselves " + others, others.isEmpty());
        // the shop's own camera is allowed to have seen her. Another person isn't
        t.need("and of all the people it's his word", link != null && link.sources.keySet().stream().filter(k -> !k.startsWith("camera:")).toList().equals(List.of("witness:" + saw.id)));
        // he rang it in. He doesn't get stopped like whoever was stood in the glass, and he doesn't go blank on the officer
        var blank = wits.getFirst().log.stream().filter(l -> l.contains("I don't know") || l.contains("I was just stood here") || l.contains("I was shopping") || l.contains("I didn't see anything")).toList();
        t.need("he never says he doesn't know " + blank, blank.isEmpty()); t.need("and nobody stops him as if he'd done it (" + asked(saw) + ")", in != null && asked(saw) == 0);
        t.need("he isn't a suspect himself", in == null || in.links.get(saw.id) == null);
        g.wreckage.restore(box); broken = false; brokeAt = -1; verdict(false);
    }

    /** With a policeman two and a half metres away. He's looking; he's got his back to it; he's got his back to it and she's gone, and there's a customer stood in the glass. */
    static void crimeShopCop() { for (String how : new String[]{"saw", "heard", "innocent"}) shopCop(how); }   // one that doesn't start is one missing, not three
    private static void shopCop(String how) {
        {
            boolean saw = how.equals("saw"), gone = how.equals("innocent");
            Site s = stage(saw ? "the case gets smashed in front of a policeman" : gone ? "a customer in the glass and a policeman who only heard it" : "the case gets smashed behind a policeman's back", 11, "Sunny"); if (s == null) return;
            var box = dark.world.CityFixtures.FURNITURE.get("jeweler/Jewelry case"); if (!t.need("a case to smash", box != null)) return;
            float[] o = box.front(); var shop = dark.world.DevCity.place("jeweler"); t.at(box.x + o[0] * 5, box.floor, box.z + o[1] * 5, 0); noPolice(shop);
            killer = resident(Temperament.COMPOSED, "calm", box.x + o[0], box.z + o[1], box.x + o[0], box.z + o[1]);
            float[] a = indoors(box, box.x + o[0] * 2.6f + o[1] * 1.6f, box.z + o[1] * 2.6f - o[0] * 1.6f), b = gone ? indoors(box, box.x + o[0] * 1.6f - o[1] * 1.1f, box.z + o[1] * 1.6f + o[0] * 1.1f) : indoors(box, box.x + o[0] * 3.9f - o[1] * 2.2f, box.z + o[1] * 3.9f + o[0] * 2.2f);
            // one of the town's own patrol, not one made for the day: the police only ever send their own
            Npc cop = null; for (String key : c.enforcement.rosters.getOrDefault("patrol", List.of())) if (cop == null && dark.ai.Residents.IDS.get(key) instanceof Long id && g.actor(id) instanceof Npc q && q.alive && !q.asleep() && q.fightTarget == 0 && q.restraint == 0 && !c.enforcement.assigned.containsKey(q.id) && q.routine != null && q.routine.onShift(g.state.hourOfDay())) cop = q;
            if (!given("a patrol officer on shift with nothing on", cop != null)) return;
            if (!cop.loaded) g.ai.reload(cop); g.teleport(cop, a[0], box.floor, a[1]); cop.hunt = null; Npc officer = cop;
            Npc mate = customer(resident(Temperament.COMPOSED, "calm", b[0], b[1], b[0], b[1])); wit(mate, "customer"); long found0 = g.state.eventsTotal;
            cop.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, a[0], a[1], Float.NaN, false, g.time + 8, "having a look round the shop"); t.run(1);
            Npc stood = gone ? mate : killer; long her = killer.id;
            // camera first: setting it up takes twenty frames, and that was long enough for everybody to turn round again
            CityChecksReel.film("shopcop-" + how, AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, List.of(cop), List.of(stood));
            var eyes = new ArrayList<Npc>(g.ai.witnesses(killer)); for (Npc n : List.of(cop, mate)) if (!eyes.contains(n)) eyes.add(n);
            // whoever the camera nudged goes back where they were put
            if (gone) { g.teleport(mate, b[0], box.floor, b[1]); g.teleport(cop, a[0], box.floor, a[1]); }
            // stood like that for half a second: what they saw before they turned round counts for a moment longer
            for (int i = 0; i < 45; i++) {
                // somebody walks in while they're being held like that: same for them
                if (i < 25) for (Npc n : g.ai.witnesses(killer)) if (!eyes.contains(n)) eyes.add(n);
                for (Npc n : eyes) if (saw && n == cop) look(n, killer.x, killer.z); else look(n, 2 * n.x - killer.x, 2 * n.z - killer.z);
                if (cop.duty != null) { cop.duty.faceYaw = cop.yaw; cop.duty.until = g.time + 2; } t.frames(1);
            }
            var on = g.ai.witnesses(killer); System.out.printf(Locale.ROOT, "    (eyes) %s is %.1f m from her, %s, duty %s, goal %s, clear line %b, sees her %b%n", cop.name, cop.distTo(killer), shop.inside(cop.x, cop.z) ? "inside" : "NOT inside", cop.duty == null ? "none" : cop.duty.why, cop.goal, g.vox.sight(cop.x, cop.eyeY(), cop.z, killer.x, killer.chestY(), killer.z), g.ai.canSee(cop, killer));
            for (Npc n : g.ai.witnesses(killer)) if (!eyes.contains(n)) System.out.println("    (eyes) and " + n.name + " walked in on it");
            System.out.println("    (eyes) on her: " + on.stream().map(n -> n.name + " #" + n.id).toList());
            if (!given(saw ? "the policeman's the only one looking" : "nobody's looking", on.size() == (saw ? 1 : 0) && on.contains(cop) == saw) || !given("he's in there with her", cop.distTo(killer) < 5 && shop.inside(cop.x, cop.z)) || !given("the customer's got nothing on", loose(mate)) || gone && !given("VOID otherwise: they're stood in it, " + String.format(Locale.ROOT, "%.1f m", Math.hypot(mate.x - box.x, mate.z - box.z)), Math.hypot(mate.x - box.x, mate.z - box.z) < 2.8)) return;
            begin(box.x, box.z); broken = true;
            cop.duty = null; cop.nextThink = 0;   // from here he's his own man
            for (int i = 0; i < 10; i++) smash(box, i); brokeAt = g.time; t.reel.mark("smash"); if (gone) g.teleport(killer, s.x + 90, y(), s.z + 70);
            double said = -1, turned = -1, held = -1, ask = -1, sent = -1; String was = ""; boolean looked = false; String words = ""; double nextLine = 0;
            for (int i = 0; i < 60 * 45; i++) {
                watch(1); double now = g.time - brokeAt; var in = theSmash();
                if (now < 5 && (now >= nextLine || cop.speech != null && !cop.speech.equals(words))) { nextLine = Math.max(nextLine, now + .5); words = cop.speech == null ? "" : cop.speech; System.out.printf(Locale.ROOT, "    (first) %.2f %s, %s, %.1f m from %s, sees them %b, %s%n", now, cop.goal, cop.duty == null ? "no duty" : cop.duty.why, cop.distTo(stood), stood.name, g.ai.canSee(cop, stood), words.isEmpty() ? "quiet" : '"' + words + '"'); }
                if (said < 0 && cop.speech != null) { said = now; System.out.printf(Locale.ROOT, "    (cop) %.2f \"%s\"%n", now, cop.speech); }
                if (turned < 0 && inView(cop, box.x, box.floor + .5f, box.z, 12)) turned = now;
                if (held < 0 && (stood.restraint != 0 || c.arrests.escorts.containsKey(stood.id) || g.law.inCustody(stood))) { held = now; t.reel.mark("in cuffs"); }
                if (!looked && in != null && c.enforcement.perimeters.stream().anyMatch(pm -> pm.incident == in.id && !pm.units.isEmpty())) { looked = true; System.out.printf(Locale.ROOT, "    (cop) %.2f police are at it: %s is %.1f m from it, duty %s, goal %s%n", now, stood.name, Math.hypot(stood.x - in.x, stood.z - in.z), stood.duty == null ? "none" : stood.duty.why, stood.goal); }
                if (ask < 0 && i % 6 == 0 && asked(stood) > 0) { ask = now; t.reel.mark("asked"); }
                if (ask < 0 && sent < 0 && stood.duty != null && asked(stood) > 0) { ask = now; t.reel.mark("asked"); }   // asked and sent off between two looks
                if (sent < 0 && held < 0 && ask < 0 && stood.duty != null && "clearing a police scene".equals(stood.duty.why)) sent = now;
                String at = cop.goal + (cop.duty == null ? "" : "/" + cop.duty.why) + ", " + stood.name + " " + stood.goal + (stood.duty == null ? "" : "/" + stood.duty.why); if (!at.equals(was)) { was = at; System.out.printf(Locale.ROOT, "    (cop) %.2f %s, %.1f m apart%n", now, at, cop.distTo(stood)); }
                if (i == 60 * 25) t.cut();
            }
            t.cut(); var in = theSmash(); var link = in == null ? null : in.links.get(stood.id); long times = asked(stood);
            System.out.printf(Locale.ROOT, "    (cop) spoke %.2f, facing it %.2f, cuffs %.2f, asked %.2f (%d times), sent off with the others %.2f, on file from %s%n", said, turned, held, ask, times, sent, link == null ? "nobody" : link.sources.keySet());
            for (var e : g.state.recent((int) Math.min(2000, g.state.eventsTotal - found0))) if (e.type().equals("SceneFound") || e.type().equals("SceneQuestioned")) System.out.printf("    (cop) %s: %s, %s%n", e.type(), g.nameOf(e.actor()), g.nameOf(e.subject()));
            // who knows what about it, and how they came by it
            if (in != null) for (Npc n : g.npcs) for (var k : n.memories) if (k.eventId == in.id && (k.subject != 0 || n == stood)) System.out.printf(Locale.ROOT, "    (knows) %s #%d: %s, %s, by %s, from #%d, sure %.2f, reported %b, \"%s\"%n", n.name, n.id, k.kind, k.source, k.subject == 0 ? "nobody" : g.nameOf(k.subject), k.witness, k.confidence, k.reported, k.detail);
            for (var e : g.state.recent((int) Math.min(2000, g.state.eventsTotal - found0))) if (e.type().equals("CrimeWitnessed")) System.out.printf("    (knows) saw it as it happened: %s, %s%n", g.nameOf(e.actor()), e.line());
            boolean own = g.state.recent((int) Math.min(2000, g.state.eventsTotal - found0)).stream().anyMatch(e -> e.type().equals("SceneQuestioned") && e.actor() == stood.id && e.subject() == officer.id);
            System.out.println("    (cop) the one in the shop is " + officer.name + ", asked them himself " + own + ", police on it at the end: " + g.npcs.stream().filter(q -> q.watch() && q.duty != null && in != null && q.duty.incident == in.id).map(q -> q.name + " (" + q.duty.why + ")").toList());
            t.need("not waved out before that", sent < 0);
            if (saw) { t.need("he says something within two seconds", said >= 0 && said < 2); t.need("and she's arrested for it", held >= 0); t.need("somebody else gets the broken glass", in != null && g.npcs.stream().anyMatch(q -> q != officer && q.watch() && q.duty != null && q.duty.incident == in.id)); t.need("on his own word", link != null && link.observed()); t.need("the customer isn't in cuffs", mate.restraint == 0 && !g.law.inCustody(mate) && (in == null || in.links.get(mate.id) == null)); }
            else { t.need("he turns round at the noise", turned >= 0 && turned < 3); t.need("it's the officer in the shop who asks", own); t.need(String.format(Locale.ROOT, "and asks within ten seconds (%.1f)", ask), ask >= 0 && ask < 10); t.need("whoever's stood in the wreckage is asked, once (" + times + ")", times == 1); var hers = in == null ? null : in.links.get(her);
                System.out.printf("    (cop) %s: cuffs %b, on file %b, bounty %b; the one who did it is on file from %s%n", stood.name, held >= 0, link != null, g.law.wantedAnywhere(stood.id), hers == null ? "nobody" : hers.sources.keySet());
                t.need("no cuffs, no name, not wanted", held < 0 && link == null && !g.law.wantedAnywhere(stood.id));
                // nobody saw her do it. The shop's camera is allowed to have
                t.need("and no person names her", hers == null || hers.sources.keySet().stream().allMatch(k -> k.startsWith("camera:"))); }
            g.wreckage.restore(box); broken = false; brokeAt = -1; g.reviewCam = null;
        }
    }

    /** Five of them come on it one way and another. */
    static void crimeCrowd() {
        Site s = stage("a body and a busy street", 13, "Sunny"); if (s == null || !body(s, false)) return;
        bystanders(s, 6); for (Wit w : wits) look(w.n, 2 * w.n.x - s.x, 2 * w.n.z - s.z);
        CityChecksReel.film("crowd", AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, List.of(victim), people()); begin(victim.x, victim.z);
        // one of them turns round
        look(wits.getFirst().n, victim.x, victim.z); t.reel.mark("the first one turns round"); play(20, 45); verdict(false);
    }
}
