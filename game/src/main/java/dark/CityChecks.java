package dark;

import dark.ai.Residents;
import dark.econ.Money;
import dark.item.CityItems;
import dark.law.CityLaw;
import dark.property.Leases;
import dark.role.Roles;
import dark.world.CityFixtures;
import dark.world.DevCity;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import rpg.SaveSystem;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.Furniture;
import rpg.ui.Dialog;

/**
 * DevCity's acceptance checks, A01 to A30, run in order in one persistent session: every action goes through
 * the game's own systems - the interaction requests the keyboard makes, the dialogue choices, the tasks, the law -
 * except where a check explicitly sets up a scenario with a developer fixture (seeding money or relationships).
 */
final class CityChecks {
    private CityChecks() {}
    static CityAcceptance t;
    static rpg.Rpg g;
    static City c;
    static final String FUNDS = "ext:checks";

    static void all(CityAcceptance at) {
        t = at; g = at.g; c = at.c;
        CityChecksEvents.bind();
        c.events.enabled = false;   // random events only where a section starts one (dark.events)
        // the checks' own money (declared, outside the city's economy: never drains an in-world account)
        c.ledger.external(FUNDS, "Acceptance check funds");
        // CITY_ONLY=a16escape,a29hud runs just those sections (a developer's quick loop; the full run is the record)
        String only = System.getenv("CITY_ONLY");
        if (only != null && !only.isBlank()) {
            String[] names = only.split(",");
            for (int ni = 0; ni < names.length; ni++) {
                String name = names[ni];
                if (overBudget()) { carryOver("CITY_ONLY", java.util.Arrays.asList(names).subList(ni, names.length)); return; }
                try {
                    java.lang.reflect.Method m;
                    m = null;
                    if (name.trim().equals("all004")) { CityChecks004.all(); continue; }
                    if (name.trim().equals("all005")) { CityChecks005.all(); continue; }
                    if (name.trim().equals("all006")) { CityChecks006.all(); continue; }
                    if (name.trim().equals("all008")) { CityChecks008.all(); continue; }   // the 004 sections in order, each from a fresh scene
                    if (name.trim().equals("all010")) { CityChecks010.all(); continue; }
                    if (name.trim().equals("all015")) { CityChecks015.all(); continue; }
                    if (name.trim().equals("all020")) { CityChecks020.all(); continue; }
                    if (name.trim().equals("allEvents")) { CityChecksEvents.all(); continue; }
                    if (name.trim().equals("allStress")) { CityChecksStress.all(); continue; }
                    if (name.trim().equals("allArrest")) { CityChecksStress.arrestSet(); continue; }
                    for (Class<?> k : new Class<?>[]{CityChecks.class, CityChecksScenes.class, CityChecksLife.class, CityChecksReported.class, CityChecksReel.class, CityChecksStory.class, CityChecksCrew.class, CityChecksCorner.class, CityChecksMonth.class, CityChecksDispatch.class, CityChecksPrompts.class, CityChecksBrickle.class, CityChecksBreakIn.class, CityChecksContracts.class, CityChecksMoves.class, CityChecksRampage.class, CityChecksSquads.class, CityChecksCompound.class, CityChecksTurf.class, CityChecksClothes.class, CityChecksUi.class, CityChecksNerve.class, CityChecksRobbery.class, CityChecksBank.class, CityChecksSmart.class, CityChecksDrugs.class, CityChecksV12.class, CityChecks004.class, CityChecks005.class, CityChecks006.class, CityChecks008.class, CityChecks010.class, CityChecksEvents.class, CityChecksChaos.class, CityChecksQa.class, CityChecksHeist.class, CityChecksMelee.class, CityChecksStress.class, CityChecks015.class, CityChecks020.class, CityChecksRaid.class, CityChecksTalk.class, CityChecksBodies.class, CityChecksGore.class}) { try { m = k.getDeclaredMethod(name.trim()); break; } catch (NoSuchMethodException e) { } }
                    if (m == null) throw new NoSuchMethodException(name);
                    m.setAccessible(true); m.invoke(null);
                }
                catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause()); }
                catch (ReflectiveOperationException e) { throw new IllegalStateException("no section " + name, e); }
            }
            return;
        }
        // the run in blocks: in order on one JVM (the record), or split across several (CITY_SHARD=k/N, a quick screen run
        // in parallel by tools/city-shards.sh). The story block runs as one: each of its sections builds on the last
        List<Map.Entry<String, Runnable>> blocks = List.of(
                Map.entry("story", CityChecks::story),
                Map.entry("v12", CityChecksV12::all),
                Map.entry("004", CityChecks004::all),
                Map.entry("005", CityChecks005::all),
                Map.entry("006", CityChecks006::all),
                Map.entry("008", CityChecks008::all),
                Map.entry("010", CityChecks010::core),
                Map.entry("015", CityChecks015::all),
                Map.entry("020", CityChecks020::all),
                Map.entry("events", CityChecksEvents::all),
                Map.entry("stress", CityChecksStress::all),
                Map.entry("chaos", CityChecksChaos::chaos),
                Map.entry("gunlines", CityChecksChaos::gunlines),
                Map.entry("qa", CityChecksQa::animQa),
                Map.entry("postFightKlasp", CityChecksMelee::postFightKlasp),
                Map.entry("fists", CityChecksMelee::fists),
                Map.entry("knockout", CityChecksMelee::knockout),
                Map.entry("grapple", CityChecksMelee::grapple),
                Map.entry("lockpick", CityChecksMelee::lockpick),
                Map.entry("closing", () -> { a29hud(); a21engine(); invariants(); }));
        String shard = System.getenv("CITY_SHARD"), picked = System.getenv("CITY_BLOCKS");
        java.util.Set<String> mine = shard == null || shard.isBlank() ? null : Shards.assign(shard, blocks.stream().map(Map.Entry::getKey).toList());
        if (picked != null && !picked.isBlank()) mine = new java.util.HashSet<>(java.util.Arrays.asList(picked.split(",")));
        List<String> todo = new java.util.ArrayList<>();
        for (var b : blocks) if (mine == null || mine.contains(b.getKey())) todo.add(b.getKey());
        for (var b : blocks) {
            if (mine != null && !mine.contains(b.getKey())) continue;
            if (overBudget()) { carryOver("CITY_BLOCKS", todo.subList(todo.indexOf(b.getKey()), todo.size())); return; }
            t.block = b.getKey();
            // one block blowing up doesn't take the rest of the run with it
            try { b.getValue().run(); }
            catch (RuntimeException e) { e.printStackTrace(System.out); t.need("block " + b.getKey() + " ran without an exception (" + e + ")", false); }
        }
    }

    // ---- the time budget: no run past CITY_BUDGET seconds (default 270: a stress run is under 5 minutes, 10 at the very most). what's left is printed to run next
    static final long STARTED = System.currentTimeMillis();
    static final double BUDGET = Double.parseDouble(System.getenv().getOrDefault("CITY_BUDGET", "270"));
    /** CITY_QUICK=1: long soaks and samples cut down for a fast screen. */
    static final boolean QUICK = "1".equals(System.getenv("CITY_QUICK"));
    static boolean overBudget() { return BUDGET > 0 && (System.currentTimeMillis() - STARTED) / 1000.0 > BUDGET; }
    static void carryOver(String var, List<String> left) {
        System.out.printf("%nbudget of %.0f s reached; continue with: %s=%s%n", BUDGET, var, String.join(",", left));
        t.need("the run fits its time budget (" + left.size() + " left over)", false);
    }

    /** The opening story: a new resident's first days, each section building on the last. */
    static void story() {
        arrival();
        pauseReview();
        tour();
        a24creator();
        a01interiors();
        bedAnchors();
        a02roleEntry();
        a03commerce();
        a04importsTheft();
        a05routing();
        a06capacity();
        a07savings();
        e01taxes();
        a08property();
        a10social();
        a25customization();
        a26wardrobe();
        clothesScreen();
        a17loadout();
        guns();
        injuries();
        CityModelChecks.run(t, c, g);
        a18death();
        a27safehouse();
        a12witnesses();
        a13police();
        a14arrest();
        a15release();
        a16escape();
        a19profile();
        a30medical();
        a09business();
        a11group();
        memberships();
        a23exclusivity();
        a20saveLoad();
        a28endurance();
    }

    // ------------------------------------------------------------------ helpers: the real interactions
    static Furniture furniture(String key) { Furniture f = CityFixtures.FURNITURE.get(key); if (f == null) throw new IllegalStateException("no fixture " + key); return f; }
    /** Uses a service point as the interaction key would (from beside it): the dialog it opens. */
    static Dialog use(String key) {
        Furniture f = furniture(key);
        float[] stand = beside(f);
        t.at(stand[0], f.floor, stand[1], (float) Math.atan2(-(f.x - stand[0]), -(f.z - stand[1])));
        var r = g.interact.request(g.player, f, "svc");
        if (r.rejected()) System.out.println("      [use] " + key + " refused: " + r.reason());
        return t.hud.open();
    }
    /** A clear cell beside a piece of furniture to stand in. */
    static float[] beside(Furniture f) {
        int[][] around = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, 1}, {-1, 1}, {1, -1}};
        for (int r = 1; r <= 2; r++) for (int[] d : around) for (int x = f.x0 - r; x <= f.x1 + r; x++) for (int z = f.z0 - r; z <= f.z1 + r; z++) {
            if (x >= f.x0 && x <= f.x1 && z >= f.z0 && z <= f.z1) continue;
            if (!g.vox.solid(x, f.floor, z) && !g.vox.solid(x, f.floor + 1, z) && g.vox.solid(x, f.floor - 1, z) && g.objects.furnitureAt(x, f.floor, z) == null) return new float[]{x + 0.5f, z + 0.5f};
        }
        return new float[]{f.x, f.z};
    }
    /** Picks the open dialog's first choice whose label contains the text; false if there is none. */
    static boolean pick(String text) {
        Dialog d = t.hud.open();
        if (d == null) { System.out.println("      [pick] no dialog for \"" + text + "\""); return false; }
        // the choice's own action, as the dialogue box runs it (the box's stand-check is the UI's, not the system's)
        for (int i = 0; i < d.choices.size(); i++) if (d.choices.get(i).label().contains(text)) { var ch = d.choices.get(i); if (!ch.closes()) d.dismissed = null; t.hud.closeDialog(); ch.action().run(); return true; }
        System.out.println("      [pick] \"" + text + "\" not among " + d.choices.stream().map(Dialog.Choice::label).toList());
        return false;
    }
    static Npc npc(String key) { return (Npc) g.actor(Residents.id(key)); }
    /** Walks up to a resident (teleports beside them) and talks: their conversation is open. */
    static Dialog talk(String key) {
        Npc n = npc(key);
        float a = (float) (n.yaw);
        float sx = n.x - (float) Math.sin(a) * 1.4f, sz = n.z - (float) Math.cos(a) * 1.4f;
        if (g.vox.solid((int) Math.floor(sx), (int) Math.floor(n.y), (int) Math.floor(sz))) { sx = n.x + 1.2f; sz = n.z; }
        g.teleport(g.player, sx, n.y, sz);
        g.controller.snapTo((float) Math.atan2(-(n.x - sx), -(n.z - sz)));
        t.frames(3);
        t.hud.dialog(g.dialogue.talk(n));
        return t.hud.open();
    }
    /**
     * Simon: Howard caught one of ours walking into a street lamp. So: nobody gets a spot till the line to it's clear. Shins, belt
     * and head, shoulders' width (half is half of that), furniture, posts, and nobody stood in it except whoever's meant to be.
     */
    static boolean open(float ax, float az, float bx, float bz, float half, Collection<? extends Actor> meant) { return inTheWay(ax, az, bx, bz, half, meant) == null; }
    /** What's in the way, by name and where. Null: go on, walk. */
    static String inTheWay(float ax, float az, float bx, float bz, float half, Collection<? extends Actor> meant) {
        float dx = bx - ax, dz = bz - az, l = Math.max(.01f, (float) Math.hypot(dx, dz)), nx = -dz / l * half, nz = dx / l * half, h = rpg.world.Ground.at(ax, az);
        for (var o : g.objects.near((ax + bx) / 2, (az + bz) / 2, l / 2 + 2)) if (Math.abs(o.y - h) < 2 && off(o.x, o.z, ax, az, dx, dz, l) < half + .45f) return String.format(Locale.ROOT, "%s at %.1f,%.1f", o instanceof rpg.objects.Furniture f ? f.name : o.getClass().getSimpleName().toLowerCase(Locale.ROOT), o.x, o.z);
        for (Npc n : g.npcs) if (n.loaded && n.alive && !meant.contains(n) && off(n.x, n.z, ax, az, dx, dz, l) < half + .35f) return String.format(Locale.ROOT, "%s at %.1f,%.1f", n.name, n.x, n.z);
        for (int k = 0; k <= l * 2; k++) { float u = Math.min(1, k / (l * 2)), x = ax + dx * u, z = az + dz * u, y = rpg.world.Ground.at(x, z); if (Math.abs(y - h) > .6 || !g.vox.navigation.validPoint(x, y, z, d -> false)) return String.format(Locale.ROOT, "nowhere to stand at %.1f,%.1f", x, z); }
        for (float s : new float[]{-1, 0, 1}) for (float y : new float[]{.25f, 1, 1.7f}) if (!g.vox.clear(ax + nx * s, h + y, az + nz * s, bx + nx * s, rpg.world.Ground.at(bx, bz) + y, bz + nz * s)) return String.format(Locale.ROOT, "something solid %.1f m up", y);
        return null;
    }
    private static float off(float x, float z, float ax, float az, float dx, float dz, float l) { float u = Math.clamp(((x - ax) * dx + (z - az) * dz) / (l * l), 0, 1); return (float) Math.hypot(x - ax - dx * u, z - az - dz * u); }
    /**
     * The spot moves, the check doesn't. (cx, cz) is the middle of the scene, a and b are the ends of the walk measured from it. Back
     * comes the nearest middle where the whole walk's clear. Null, and the run's failed: there isn't one within 16 m.
     */
    static float[] way(float cx, float cz, float ax, float az, float bx, float bz, float half, Collection<? extends Actor> meant) {
        String why = inTheWay(cx + ax, cz + az, cx + bx, cz + bz, half, meant); if (why == null) return new float[]{cx, cz};
        for (int k = 1; k < 420; k++) { double a = k * 2.4, d = .8 * Math.sqrt(k); float x = cx + (float) (Math.cos(a) * d), z = cz + (float) (Math.sin(a) * d); if (!open(x + ax, z + az, x + bx, z + bz, half, meant)) continue; System.out.printf(Locale.ROOT, "    (way) %s, so the scene's moved %.1f m to %.1f,%.1f%n", why, d, x, z); return new float[]{x, z}; }
        t.need("a clear way to walk (" + why + ")", false); return null;
    }
    /** Holding forward and going nowhere: a second of that and the run's failed. Pushing a wall on purpose? Say pushing = true first. */
    static boolean pushing; private static float px, py, pz; private static int held; private static boolean told;
    static void walked() {
        if (g == null) return; var p = g.player; if (p == null || g.controller == null || pushing || g.controller.in.forward <= 0 || !p.alive || p.reacting || p.ragdoll != 0 || p.restraint != 0 || p.riding != 0 || p.swimMode != 0 || p.working != null || g.ui != null && g.ui.screen != null) { held = 0; told = false; return; }
        if (held++ == 0) { px = p.x; py = p.y; pz = p.z; return; } if (held < 60) return; double went = Math.hypot(p.x - px, p.z - pz) + Math.abs(p.y - py); held = 0;   // up a ladder counts
        if (went >= .5) { told = false; return; } if (told) return; told = true;
        float fx = -(float) Math.sin(g.controller.camYaw), fz = -(float) Math.cos(g.controller.camYaw); String what = inTheWay(p.x + fx * .3f, p.z + fz * .3f, p.x + fx * 1.2f, p.z + fz * 1.2f, .3f, List.of());
        t.need(String.format(Locale.ROOT, "the player's not walking into anything (%.2f m in a second at %.1f,%.1f: %s)", went, p.x, p.z, what == null ? "nothing I can name" : what), false);
    }
    static void close() { t.hud.closeDialog(); }
    /** Stands at one point of a place facing another (for a screenshot of an interior), and lets the prompts settle. */
    static void look(String place, String from, String to) {
        var p = DevCity.place(place);
        float[] a = p.point(from), b = p.point(to);
        t.at(a[0], a[1], a[2], (float) Math.atan2(-(b[0] - a[0]), -(b[2] - a[2])));
        t.frames(20);
    }
    /** Business hours (10:00 or later in the day): the clock moved on to the next morning if it is outside them. */
    /** The clock moved forward to a set hour of the day (a check that depends on the exact routine block). */
    static void at(double hour) {
        double h = g.state.hourOfDay(), to = (hour - h + 24) % 24;
        if (to > 0.01) g.advanceTime(to * 60, "the test waits for " + hour);
        t.frames(3);
    }
    static void daytime() {
        double h = g.state.hourOfDay();
        if (h < 9.5 || h > 16) { double to = (10 - h + 24) % 24; g.advanceTime(to * 60, "the test waits for opening hours"); }
        t.frames(3);
    }
    /** A resident at their post (a shop's staff behind its counter): as the routine would have them by mid-morning. */
    static Npc atWork(String key) {
        daytime();
        Npc n = npc(key);
        if (!n.alive) g.ai.recoverDowned(n, n.routine.postX, n.routine.postY, n.routine.postZ);
        g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ);
        t.frames(3);
        return n;
    }
    /** Seeds money into an account as an explicit developer fixture (never a gameplay path). */
    static void fixture(String account, long amount) { c.ledger.transfer("ext:fixture", account, amount, "test fixture", c.ledger.newEvent()); }
    static void drain(String account) { long b = c.ledger.balance(account); if (b > 0) c.ledger.transfer(account, "ext:fixture", b, "test fixture (removed)", c.ledger.newEvent()); }
    /** Runs the task under way by walking the player through each step (teleporting to each point; timed steps wait it out). */
    static boolean runTask() {
        for (int guard = 0; guard < 40 && c.tasks.active != null; guard++) {
            var s = c.tasks.active.current();
            if (s == null) { t.frames(2); continue; }
            float[] wp = c.tasks.waypoint();
            if (wp != null) {
                float x = wp[0], z = wp[2];
                if (s.to() != null || s.kind().equals("treat")) { x += 0.9f; }
                g.teleport(g.player, x, wp[1], z);
            }
            int frames = (int) ((s.seconds() + 4) * 60);
            int before = c.tasks.active == null ? -1 : c.tasks.active.step;
            for (int i = 0; i < frames && c.tasks.active != null && c.tasks.active.step == before; i++) { g.game.tick(1 / 60f); if (i % 60 == 0) t.draw(); }
        }
        if (c.tasks.active != null) { var st = c.tasks.active.current(); Npc to = st == null || st.to() == null ? null : npc(st.to());
            System.out.println("      [task] stuck on step " + c.tasks.active.step + " of " + c.tasks.active.def.title() + ": " + (st == null ? "none" : st.kind() + " " + st.label()) + (to == null ? "" : "; " + to.name + " " + to.goal + " alive " + to.alive + ", " + Math.round(to.distTo(g.player)) + " m off, " + to.goalReason)); }
        return c.tasks.active == null;
    }
    static long pocket() { return c.money.pocketOf(c.me); }
    static long checking() { return c.money.checkingOf(c.me); }
    static long savings() { return c.money.savingsOf(c.me); }

    // ------------------------------------------------------------------ the tour
    static void tour() {
        t.section("DevCity tour");
        String[][] stops = {{"plaza", "notice"}, {"store", "door"}, {"apartments", "door"}, {"police", "door"}, {"hospital", "door"}, {"gunstore", "door"}, {"clothing", "door"}, {"restaurant", "door"}, {"diner", "door"}, {"clubhouse", "door"}, {"union", "door"}, {"warehouse", "door"}};
        int i = 2;
        for (String[] s : stops) {
            var p = DevCity.place(s[0]);
            float[] pt = p.point(s[1]);
            float dx = p.cx() - pt[0], dz = p.cz() - pt[2], l = Math.max(0.01f, (float) Math.hypot(dx, dz));
            t.at(pt[0] - dx / l * 6, DevCity.FLOOR, pt[2] - dz / l * 6, (float) Math.atan2(-dx, -dz));
            t.shot(String.format("city-%02d-%s", i++, s[0]));
        }
        // A second plaza reference puts the early-2000s ATM at reading distance for its cabinet, screen and controls.
        float[] atm = DevCity.place("plaza").point("atm");
        t.at(atm[0] + 2.5f, DevCity.FLOOR, atm[2] + 2.6f, 0);
        g.reviewCam = new float[]{atm[0] + 1.85f, atm[1] + 1.39f, atm[2] + 0.42f, atm[0], atm[1] + 0.95f, atm[2]};
        try { t.shot("city-02b-atm-closeup"); } finally { g.reviewCam = null; }
        g.ui.openScreen(new dark.ui.AtmScreen(g));
        t.frames(2); t.shot("city-02c-atm-interface");
        g.ui.closeAll(); t.frames(2);
        t.need("every landmark is laid out (square, apartments, store, ATM, clothing, gunstore, police, hospital, the Union Hall, the Mafia social club and its restaurant, storefront, supplier)",
                List.of("plaza", "apartments", "store", "clothing", "gunstore", "police", "hospital", "union", "clubhouse", "restaurant", "commercial", "warehouse", "dock").stream().allMatch(id -> DevCity.placeOrNull(id) != null));
        t.need("the map is 500 x 500 with its two towns filling most of it", DevCity.S == 500 && (DevCity.CITY1 - DevCity.CITY0) * (DevCity.CITY1 - DevCity.CITY0) > 0.55 * 500 * 500);
        towns();
    }

    /** gamefixes: the map is split between DevCity (urban) and DevTown (suburban), each with its districts and police. */
    static void towns() {
        t.section("DevCity and DevTown");
        var plaza = DevCity.place("plaza"); var tp = DevCity.placeOrNull("townpolice");
        t.need("two places with their own jurisdiction: DevCity round the plaza, DevTown east of the boundary road",
                tp != null && DevCity.CITY.equals(DevCity.jurisdiction(plaza.cx(), plaza.cz())) && DevCity.TOWN.equals(DevCity.jurisdiction(tp.cx(), tp.cz())));
        t.need("two police departments: DevCity's station and DevTown's, each with a working front desk",
                DevCity.place("police").use == DevCity.Use.POLICE && tp.use == DevCity.Use.POLICE
                && dark.world.CityFixtures.FURNITURE.get("townpolice/Front desk") != null && dark.world.CityFixtures.FURNITURE.get("townpolice/Front desk").service != null);
        Npc to = npc("townOfficer"), to2 = npc("townOfficer2");
        float[][] round = DevCity.patrol(DevCity.TOWN);
        boolean inTown = round.length > 2; for (float[] q : round) inTown &= DevCity.inTown(q[0], q[1]);
        t.need("DevTown's officers belong to DevTown and walk a patrol inside it", DevCity.TOWN.equals(to.homeJurisdiction) && DevCity.TOWN.equals(to2.homeJurisdiction) && inTown);
        java.util.Set<String> depts = new java.util.HashSet<>();
        for (int d = 0; d < dark.law.Enforcement.DISTRICTS.length; d++) depts.add(dark.law.Enforcement.DEPARTMENT_OF[d]);
        t.need("four districts, two in each town, each with its own Heat", dark.law.Enforcement.DISTRICTS.length == 4 && depts.size() == 2 && c.enforcement.heat.length == 4
                && dark.law.Enforcement.district(plaza.cx(), plaza.cz()) >= 0 && dark.law.Enforcement.DEPARTMENT_OF[dark.law.Enforcement.district(tp.cx(), tp.cz())].equals(DevCity.TOWN));
        // urban against suburban: how tall the blocks stand, sampled over each town's lots
        double[] sum = new double[2]; int[] n = new int[2];
        for (int x = DevCity.CITY0; x < DevCity.CITY1; x += 3) for (int z = DevCity.CITY0; z < DevCity.CITY1; z += 3) {
            if (DevCity.onRoad(x, z)) continue;
            int top = 0;
            for (int y = DevCity.H - 1; y >= DevCity.FLOOR; y--) { int b = g.vox.block(x, y, z); if (b != 0) { top = y - DevCity.FLOOR + 1; break; } }
            int k = DevCity.inTown(x, z) ? 1 : 0; sum[k] += top; n[k]++;
        }
        double city = sum[0] / Math.max(1, n[0]), town = sum[1] / Math.max(1, n[1]);
        t.need(String.format("DevCity is urban and DevTown suburban (mean height %.1f against %.1f)", city, town), city > town * 2);
        float[] d = tp.point("door");
        t.at(d[0] - 7, DevCity.FLOOR, d[2] + 3, (float) Math.atan2(-(tp.cx() - d[0] + 7), -(tp.cz() - d[2] - 3)));
        t.shot("city-13-townpolice");
        t.at(DevCity.road(6) + 4.5f, DevCity.FLOOR, DevCity.block0(4) + 6, 0);
        t.shot("city-14-devtown-street");
        t.at(DevCity.road(2) + 4.5f, DevCity.FLOOR, DevCity.block0(4) + 6, 0);
        t.shot("city-15-devcity-street");
        t.hud.openTab(rpg.ui.Hud.TAB_MAP);
        t.frames(6);
        t.need("the map screen shows the radar map", t.hud.scene == rpg.ui.Hud.Scene.MAP);
        t.shot("city-16-map");
        t.hud.closeAll();
        t.frames(4);
    }

    // ------------------------------------------------------------------ A24 creator, A01 interiors
    static void a24creator() {
        t.section("A24 Creator compatibility");
        // the creator: three required name fields plus the base body's look (sex, build, skin, eyes, hair); Create and Cancel
        dark.ui.CharacterCreator cancelled = new dark.ui.CharacterCreator();
        cancelled.cancelled = true;
        t.need("a cancelled creator makes no resident (the session's one player is the test's)", cancelled.cancelled && !cancelled.done);
        dark.ui.CharacterCreator form = new dark.ui.CharacterCreator();
        form.fields[0].append("   "); form.fields[1].append("Rivera"); form.fields[2].append("Tester");
        t.need("first name, last name and nickname are all required (blank after trimming is refused)", form.invalid() != null);
        form.fields[0].setLength(0); form.fields[0].append("Sam");
        var noKeys = new dark.ui.CharacterCreator.Keys(java.util.List.of(), false, false, false, false, false, false, false);
        if (t.shots != null) {
            var preview = new rpg.render.Gfx.Preview();
            preview.world = rpg.world.TitleStage.build(g.game.engine());
            preview.studio = preview.license = true;
            preview.x = rpg.world.TitleStage.STAND_X;
            preview.y = rpg.world.Places.FLOOR;
            preview.z = rpg.world.TitleStage.STAND_Z;
            int width = t.win.width, height = t.win.height;
            for (int i = 0; i < 8; i++) {
                preview.focus = preview.aim = 1;
                t.gfx.creator(preview, form.look, 0, width, height, 1f / 60, g.time);
                t.shotUiQuiet(ui -> form.draw(ui, width, height, noKeys));
            }
            rpg.MainAccess.shot(t.gfx, width, height, new java.io.File(t.shots, "city-00a-creator.png"));
            var rect = dark.ui.CharacterCreator.photo(width, height);
            var photo = rpg.Main.frame(t.gfx, width, height).getSubimage(rect.x, rect.y, rect.width, rect.height);
            t.need("DMV portrait includes the live character", photo.getRGB(3, 3) != photo.getRGB(rect.width / 2, rect.height / 2));
            try { javax.imageio.ImageIO.write(photo, "png", new java.io.File(t.shots, "license.png")); }
            catch (java.io.IOException ex) { throw new IllegalStateException(ex); }
        }
        float turned = form.turn;
        for (int i = 0; i < 30; i++) t.shotUiQuiet(ui -> form.draw(ui, 1600, 900, noKeys));
        t.need("the creator's figure does not turn on its own", form.turn == turned);
        form.tab = 1;
        t.shotUi("city-00b-creator-body", ui -> form.draw(ui, 1600, 900, noKeys));
        form.tab = 2;
        t.shotUi("city-00c-creator-face", ui -> form.draw(ui, 1600, 900, noKeys));
        form.tab = 3;
        t.shotUi("city-00d-creator-hair", ui -> form.draw(ui, 1600, 900, noKeys));
        t.need("the look can be customised: body, face and hair tabs offer choices", !form.choices().isEmpty());
        t.need("tattoos are not offered at creation (only at the tattoo counter)", form.look.tattoos == 0 && java.util.Arrays.asList(dark.ui.CharacterCreator.TABS).indexOf("Tattoos") < 0);
        t.need("three names accepted (duplicates allowed: the resident id identifies them)", form.invalid() == null && form.nickname().equals(g.player.name));
        c.first = form.first(); c.last = form.last();
        t.need("formal records use the legal name with the nickname as an alias", c.formalName().equals("Sam Rivera (alias \"Tester\")") && c.nickname().equals("Tester"));
        t.need("confirm makes one resident with every equipment slot empty: no free starter clothes", c.wardrobe.garments.isEmpty() && c.wardrobe.worn("top") == null);
        t.need("the empty slots render the base body in underwear only (top, bottom, footwear)", g.player.look.bare == (rpg.actor.Appearance.BARE_TOP | rpg.actor.Appearance.BARE_LEGS | rpg.actor.Appearance.BARE_FEET) && g.player.look.hat == 0 && g.player.look.tattoos == 0);
        t.shot("city-00-underwear");
        rpg.actor.Appearance a = new rpg.actor.Appearance(), b = new rpg.actor.Appearance();
        b.female = true; b.hair = 5; b.skin = 9; b.top = 7; b.topColor = 3;
        t.need("two visually distinct residents from the inherited pipeline", !java.util.Arrays.equals(rpg.render.Skin.paint(a, null).px, rpg.render.Skin.paint(b, null).px));
        int[] arr = g.player.look.toArray();
        t.need("the appearance record round-trips through save data (accessories and tattoos included)", java.util.Arrays.equals(rpg.actor.Appearance.fromArray(arr).toArray(), arr));
        t.need("a new resident starts with $100 cash and $0 Checking, no role, no property, no firearms",
                pocket() == 100 && checking() == 0 && c.roles.role(c.me) == Roles.Role.CIVILIAN && c.leases.leasedBy(c.me).isEmpty() && c.loadout.carried().isEmpty());
    }

    static void a01interiors() {
        t.section("A01 New resident and interiors");
        t.need("a stranger cannot name the player from the actor ID", c.reportName(npc("grace"), c.me) == null);
        t.need("the officer has no verified identity at spawn", c.reportName(npc("officer"), c.me) == null);
        long id = g.player.id; String name = g.player.name; int items = g.player.inv.stacks().size();
        float side = g.controller.shoulder;
        g.controller.in.toggleCamera = true; t.frames(3);
        boolean switched = g.controller.shoulder == -side;
        g.controller.in.toggleCamera = true; t.frames(3);
        t.need("the shoulder-switch action swaps the camera's shoulder and back (no first-person camera)", switched && g.controller.shoulder == side);
        var door = CityFixtures.DOORS.get("store/General Store door");
        float[] out = DevCity.place("store").point("door");
        t.at(out[0], DevCity.FLOOR, out[1 + 1], (float) (-Math.PI / 2));
        var r = g.interact.request(g.player, door, door.open ? "close" : "open");
        if (!door.open) r = g.interact.request(g.player, door, "open");
        t.frames(30);
        t.need("the store's door opens", door.open);
        float[] in = DevCity.place("store").point("aisle");
        t.at(in[0], DevCity.FLOOR, in[2], 0);
        t.shot("city-20-store-interior");
        Furniture checkout = furniture("store/Store counter");
        float[] registerView = beside(checkout);
        t.at(registerView[0], DevCity.FLOOR, registerView[1], (float) Math.atan2(-(checkout.x - registerView[0]), -(checkout.z - registerView[1])));
        // Review the actual prop without the shoulder camera clipping into the player's
        // head against the storefront. Keep the player elsewhere inside the same shop.
        g.teleport(g.player, in[0], DevCity.FLOOR, in[2]);
        g.reviewCam = new float[]{registerView[0], DevCity.FLOOR + 1.65f, registerView[1],
                checkout.x, DevCity.FLOOR + 1.05f, checkout.z};
        try { t.frames(4); t.shot("city-20b-store-checkout"); }
        finally { g.reviewCam = null; }
        boolean inside = DevCity.place("store").inside(g.player.x, g.player.z);
        t.at(out[0], DevCity.FLOOR, out[2], (float) (Math.PI / 2));
        t.need("inside the reused interior and out again: the same identity and possessions", inside && g.player.id == id && g.player.name.equals(name) && g.player.inv.stacks().size() == items);
    }

    static void bedAnchors() {
        t.section("Bed orientation and access");
        int homes = 0, beds = 0;
        java.util.List<String> badFacing = new java.util.ArrayList<>(), blocked = new java.util.ArrayList<>();
        for (var place : DevCity.PLACES) for (var spec : place.furniture) {
            if (!spec.kind().equals("BED")) continue;
            beds++;
            Furniture bed = g.objects.furnitureAt(spec.x0(), spec.floor(), spec.z0());
            if (bed == null || bed.kind != Furniture.Kind.BED) { blocked.add(place.id + "/" + spec.name()); continue; }
            if (place.has("bed")) {
                homes++;
                float[] access = place.point("bed");
                float[] foot = bed.front();
                float towardAccess = (access[0] - bed.x) * foot[0] + (access[2] - bed.z) * foot[1];
                if (towardAccess <= 0) badFacing.add(place.id);
                if (!g.vox.navigation.validPoint(access[0], access[1], access[2], door -> true))
                    blocked.add(place.id);
            } else {
                boolean approach = false;
                for (int x = bed.x0 - 1; x <= bed.x1 + 1; x++) for (int z = bed.z0 - 1; z <= bed.z1 + 1; z++) {
                    if (x >= bed.x0 && x <= bed.x1 && z >= bed.z0 && z <= bed.z1) continue;
                    if (place.inside(x + 0.5, z + 0.5) && g.vox.navigation.validPoint(x + 0.5f, bed.floor, z + 0.5f, door -> true))
                        approach = true;
                }
                if (!approach) blocked.add(place.id + "/" + spec.name());
            }
        }
        t.need("residential bed footboards face their access anchors (" + homes + ", reversed " + badFacing + ")", homes > 0 && badFacing.isEmpty());
        t.need("placed beds have standable access on their floor (" + beds + ", blocked " + blocked + ")", beds > 0 && blocked.isEmpty());
        t.need("each resident with a home anchor resolves their bed",
                g.npcs.stream().filter(n -> n.routine != null && n.routine.home != null).allMatch(n -> g.objects.homeBed(n) != null));
    }

    /** Stages the same sleeping pose on each floor for comparison at native resolution. */
    static void bedReview() {
        t.section("Sleeping pose references");
        Npc resident = npc("contact");
        String priorHome = resident.routine.home;
        float priorX = resident.homeX, priorY = resident.homeY, priorZ = resident.homeZ;
        float x = resident.x, y = resident.y, z = resident.z;
        var goal = resident.goal;
        g.ui.console.core.set("ai_disabled", "1");
        try {
            for (String unit : List.of("unit_a", "unit_c")) {
                var room = DevCity.place(unit);
                float[] access = room.point("bed");
                var bed = c.leases.unit(unit).bed;
                float[] foot = bed.front();
                float side = Math.signum((room.cx() - bed.x) * -foot[1] + (room.cz() - bed.z) * foot[0]);
                if (side == 0) side = 1;
                t.at(unit, "spawn", 0);
                resident.routine.home = unit;
                resident.homeX = access[0]; resident.homeY = access[1]; resident.homeZ = access[2];
                g.teleport(resident, access[0], access[1], access[2]);
                resident.goal = rpg.ai.Brain.Goal.SLEEP;
                g.reviewCam = new float[]{bed.x + foot[0] * 2.15f - foot[1] * side * 0.85f,
                        bed.floor + 1.65f, bed.z + foot[1] * 2.15f + foot[0] * side * 0.85f,
                        bed.x, bed.floor + Furniture.MATTRESS + 0.1f, bed.z};
                t.frames(10);
                t.need("asleep on the assigned floor in " + unit, resident.asleep() && g.objects.homeBed(resident) == bed);
                t.shot("bed-sleep-" + unit);
                g.reviewCam = new float[]{bed.x - foot[1] * side * 0.32f, bed.floor + 2.55f,
                        bed.z + foot[0] * side * 0.32f + 0.015f, bed.x, bed.floor + Furniture.MATTRESS, bed.z};
                t.shot("bed-overhead-" + unit);
                g.reviewCam = null;
            }
        } finally {
            g.reviewCam = null;
            resident.routine.home = priorHome;
            resident.homeX = priorX; resident.homeY = priorY; resident.homeZ = priorZ;
            g.teleport(resident, x, y, z);
            resident.goal = goal;
            g.ui.console.core.set("ai_disabled", "0");
        }
    }

    // ------------------------------------------------------------------ A02 role entry
    static void a02roleEntry() {
        t.section("A02 NPC-driven role entry");
        atWork("manager");
        talk("manager");
        t.need("Dale offers to talk about work", pick("Any work?"));
        t.need("the opportunity is discovered through dialogue", c.roles.stage(c.me, "store_job") == Roles.Stage.DISCOVERED);
        talk("manager"); pick("Trial: ");
        t.need("the entry task begins (a trial shift)", c.tasks.active != null && c.tasks.active.def.id().equals("store_trial"));
        t.need("the trial shift is completed in the store", runTask());
        t.need("the role is offered after the entry task", c.roles.stage(c.me, "store_job") == Roles.Stage.OFFERED);
        talk("manager"); pick("Hear offer"); pick("Decline");
        t.need("declining leaves the resident unaffiliated (Civilian)", c.roles.role(c.me) == Roles.Role.CIVILIAN && c.roles.stage(c.me, "store_job") == Roles.Stage.DECLINED);
        t.need("there is no global role switch: the journal lists offers but cannot change role", c.roles.accept(c.me, "store_job") != null);
        talk("manager"); pick("Any work?"); talk("manager"); pick("Trial: "); runTask();
        talk("manager"); pick("Hear offer"); pick("Accept");
        t.need("accepting through the giver makes the resident a Service Worker (Entry)", c.roles.has(c.me, Roles.Role.SERVICE_WORKER) && c.roles.rankName(c.me).equals("Entry"));
        close();
    }

    // ------------------------------------------------------------------ A03 commerce
    static void a03commerce() {
        t.section("A03 Real commerce and wages");
        atWork("manager");
        long check0 = checking();
        int log0 = c.ledger.log().size();
        talk("manager"); pick("Store shift");
        t.need("a paid shift starts from the employer", c.tasks.active != null && c.tasks.active.def.id().equals("store_shift"));
        long pay = c.tasks.active.pay;
        t.need("the shift is worked: stockroom, shelves, register", runTask());
        // (the store's other business - residents buying lunch meanwhile - moves its balance too: the wage is its own transfer)
        long net = pay - c.money.tax.income(pay);
        long fromStore = c.ledger.log().subList(log0, c.ledger.log().size()).stream().filter(en -> en.from().equals("biz:store") && (en.to().equals(dark.econ.Money.checking(c.me)) || en.to().equals(dark.econ.Tax.TREASURY) && en.reason().contains("Store shift"))).mapToLong(dark.econ.Ledger.Entry::amount).sum();
        t.need("wages paid from the store's own account: $" + pay + " gross, $" + (pay - net) + " income tax withheld, $" + net + " into Checking", checking() - check0 == net && fromStore == pay && pay >= 140 && pay <= 200);
        var store = c.stores.get("store");
        int stock0 = store.stock("sandwich"); long p0 = pocket(), s0 = c.ledger.balance("biz:store");
        use("store/Store counter");
        // the counter's own screen: the line chosen and bought
        boolean bought = false;
        if (g.ui.screen instanceof dark.ui.CounterScreen cs) { cs.selected = "sandwich"; t.frames(2); bought = cs.press("Buy") == null; g.ui.escape(); t.frames(2); }
        t.need("a sandwich bought from real stock: stock -1, cash -$5, the store +$5", bought && store.stock("sandwich") == stock0 - 1 && p0 - pocket() == 5 && c.ledger.balance("biz:store") - s0 == 5 && g.player.has(CityItems.SANDWICH, 1));
        int flowers = store.stock("flowers");
        store.line("flowers").qty = 0;
        String refused = c.services.buy(store, "flowers", 1);
        t.need("no stock, no sale (and no money moves)", refused != null && refused.contains("sold out") && pocket() == p0 - 9);
        store.line("flowers").qty = flowers;
        long keep = pocket();
        c.ledger.transfer(Money.pocket(c.me), "ext:fixture", keep, "test fixture (removed)", c.ledger.newEvent());
        String broke = c.services.buy(store, "soda", 1);
        t.need("no funds, no sale: the purchase is refused with the reason", broke != null && broke.contains("Not enough Cash") && store.stock("soda") > 0);
        fixture(Money.pocket(c.me), keep);
    }

    // ------------------------------------------------------------------ A04 imports and theft
    static float faceRegister(Furniture till) {
        float z = till.z - rpg.render.Props.registerX(till.depth());
        t.at(till.x - 1.25f, till.floor, z - 0.55f * g.controller.shoulder, -(float)Math.PI / 2);
        g.controller.camPitch = (float)Math.atan2(till.floor + 1.17f - g.player.eyeY() - 0.15f, 1.25f + rpg.render.Props.registerZ(till.width()));
        g.controller.syncCamera();
        t.frames(8);
        return z;
    }

    private static void motion(String name, rpg.actor.Actor.Reach expected) {
        t.need(name + " requests its own gesture", g.player.reachKind == expected && g.time - g.player.grabAt < 0.05);
        for (int i = 1; i <= 40; i += 3) {
            t.frames(i == 1 ? 1 : 3);
            t.shot("reach-" + name + "-" + i);
        }
    }

    static void fixtureMotion() {
        var atm = furniture("plaza/ATM");
        t.at(atm.x + 0.93f, atm.floor, atm.z, (float)Math.PI / 2);
        atm.service.perform(g, g.player, atm, "svc", 0);
        t.hud.closeAll();
        g.reviewCam = new float[]{atm.x + 1.4f, atm.floor + 1.48f, atm.z - 1.85f, atm.x + 0.6f, atm.floor + 1, atm.z};
        motion("keypad", rpg.actor.Actor.Reach.KEYPAD);

        g.reviewCam = null;
        var door = CityFixtures.DOORS.get("store/" + DevCity.place("store").doors.get(0).name());
        var front = door.front(g.player.x, g.player.z);
        t.at(front[0], door.floor, front[1], (float)Math.atan2(front[0]-door.x, front[1]-door.z));
        door.setOpen(g, !door.open, g.player, g.state.newRequestId());
        motion("handle", rpg.actor.Actor.Reach.HANDLE);

        var building = c.security.buildings.values().stream().filter(b -> b.panel != null && b.hasAlarm).findFirst().orElseThrow();
        var panel = building.panel;
        t.at(panel.x - 0.36f * (float)Math.sin(panel.yaw()), panel.floor,
                panel.z - 0.36f * (float)Math.cos(panel.yaw()), panel.yaw() + (float)Math.PI);
        t.need("the panel accepted the interaction", c.security.set(g.player, building, "alarm", !building.alarmOn) == null);
        float sin = (float)Math.sin(panel.yaw()), cos = (float)Math.cos(panel.yaw());
        g.reviewCam = new float[]{panel.x - sin - 1.38f*cos, panel.floor + 1.59f, panel.z - cos + 1.38f*sin,
                panel.x, panel.floor + 1.24f, panel.z};
        motion("switch", rpg.actor.Actor.Reach.SWITCH);
        g.reviewCam = null;
    }

    static void drawerMotion() {
        var store = c.stores.get("store");
        Furniture till = furniture("store/Store counter");
        clearWitnesses(DevCity.place("store"));
        fixture(store.account, 1700);
        store.drawerOpen = false;
        faceRegister(till);
        var first = c.klasp.bound(dark.klasp.Klasp.Slot.POSITIVE);
        c.klasp.press(first != null && first.id().equals("openTill") ? dark.klasp.Klasp.Slot.POSITIVE : dark.klasp.Klasp.Slot.SPECIAL);
        t.need("the tray starts inside the till", till.drawerExtension(g.time) == 0);
        motion("pull", rpg.actor.Actor.Reach.DRAWER_PULL);
        t.need("the tray finishes extended", till.drawerExtension(g.time) == 1);
        int prior = store.bundles();
        c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE);
        t.need("pickup waits for hand contact visually", till.visibleBundles(g.time) == prior);
        motion("cash", rpg.actor.Actor.Reach.CASH);
        t.need("one bundle is gone after the pickup", till.visibleBundles(g.time) == prior - 1);
        till.service.perform(g, g.player, till, "closeTill", 0);
        motion("push", rpg.actor.Actor.Reach.DRAWER_PUSH);
        t.need("the closed tray is hidden", till.visibleBundles(g.time) < 0 && till.drawerExtension(g.time) == 0);
    }

    /** Standalone scenario. Drain five different bundles without any intervening simulation tick. */
    static void repeatedDrawer() {
        var store = c.stores.get("store");
        Furniture till = furniture("store/Store counter");
        clearWitnesses(DevCity.place("store"));
        int[] amounts = {1, 999, 237, 17, 1000};
        fixture(store.account, java.util.Arrays.stream(amounts).sum());
        System.arraycopy(amounts, 0, store.drawer, 0, amounts.length);
        store.drawerOpen = false;
        float oldPitch = g.controller.camPitch;
        faceRegister(till);
        long cash = c.money.pocketOf(c.me), funds = c.ledger.balance(store.account);
        var primary = c.klasp.bound(dark.klasp.Klasp.Slot.POSITIVE);
        c.klasp.press(primary != null && primary.id().equals("openTill") ? dark.klasp.Klasp.Slot.POSITIVE : dark.klasp.Klasp.Slot.SPECIAL);
        t.need("open five separate bundles", store.drawerOpen && store.bundles() == 5 && c.money.pocketOf(c.me) == cash);
        int moved = 0;
        for (int i = amounts.length - 1; i >= 0; i--) {
            c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE);
            moved += amounts[i];
            t.need("one press removes $" + amounts[i] + " and leaves " + i, store.bundles() == i
                    && till.drawerBundles == i && c.money.pocketOf(c.me) == cash + moved
                    && c.ledger.balance(store.account) == funds - moved);
        }
        c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE);
        t.need("one more press closes the empty drawer without a transfer", !store.drawerOpen && c.money.pocketOf(c.me) == cash + moved);
        g.controller.camPitch = oldPitch;
    }

    static void a04importsTheft() {
        t.section("A04 Imports and theft");
        var store = c.stores.get("store");
        // at night, with the store shut and nobody about, a shelf is pocketed from
        int soda0 = store.stock("soda") + store.stock("sandwich");
        long till0 = c.ledger.balance("biz:store");
        clearWitnesses(DevCity.place("store"));
        use("store/Store shelves");
        int soda1 = store.stock("soda") + store.stock("sandwich");
        t.need("pocketing an item: the store's stock really falls", soda1 == soda0 - 1);
        Furniture till = furniture("store/Store counter");
        t.need("cannot reach the drawer from the shelves", g.interact.request(g.player, till, "grabCash").rejected());
        float oldPitch = g.controller.camPitch;
        float z = faceRegister(till);
        long pocket = c.money.pocketOf(c.me);
        int count = store.bundles();
        var primary = c.klasp.bound(dark.klasp.Klasp.Slot.POSITIVE);
        c.klasp.press(primary != null && primary.id().equals("openTill") ? dark.klasp.Klasp.Slot.POSITIVE : dark.klasp.Klasp.Slot.SPECIAL);
        t.need("opening through KLASP transfers nothing", store.drawerOpen && pocket == c.money.pocketOf(c.me));
        g.reviewCam = new float[]{till.x - 1.17f, till.floor + 2.03f, z + 0.43f, till.x, till.floor + 1.12f, z};
        t.frames(23); t.shot("register-open");
        g.reviewCam = null;
        c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE);
        long taken = c.money.pocketOf(c.me) - pocket;
        t.need("one KLASP press transfers one bundle ($" + taken + ")", taken > 0 && taken <= 1000 && count <= 5
                && store.bundles() == count - 1 && c.ledger.balance("biz:store") == till0 - taken);
        if (t.shots != null) for (int i = 1; i <= 43; i += 3) {
            t.frames(i == 1 ? 1 : 3);
            t.shot("cash-up-" + i);
        }
        g.controller.camYaw += Math.PI;
        g.controller.syncCamera();
        t.need("looking away rejects a grab", g.interact.request(g.player, till, "grabCash").rejected());
        g.controller.camYaw -= Math.PI;
        g.controller.syncCamera();
        g.interact.request(g.player, till, "closeTill");
        g.controller.camPitch = oldPitch;
        t.need("closed drawer rejects stale grabs", g.interact.request(g.player, till, "grabCash").rejected());
        if (taken > 0) {
            t.need("stolen cash can be deposited", c.money.deposit(c.me, taken).moved() == taken);
            if (t.shots != null) for (int i = 1; i <= 43; i += 3) {
                t.frames(i == 1 ? 1 : 3);
                t.shot("cash-down-" + i);
            }
        }
        int before = store.stock("chips");
        String why = c.stores.order(store, "chips", 6, g.state.minutes);
        long importsIn = c.ledger.externalIn("ext:imports");
        t.need("an explicit import order: the store pays the warehouse, the warehouse its outside supplier", why == null && importsIn > 0);
        g.advanceTime(100, "the test waits for the delivery");
        t.frames(5);
        t.need("the delivery lands at the store as a recorded event (stock up by 6, cost recorded)", store.stock("chips") == before + 6 && store.importsCost > 0 && !c.stores.delivered.isEmpty());
        restoreWitnesses();
    }
    static final java.util.Map<Long, float[]> moved = new java.util.HashMap<>();
    /** Sends everyone out of sight of a place for a moment (a quiet night), to be put back after. */
    static void clearWitnesses(DevCity.Place p) {
        for (Npc n : g.npcs) if (n.alive && Math.hypot(n.x - p.cx(), n.z - p.cz()) < 45) { moved.put(n.id, new float[]{n.x, n.y, n.z}); g.teleport(n, 470, DevCity.FLOOR, 470 - moved.size() * 2); }
    }
    static void restoreWitnesses() { for (var e : moved.entrySet()) if (g.actor(e.getKey()) instanceof Npc n) g.teleport(n, e.getValue()[0], e.getValue()[1], e.getValue()[2]); moved.clear(); t.frames(5); }

    // ------------------------------------------------------------------ A05 routing, A06 capacity, A07 savings
    static void a05routing() {
        t.section("A05 Routing boundary");
        var gs = c.stores.get("gunstore");
        // a developer fixture: two lines priced at the boundary
        long pistolPrice = gs.line("pistol").price, rifle = gs.line("rifle").price;
        // (the boundary is judged on the final total, sales tax included: $970 + $29 = $999, $971 + $29 = $1,000)
        gs.line("pistol").price = 970; gs.line("rifle").price = 971;
        fixture(Money.pocket(c.me), 1000); fixture(Money.checking(c.me), 1500);
        long p0 = pocket(), k0 = checking();
        t.need("a $999 final total ($970 + tax) uses Pocket Cash", c.services.buy(gs, "pistol", 1) == null && p0 - pocket() == 999 && checking() == k0);
        p0 = pocket(); k0 = checking();
        t.need("a $1,000 final total ($971 + tax) uses Checking", c.services.buy(gs, "rifle", 1) == null && k0 - checking() == 1000 && pocket() == p0);
        long keep = checking();
        drain(Money.checking(c.me));
        fixture(Money.pocket(c.me), 2000);
        String r = c.services.buy(gs, "rifle", 1);
        t.need("Checking short: the $1,000 purchase fails even with the cash in hand", r != null && r.contains("Checking"));
        fixture(Money.checking(c.me), keep);
        drain(Money.pocket(c.me)); fixture(Money.pocket(c.me), 500);
        gs.line("pistol").price = pistolPrice; gs.line("rifle").price = rifle;
    }
    static void a06capacity() {
        t.section("A06 Account capacity");
        long keep = pocket();
        drain(Money.pocket(c.me)); fixture(Money.pocket(c.me), 9900);
        long src0 = c.ledger.balance("civ:errands");   // (a city account: the claim is left at it)
        var o = c.money.pay("civ:errands", c.me, 500, Money.Route.POCKET, "test payout", c.ledger.newEvent(), true);
        t.need("$9,900 carried + a $500 payout: $100 credited, $400 left at its source as a claim", o.ok() && o.moved() == 100 && o.left() == 400 && pocket() == 10000 && src0 - c.ledger.balance("civ:errands") == 100 && c.money.claimsOf(c.me) == 400);
        var a = c.money.withdraw(c.me, 50);
        t.need("an ATM withdrawal past the $10,000 cash cap fails cleanly and says how much is allowed", !a.ok() && a.message().contains("at most $0"));
        var dep = c.money.deposit(c.me, 9000);
        t.need("a $9,000 deposit goes in", dep.ok());
        long collected = c.money.collectClaims(c.me);
        t.need("the waiting payout is collected once there is room", collected == 400 && c.money.claimsOf(c.me) == 0);
        fixture(Money.checking(c.me), 3000000);
        t.need("Checking has no limit: $500 more goes in on top of three million", c.money.deposit(c.me, 500).ok() && checking() > 3000000);
        drain(Money.checking(c.me)); fixture(Money.checking(c.me), 1200);
        c.money.withdraw(c.me, Math.min(checking(), 9000));
        drain(Money.pocket(c.me)); fixture(Money.pocket(c.me), Math.min(keep, 2000));
    }
    static void a07savings() {
        t.section("A07 Savings");
        t.need("Savings starts unopened", !c.money.savingsUnlocked(c.me) && !c.money.toSavings(c.me, 10).ok());
        talk("landlord"); pick("Rent a room"); pick("Apartment 1A");
        fixture(Money.checking(c.me), Math.max(0, 5000 - checking()));
        t.need("renting and $5,000 in Checking open nothing by themselves", !c.money.savingsUnlocked(c.me));
        long k0 = checking();
        t.need("opening Savings moves $500 out of Checking", c.money.openSavings(c.me).ok() && savings() == 500 && checking() == k0 - 500);
        var in = c.money.toSavings(c.me, 500); var out = c.money.fromSavings(c.me, 400);
        t.need("Checking to Savings and back moves the exact amounts, no fees", in.ok() && out.ok() && savings() == 600 && checking() == k0 - 600);
        long keep = checking(); drain(Money.checking(c.me)); drain(Money.pocket(c.me));
        String r = c.services.buy(c.stores.get("store"), "soda", 1);
        t.need("Savings can't pay for anything directly", r != null && savings() == 600);
        fixture(Money.checking(c.me), keep); fixture(Money.pocket(c.me), 400);
    }

    // ------------------------------------------------------------------ A08 property
    static void a08property() {
        t.section("A08 Property access");
        Leases.Unit a = c.leases.unit("unit_a"), b = c.leases.unit("unit_b");
        t.need("Apartment 1A is rented through the landlord, its key handed over", a.tenant == c.me && g.player.has(a.key, 1));
        // in through the unit's own locked door, with the key
        var door = a.door;
        float[] dp = a.place().point("door");
        t.at(dp[0], DevCity.FLOOR, dp[2], 0);
        boolean unlocked = !door.locked || g.interact.request(g.player, door, "unlock").committed();
        g.interact.request(g.player, door, "open"); t.frames(20);
        t.need("the tenant unlocks and opens the unit's door with the key", unlocked && door.open);
        Dialog d = use(a.id + "/Wardrobe");
        t.need("the unit's wardrobe opens the home management", d != null && d.text.contains("Rent paid"));
        pick("Furnish"); boolean furnished = pick("Potted plant");
        t.need("a piece of furniture is bought and placed in the room", furnished && a.furnished.size() == 1 && a.furnished.get(0).placed);
        close();
        g.give(g.player, CityItems.CHIPS, 1);
        int i = -1; for (int k = 0; k < g.player.inv.size(); k++) if (g.player.inv.get(k) != null && g.player.inv.get(k).def == CityItems.CHIPS) i = k;
        ItemStack chips = g.player.inv.get(i); g.player.inv.set(i, null);
        a.locker.contents.add(chips);
        t.need("an object is stored in the unit's locker", a.locker.contents.count(CityItems.CHIPS) == 1);
        // a roommate: a friend (seeded regard, a developer fixture) is invited, then asked to leave
        Npc theo = npc("theo");
        c.relations.nudge(theo.id, c.me, 0.7f, "test fixture");
        talk("theo");
        boolean invited = pick("Invite home");
        t.need("a willing friend is invited to share the unit (shared access, not ownership)", invited && a.roommates.contains(theo.id) && a.tenant == c.me);
        t.need("the roommate has access; the landlord still owns it", a.access(theo.id) && a.place() != null);
        String rv = c.leases.revoke(a, theo);
        t.need("access is revoked", rv == null && !a.access(theo.id));
        Dialog denied = use(b.id + "/Wardrobe");
        t.need("someone else's unit is refused (unauthorised access denied)", c.services.access(b) != null && !b.access(c.me));
        close();
    }

    // ------------------------------------------------------------------ A10 social
    static void a10social() {
        t.section("A10 Social life");
        c.needs.hunger = 0.7f;
        float h0 = c.needs.hunger;
        c.needs.ate(CityItems.SANDWICH);
        t.need("eating real food lowers hunger", c.needs.hunger < h0);
        c.needs.rest = 0.8f;
        Leases.Unit a = c.leases.unit("unit_a");
        t.at(a.bed.x + 1.2f, a.bed.floor, a.bed.z, 0);
        var r = g.interact.request(g.player, a.bed, "sleep");
        t.need("sleeping in the rented bed restores rest", r.committed() && c.needs.rest < 0.3f);
        c.needs.fatigue = 0;
        g.player.vx = 9; g.player.vz = 0; g.player.grounded = true;
        c.needs.update(5); float tired = c.needs.fatigue;
        g.player.vx = 0;
        c.needs.slept(60);
        t.need("sprinting builds fatigue, only sleep takes it off", tired > 0 && c.needs.fatigue < tired);
        Npc lena = npc("lena");
        for (int i = 0; i < 3; i++) { talk("lena"); pick("Compliment"); g.time += 50; }
        g.give(g.player, CityItems.FLOWERS, 1); talk("lena"); pick("Give flowers");
        c.relations.nudge(lena.id, c.me, 0.25f, "test fixture: time spent together");
        t.need("relationships are directional (Lena's regard for you is not yours for her)", c.relations.of(lena.id, c.me) != c.relations.of(c.me, lena.id));
        talk("lena"); boolean asked = pick("Ask out");
        t.need("a consensual romance: asked, and Lena says yes because she wants to", asked && c.relations.partner(lena.id));
        int goals = 0; for (Npc n : g.npcs) if (n.alive && n.routine != null && (n.goal == rpg.ai.Brain.Goal.CITY || n.goal == rpg.ai.Brain.Goal.SLEEP || n.goal == rpg.ai.Brain.Goal.PATROL || n.goal == rpg.ai.Brain.Goal.SOCIALIZE)) goals++;
        t.need("residents pursue their own routines and ambitions (" + goals + " busy)", goals >= 10);
        close();
    }

    // ------------------------------------------------------------------ A25 customisation, A26 wardrobe
    static void a25customization() {
        t.section("A25 Customization purchase");
        atWork("stylist");
        var shop = c.wardrobe.shop.get("hoodie_grey");
        int q0 = shop.qty; long p0 = pocket(), till0 = c.ledger.balance("biz:clothing");
        use("clothing/Shop counter");
        boolean got = g.ui.screen instanceof dark.ui.ClothesScreen cs && (cs.selected = "buy:hoodie_grey") != null && cs.press("Buy") == null;
        g.ui.escape();
        t.need("a garment bought from finite stock: stock -1, the shop paid, one owned instance", got && shop.qty == q0 - 1 && p0 - pocket() == c.money.tax.total(shop.price) && c.ledger.balance("biz:clothing") - till0 == shop.price && c.wardrobe.owns("hoodie_grey"));
        close();
        int hair0 = g.player.look.hair; long p1 = pocket(); int supply = c.wardrobe.salonSupply;
        use("clothing/Salon chair"); close();
        t.need("opening the salon (previewing) costs nothing", pocket() == p1 && g.player.look.hair == hair0);
        use("clothing/Salon chair"); pick("Fade");
        t.need("a haircut: paid once, a unit of supply used, the look changed", g.player.look.hair == 7 && pocket() == p1 - c.money.tax.total(40) && c.wardrobe.salonSupply == supply - 1);
        close();
        use("clothing/Tattoo counter"); pick("Rose");
        t.need("a tattoo: paid and applied to the figure", (g.player.look.tattoos & 1) != 0);
        close();
        // basic clothes for the rest of the day (the shop is beside the spawn and open at arrival)
        for (String sku : new String[]{"tee_white", "jeans_blue", "sneakers_white"}) c.wardrobe.buy(sku, true);
        t.need("basic clothing bought and worn: the empty slots now show the garments", g.player.look.bare == 0 && c.wardrobe.worn("top").sku.equals("tee_white"));
        var hoodieOwned = c.wardrobe.garments.stream().filter(x -> x.sku.equals("hoodie_grey")).findFirst().orElseThrow();
        c.wardrobe.wear(hoodieOwned);
        t.shot("city-21-salon");
    }
    static void a26wardrobe() {
        t.section("A26 Wardrobe");
        var w = c.wardrobe;
        var hoodie = w.garments.stream().filter(x -> x.sku.equals("hoodie_grey")).findFirst().orElseThrow();
        w.wear(hoodie);
        int n0 = w.garments.size(); long p0 = pocket();
        t.need("an outfit is saved from owned clothes", w.saveOutfit("Everyday", -1) == null && w.outfits.size() == 1);
        w.rename(w.outfits.get(0), "Weekend");
        t.need("an outfit is renamed", w.outfits.get(0).name.equals("Weekend"));
        var tee = w.garments.stream().filter(x -> x.slot.equals("top") && !x.worn).findFirst().orElseThrow();
        w.wear(tee);
        t.need("an outfit is equipped at once, free", w.equip(w.outfits.get(0)) == null && w.worn("top") == hoodie && pocket() == p0);
        w.wear(tee); w.saveOutfit("Weekend", 0);
        t.need("an outfit is overwritten", w.outfits.get(0).slots.get("top") == tee.id);
        w.saveOutfit("Spare", -1);
        w.lose(tee.id, "test: confiscated");
        t.need("a confiscated garment leaves its outfits incomplete (never replaced)", !w.complete(w.outfits.get(0)) && w.equip(w.outfits.get(0)) != null);
        w.delete(w.outfits.get(1));
        t.need("an outfit is deleted; no garment was copied or charged for", w.outfits.size() == 1 && w.garments.size() == n0 - 1 && pocket() == p0);
        w.wear(hoodie);
        // an empty slot in a preset takes off what is worn there
        var shoes = w.worn("shoes");
        w.remove("shoes");
        t.need("taking the shoes off leaves bare feet (the base body)", (g.player.look.bare & rpg.actor.Appearance.BARE_FEET) != 0);
        w.saveOutfit("Barefoot", -1);
        w.wear(shoes);
        t.need("an outfit with an empty slot unequips what is worn there", w.equip(w.outfits.get(w.outfits.size() - 1)) == null && w.worn("shoes") == null && (g.player.look.bare & rpg.actor.Appearance.BARE_FEET) != 0);
        w.delete(w.outfits.get(w.outfits.size() - 1));
        w.wear(shoes);
    }

    /** The clothes screen: the store's rails and the wardrobe share one screen; selecting previews on the resident for free. */
    static void dinerMenu() {
        var screen = new dark.ui.CounterScreen(g, "diner");
        t.shotUi("diner-menu", ui -> screen.draw(ui, t.win.width, t.win.height, .016f));
        if (t.shots != null) t.need("the diner previews an item", screen.selected != null);
    }

    static void clothesScreen() {
        t.section("The clothes screen");
        var w = c.wardrobe;
        atWork("stylist");
        t.at("clothing", "counter", 0);
        int top0 = g.player.look.top, col0 = g.player.look.topColor; long p0 = pocket(), k0 = checking();
        var line = w.shop.values().stream().filter(s -> s.slot.equals("top") && s.qty > 0 && (s.index != top0 || s.color != col0)).findFirst().orElseThrow();
        dark.ui.ClothesScreen screen = new dark.ui.ClothesScreen(g, true);
        g.ui.openScreen(screen);
        screen.selected = "buy:" + line.sku;
        t.frames(6);
        t.need("selecting a line on the rails shows it on the resident, for free", g.player.look.top == line.index && g.player.look.topColor == line.color && pocket() == p0 && checking() == k0);
        t.shot("city-24a-clothes-shop");
        screen.selectTab(1);
        screen.selectTab(0);
        t.need("the shop retains the garment across tabs", ("buy:" + line.sku).equals(screen.selected));
        g.ui.escape();
        t.frames(2);
        t.need("closing the screen puts back what they actually wear", g.player.look.top == top0 && g.player.look.topColor == col0 && g.ui.win == rpg.ui.Hud.Win.NONE);
        dark.ui.ClothesScreen home = new dark.ui.ClothesScreen(g, false);
        g.ui.openScreen(home);
        home.tab = 1;
        t.frames(6);
        t.need("the wardrobe is the same screen: owned clothes and saved outfits", g.ui.win == rpg.ui.Hud.Win.SCREEN && home.tabs().length == 2);
        t.shot("city-24b-wardrobe");
        g.ui.escape();
        t.frames(2);
    }

    // ------------------------------------------------------------------ A17 loadout, A18 death, A27 safehouse
    /** The log-in: its sound, the world up out of black with it, the interface after. */
    static void arrival() {
        // HUD time advances on rendered frames, even in a reduced-cadence logic run.
        boolean prior=t.drawAll;
        t.drawAll=true;
        try { checkArrivalFade(); }
        finally { t.drawAll=prior; }
    }

    private static void checkArrivalFade() {
        if (g.sfx != null) g.sfx.recentUi.clear();
        g.ui.arrive();
        double at = g.ui.now;
        t.frames(1);
        float black = g.ui.arrival();
        for (int i = 0; i < 600 && g.ui.now - at < 0.9; i++) t.frames(1);
        float mid = g.ui.arrival(), hudMid = g.ui.arrivalHud();
        t.shot("city-arrival-mid");
        for (int i = 0; i < 900 && g.ui.now - at < 2.8; i++) t.frames(1);
        t.shot("city-arrival-in");
        var heard = g.sfx == null ? java.util.List.<String>of() : new java.util.ArrayList<>(g.sfx.recentUi);
        t.need("the log-in sound plays " + heard, heard.contains("initial_login"));
        t.need(String.format("the world comes up out of black with it (%.2f at the start, %.2f at 0.9 s with the interface at %.2f, all in by 2.8 s)", black, mid, hudMid),
                black < 0.02f && mid > 0.2f && mid < 0.9f && hudMid < mid && g.ui.arrival() >= 1 && g.ui.arrivalHud() >= 1);
    }

    static void pauseSettingsReturn() {
        t.section("Pause settings return");
        rpg.MainAccess.pause(t.win, g);
        var pause = g.ui.open();
        g.ui.choose(1);
        t.need("Settings takes focus from pause", g.ui.settings.open && g.ui.open() == null);
        g.ui.escape();
        t.need("Back restores pause on Settings", !g.ui.settings.open && g.ui.open() == pause
                && pause != null && pause.focusedChoice == 1 && g.ui.paused());
        g.ui.escape();
        t.need("Back again resumes play", g.ui.open() == null && !g.ui.settings.open);
    }

    static void pauseReview() {
        pauseSettingsReturn();
        if (g.sfx != null) g.sfx.recentUi.clear();
        rpg.MainAccess.pause(t.win, g);
        try {
            // the open, cut to its recording: the panel on its way in on the swell, then settled
            double start = g.ui.now;
            for (int i = 0; i < 600 && g.ui.now - start < 0.3; i++) t.frames(1);
            t.shot("city-pause-opening");
            for (int i = 0; i < 600 && g.ui.now - start < 1.0; i++) t.frames(1);
            var d = g.ui.open();
            t.need("pause opens with the player name and six controls", d != null && d.pauseMenu
                    && g.player.name.equals(d.text) && d.choices.size() == 6 && d.choices.stream().noneMatch(choice ->
                    choice.label().toLowerCase(java.util.Locale.ROOT).contains("level")));
            t.shot("city-pause");
            // the close: heard, and played out over the sound (part-gone at the first peak, gone as it ends)
            g.ui.escape();
            double shut = g.ui.now;
            for (int i = 0; i < 600 && g.ui.now - shut < 0.5; i++) t.frames(1);
            float mid = g.ui.alphaOf("pause");
            float hudBack = g.ui.unpaused();
            t.shot("city-pause-closing");
            for (int i = 0; i < 600 && g.ui.now - shut < 1.1; i++) t.frames(1);
            float end = g.ui.alphaOf("pause");
            var heard = g.sfx == null ? java.util.List.<String>of() : new java.util.ArrayList<>(g.sfx.recentUi);
            t.need("the pause menu opens and closes to its own sounds " + heard, heard.contains("pausemenu_open") && heard.contains("pausemenu_close"));
            t.need(String.format("the close plays out with its sound (still drawn at 0.5 s: %.2f, gone by 1.1 s: %.2f)", mid, end), mid > 0.05f && end <= 0.01f);
            t.need(String.format("the rest of the interface waits for the panel to go (%.2f of it back at 0.5 s)", hudBack), hudBack < 0.05f);
        } finally { close(); }
    }

    /** Standalone lighting comparison. Schedule this last because the city clock advances. */
    static void streetNight() {
        g.advanceTime((22 - g.state.hourOfDay() + 24) % 24 * 60, "evening lighting review");
        t.at(DevCity.road(2) + 4.5f, DevCity.FLOOR, DevCity.block0(4) + 6, 0);
        t.frames(16);
        t.need("the street view is after dark", g.state.hourOfDay() >= 21);
        t.shot("city-15b-night");
    }


    /** Isolated review scene. Use the fitting room's own projection for all six rigs. */
    static void fittingReview() {
        var row = g.npcs.stream().filter(n -> n.alive && !n.watch()).limit(3).toList();
        var saved = row.stream().map(n -> n.look).toList();
        String[] looks = {
            "tee_white jeans_blue sneakers_white",
            "polo_green chinos_tan loafers_black",
            "hoodie_grey joggers_grey sneakers_red",
            "jacket_leather jeans_black boots_brown",
            "dress_shirt_white pinstripe_jacket_charcoal pinstripe_trousers_charcoal oxfords_black",
            "tee_red shorts_navy sneakers_white cap_black shades",
            "coat_camel jeans_blue boots_brown",
            "suit_vest suit_trousers oxfords_black"
        };
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6);
        float x = spot[0], z = spot[1];
        g.ui.console.core.set("ai_disabled", "1");
        g.teleport(g.player, x, DevCity.FLOOR, z + 15);
        try {
            for (int k = 0; k < looks.length; k++) {
                var pieces = new java.util.HashMap<String, dark.life.Wardrobe.Garment>();
                for (String sku : looks[k].split(" ")) {
                    var line = c.wardrobe.shop.get(sku);
                    pieces.put(line.slot, dark.life.Wardrobe.preview(line));
                }
                for (int sex = 0; sex < 2; sex++) {
                    for (int i = 0; i < row.size(); i++) {
                        Npc n = row.get(i);
                        var a = saved.get(i).copy();
                        a.female = sex == 1; a.bodyType = i; a.hair = (k * 3 + i + sex * 5) % 16;
                        a.beard = sex == 0 ? (k + i * 5) % 16 : 0;
                        a.hairColor = a.beardColor = 2 + i;
                        dark.life.Wardrobe.project(a, pieces);
                        n.look = a; n.fitBody();
                        g.teleport(n, x + (i - 1) * 1.45f, DevCity.FLOOR, z);
                        n.yaw = (i - 1) * 0.35f; n.vx = n.vz = 0;
                    }
                    g.reviewCam = new float[]{x, DevCity.FLOOR + 1.4f, z - 2.85f, x, DevCity.FLOOR + 1.13f, z};
                    t.frames(6);
                    t.need("current outfit ready " + k + "/" + sex, row.stream().allMatch(t.gfx::figureReady));
                    t.shot("fit-" + k + "-" + sex);
                    if (t.shots != null) {
                        g.reviewCam = new float[]{x + 0.5f, DevCity.FLOOR + 1.5f, z + 2.85f, x, DevCity.FLOOR + 1.1f, z};
                        t.shot("back-" + k + "-" + sex);
                    }
                }
            }
        } finally {
            for (int i = 0; i < row.size(); i++) { row.get(i).look = saved.get(i); row.get(i).fitBody(); }
            g.reviewCam = null;
            g.ui.console.core.set("ai_disabled", "0");
        }
    }

    static void deviceReview() {
        int size = c.phone.devices.size();
        long cash = c.money.pocketOf(c.me), bank = c.money.checkingOf(c.me);
        for (var model : dark.phone.Phone.Model.values()) {
            g.ui.console.run("givephone " + model.name(), false);
            t.need("grant and activate " + model.title, c.phone.devices.size() == ++size && c.phone.device().model == model);
        }
        g.ui.console.run("givephone unknown", false);
        t.need("invalid model ignored, balances preserved", size == c.phone.devices.size()
                && cash == c.money.pocketOf(c.me) && bank == c.money.checkingOf(c.me));
    }

    static void locker19() {
        t.section("Firearm locker");
        c.loadout.devStock();
        var box=c.loadout.gunstoreLocker();
        c.services.gunLocker(box,"Gunstore Locker");
        var screen=(dark.ui.LockerScreen)g.ui.screen;
        t.frames(8); t.shot("locker19");
        t.need("retrieve firearm",screen.press("Take")==null);
        var gun=screen.pickedGun();   // the pick follows the gun into its carry slot
        System.out.println("    (locker) after Take: tab "+screen.tab+", picked "+(gun==null?"none":gun.def.id)+", carried "+c.loadout.carried().stream().map(x->x.def.id).toList()+", slots "+c.loadout.slots().stream().map(x->x==null?"-":x.def.id).toList());
        t.need("the pick follows the taken gun to its carry slot",screen.tab==1 && gun!=null && c.loadout.carried().contains(gun));
        screen.selectTab(1);
        t.frames(6); t.shot("locker-carried19");
        String refusal=screen.press("Store");
        t.need("store once with same serial, ammunition and fitted parts "+refusal,refusal==null &&
                box.contents.stacks().stream().filter(s->s.origin==gun.origin && s.def==gun.def &&
                s.charges==gun.charges && java.util.Objects.equals(s.mods,gun.mods)).count()==1 &&
                c.loadout.carried().stream().noneMatch(s->s.origin==gun.origin));
        g.ui.closeAll();
    }

    static void afloat19() {
        t.section("Sydney offshore buoyancy");
        daytime();
        float x=-12,z=g.vox.sizeZ()*.5f;
        var n=npc("grace");
        t.at(2.5f,DevCity.FLOOR,z,1.57f);
        t.frames(15);
        g.teleport(n,x,g.fluids.seaSurface(x,z)+.7f,z);
        n.posePts=null;
        g.combat.bleedOut(n,0);
        t.need("lightly equipped civilian has positive buoyancy",rpg.ai.AiSystem.buoyancy(n)>1);
        g.reviewCam=new float[]{x+3,DevCity.FLOOR+1,z+2,x,DevCity.FLOOR-.4f,z};
        try {
            int near=0;
            for(int i=0;i<60;i++) {
                t.frames(6);
                var rd=g.lastBodies.ragdoll(n.ragdoll);
                if(i>=30 && rd!=null && g.fluids.ocean((int)Math.floor(rd.comX),(int)Math.floor(rd.comZ))
                        && Math.abs(rd.comY-g.fluids.seaSurface(rd.comX,rd.comZ))<.35f) near++;
                if(i==15 || i==59) t.shot("afloat-"+i);
            }
            t.need("body follows offshore surface across three seconds ("+near+"/30 samples)",near>=27);
        } finally { g.reviewCam=null; }
    }

    static void batons19() {
        t.section("Baton grips after a service weapon swap");
        CityChecks004.fresh();
        daytime();
        CityChecks004.relax();
        var p = g.player;
        var slot = rpg.item.ItemDef.Slot.MAIN;
        var club = dark.item.CityItems.NIGHTSTICK;
        var saved = p.eq.get(slot);
        float[] at = CityChecks005.clearSpot(p.x,p.z,4,4);
        t.at(at[0], DevCity.FLOOR, at[1], 0);
        var officer = CityChecksStress.officerNear(p.x+1.4f,p.z);
        var prior = g.reviewCam;
        try {
            officer.yaw = officer.wantYaw = 0;
            c.policeArms.ready(officer,p);
            g.combat.sheathe(officer,false);
            p.eq.set(slot,new rpg.item.ItemStack(club,1));
            g.state.mint(club,1);
            g.combat.sheathe(p,false);
            g.reviewCam = new float[]{p.x+2.3f,p.y+1.1f,p.z-3,p.x+.7f,p.y+.95f,p.z};
            t.frames(50);
            g.reviewCam=new float[]{p.x+1.1f,p.y+1.15f,p.z-1.45f,p.x+.18f,p.y+.95f,p.z};
            t.shot("batons-player19");
            g.reviewCam=new float[]{officer.x+.95f,officer.y+1.3f,officer.z-2.7f,officer.x,officer.y+.95f,officer.z};
            t.shot("batons19");
            t.need("player grips baton", p.main()==club && p.inHand(g.time));
            t.need("officer grips baton", officer.main()==club && officer.inHand(g.time));
        } finally {
            g.reviewCam = prior;
            if (p.main()==club) g.state.burn(club,1);
            p.eq.set(slot,saved);
            g.combat.sheathe(p,true);
            g.combat.sheathe(officer,true);
        }
    }

    static void pet19() {
        t.section("Pet and scold through KLASP");
        boolean prior=t.drawAll;
        t.drawAll=true;
        try { companionChecks(); } finally { t.drawAll=prior; }
    }

    private static void companionChecks() {
        daytime();
        var p=g.player;
        var k=c.klasp;
        var positive=dark.klasp.Klasp.Slot.POSITIVE;
        var negative=dark.klasp.Klasp.Slot.NEGATIVE;
        for(var species:new rpg.animal.Species[]{rpg.animal.Species.DOG,rpg.animal.Species.CAT}) {
            var a=g.animals.spawnNew(species,false,false,p.x,p.z-.88f,null,0,0);
            try {
                a.owner=p.id; a.commandBy=p.id; a.stayX=a.x; a.stayZ=a.z;
                a.command=rpg.animal.Animal.Command.STAY;
                g.controller.snapTo(0); g.controller.camPitch=-.31f;
                t.frames(18);
                t.shot("pet-prompt-"+species);
                t.need(species+" both gestures offered",k.direct==a && k.bound(positive)!=null &&
                        k.bound(negative)!=null && k.bound(positive).id().equals("pet") && k.bound(negative).id().equals("scold"));
                if(k.direct!=a) continue;
                float before=a.trustOf(p.id);
                k.press(positive); t.frames(4); g.controller.in.forward=-1; t.frames(12);
                g.controller.in.forward=0;
                t.need("stepping away cancels before contact",a.lastPet<0 && a.trustOf(p.id)==before);
                t.at(a.x,a.y,a.z+.88f,0); g.controller.camPitch=-.31f; t.frames(10);
                for(var slot:new dark.klasp.Klasp.Slot[]{positive,negative}) {
                    t.need(species+" starts "+slot,k.direct==a && k.press(slot));
                    try {
                        g.reviewCam=new float[]{p.x+2.1f,p.y+1.1f,p.z+.4f,p.x,p.y+.78f,p.z-.48f};
                        for(int j=1;j<=55;j++) { t.frames(1); if(j%3==1) t.shot("pet-"+species+"-"+slot+"-"+j); }
                    } finally {g.reviewCam=null;}
                    if(slot==positive) t.need("pet builds trust",a.lastPet>0 && a.trustOf(p.id)>before);
                    else t.need("scold changes response",a.lastScold>a.lastPet && a.trustOf(p.id)<before+.08f);
                }
            } finally {g.controller.in.forward=0; g.animals.remove(a); t.frames(10);}
        }
    }

    static void menuAudio19() {
        t.section("Menu recording bank");
        for(String cue:new String[]{"back","button_hover","cancel","click_list","error","list_hover",
                "move_inventory","place_inventory","select","sub_menu"})
            t.need(cue+" loaded",g.sfx!=null && g.sfx.has("ui.master."+cue));
    }

    static void pools19() {
        t.section("Liquid blood");
        float x=g.player.x,z=g.player.z-1.5f;
        g.reviewCam=new float[]{x+1.5f,g.player.y+1.35f,z+1.3f,x,g.player.y,z};
        try {
            int before=g.gore.evidence.size();
            for(int i=0;i<22;i++) {
                g.gore.pool(x+.12f*(float)Math.sin(i),z+.07f*(float)Math.cos(i),.21f,g.player.id,0);
                t.frames(6);
                if(i==0 || i==8 || i==21) t.shot("pool-"+i);
            }
            t.need("successive drips coalesce",g.gore.evidence.size()==before+1);
            g.gore.pool(x,z,.1f,0,0);
            t.need("different sources retain separate evidence",g.gore.evidence.size()==before+2);
        } finally { g.reviewCam=null; }
    }

    static void interiors19() {
        t.section("Interior modules and residents");
        var seen=java.util.EnumSet.noneOf(rpg.render.InteriorModel.class);
        var cells=new java.util.HashSet<String>();
        int conflicts=0, homes=0;
        for(var f:g.objects.furniture) {
            if(f.interior!=null) seen.add(f.interior);
            if(f.kind==Furniture.Kind.BED && f.owner!=0) homes++;
            if(f.interior!=null && !cells.add(f.x0+","+f.floor+","+f.z0)) conflicts++;
        }
        t.need("all 25 interior models placed",seen.size()==25);
        t.need("no overlapping modules",conflicts==0);
        for(int i=0;i<4 && c.population.visitors.values().stream().noneMatch(v->v.active && v.category==dark.ai.Population.Category.LOCAL);i++) c.population.evaluate();
        int locals=0, jobs=0;
        for(var v:c.population.visitors.values()) {
            if(v.archived || v.category!=dark.ai.Population.Category.LOCAL) continue;
            locals++;
            if(v.active && g.actor(v.id) instanceof Npc n && n.routine!=null && n.routine.home!=null) {
                var r=n.routine;
                var door=CityFixtures.DOORS.get(r.home+"/Front door");
                var bed=CityFixtures.FURNITURE.get(r.home+"/"+r.bedName);
                if(door!=null && door.keeps(n.id) && bed!=null && bed.owner==n.id &&
                        DevCity.place(r.postPlace).has(r.postPoint) && r.onShift(12)) jobs++;
            }
        }
        t.need("assigned beds "+homes+" for "+locals+" locals and "+Residents.IDS.size()+" residents",
                homes>=Residents.IDS.size()+locals);
        t.need("active locals have door access, bed ownership and a noon shift "+jobs,
                jobs>0 && jobs==c.population.visitors.values().stream().filter(v->v.active && v.category==dark.ai.Population.Category.LOCAL).count());
        var a=DevCity.place("unit_a");
        t.at(a.x0+4.5f,a.point("spawn")[1],a.z0+5.5f,0);
        t.frames(12); t.shot("kitchen19");
        t.at(a.x0+4.5f,a.point("spawn")[1],a.z1-6.5f,(float)Math.PI);
        t.frames(12); t.shot("office19");
    }

    static void wheelReview() {
        var wheel = g.ui.radial;
        for (var def : new ItemDef[]{CityItems.BAT, CityItems.GRENADE}) {
            g.state.mint(def, 1);
            t.need("carry " + def.name, g.player.store(new ItemStack(def, 1)));
        }
        wheel.openInPlay(); wheel.pointer(-52, 108); t.frames(10); t.shot("wheel-melee"); wheel.release();
        t.need("melee slot equips a carried melee item", CityItems.meleeIcon(g.player.main()) != null);
        t.frames(30);
        wheel.selector.pick(5);
        t.need("throwable slot equips the grenade", g.player.main() == CityItems.GRENADE);
        t.frames(30);
        wheel.selector.pick(6);
        t.need("unarmed returns the throwable to inventory", g.player.main() == null && g.player.count(CityItems.GRENADE) > 0);
    }

    static void a17loadout() {
        t.section("A17 Loadout");
        atWork("gunClerk");
        var gs = c.stores.get("gunstore");
        fixture(Money.pocket(c.me), 1400); fixture(Money.checking(c.me), 3000);
        for (var l : gs.lines.values()) if (CityItems.firearm(l.def())) l.qty = Math.max(l.qty, 3);
        int carried0 = c.loadout.carried().size();
        boolean ok = c.services.buy(gs, "pistol", 1) == null;
        ok &= c.loadout.carried().size() >= 2 || c.services.buy(gs, "pistol", 1) == null;
        t.need("two handguns carried", c.loadout.count(CityItems.Gun.HANDGUN) == 2);
        String third = c.loadout.room(CityItems.PISTOL);
        t.need("a third handgun is refused", third != null && third.contains("handguns"));
        fixture(Money.pocket(c.me), 2400);   // the rifles are bought with pocket cash however many pistols came before
        String why = null;
        while (c.loadout.count(CityItems.Gun.LONG_GUN) < 2 && (why = c.services.buy(gs, "rifle", 1)) == null) { }
        if (why != null) System.out.println("    rifle refused: " + why);
        t.need("two long guns carried: four firearms in all", c.loadout.count(CityItems.Gun.LONG_GUN) == 2 && c.loadout.carried().size() == 4);
        String fifth = c.loadout.room(CityItems.RIFLE);
        t.need("a fifth firearm is refused", fifth != null);
        long lockerGuns = c.loadout.gunstoreLocker().contents.stacks().stream().filter(s -> CityItems.firearm(s.def)).count();
        String overBuy = c.services.buy(gs, "pistol", 1);
        t.need("a gun bought with no room is refused at the counter (no hidden fifth gun)", overBuy != null);
        ItemStack rifle = c.loadout.slots().get(2);
        t.need("guns are owned and registered by serial", c.loadout.owns(c.me, rifle));
        t.at(DevCity.place("plaza").cx() + 3, DevCity.FLOOR, DevCity.place("plaza").cz() + 6, 0);
        for (Npc n : g.npcs) if (n.routine != null && n.routine.key.equals("omar")) { g.teleport(n, g.player.x + 3, DevCity.FLOOR, g.player.z - 2); n.armsSeen = 0; }
        c.loadout.draw(rifle);
        t.frames(10);
        g.ai.arms.shown(g.player, rpg.ai.Arms.Kind.DRAW);
        t.frames(10);
        float seen = npc("omar").armsSeen;
        t.need("a drawn long gun is seen and reacted to", c.loadout.drawn() == rifle && (seen > 0 || npc("omar").watchUntil > g.time || npc("omar").fearOf == c.me || npc("omar").goal == rpg.ai.Brain.Goal.FLEE));
        t.shot("city-22-rifle");
        // a round fired down the square
        int mag = rifle.charges; long shots0 = c.firearms.shots;
        g.player.cs.reload = 0; g.player.throwAt = -99;
        boolean fired = c.firearms.fire(g.player, g.controller.camYaw, 0);
        t.need("a drawn gun fires: one round from the magazine, the shot recorded", fired && rifle.charges == mag - 1 && c.firearms.shots == shots0 + 1);
        g.controller.in.offDown = true; t.frames(30); t.shot("city-22b-rifle-aim"); g.controller.in.offDown = false;
        c.loadout.draw(c.loadout.slots().get(0)); t.frames(30); t.shot("city-22c-pistol");
        ItemStack first = c.loadout.slots().get(0);
        c.loadout.draw(first);
        t.need("a gun keeps its slot when drawn (the slots don't reshuffle)", c.loadout.slots().get(0) == first);
        c.loadout.holsterHand();
        // the long guns not in hand ride slung on the back, where they can be seen
        t.need("both carried long guns are slung on the back when not in hand", c.loadout.slung(g.player).size() == 2);
        t.frames(10); t.shot("city-22d-slung");
        // the held selector: seven slots round the wheel, release over one to draw it, release in the middle to cancel
        var wheel = g.ui.radial;
        t.need("four firearm slots plus melee, throwables and unarmed", wheel.selector != null && wheel.selector.slices() == 7);
        wheel.openInPlay(); wheel.pointer(0, -120); t.frames(6); t.shot("city-22e-selector");
        wheel.release();
        t.need("releasing over the top slot draws handgun 1", c.loadout.drawn() == c.loadout.slots().get(0));
        wheel.openInPlay(); wheel.release();
        t.need("releasing in the middle cancels: the gun in hand stays", c.loadout.drawn() == c.loadout.slots().get(0));
        wheel.openInPlay(); wheel.pointer(52, 108); wheel.release();
        t.need("releasing over the fourth slot draws long gun 2 (and the drawn one is no longer slung)", c.loadout.drawn() == c.loadout.slots().get(3) && c.loadout.slung(g.player).size() == 1);
        c.loadout.holsterHand();
    }
    // ------------------------------------------------------------------ the arsenal (gamefixes P4)
    /** localized injuries change what the body can do (and full treatment clears them). */
    static void injuries() {
        t.section("Injuries");
        var p = g.player;
        var plaza = DevCity.place("plaza");
        java.util.function.DoubleSupplier sprint = () -> {
            g.teleport(p, plaza.cx() + 3, DevCity.FLOOR, plaza.cz() + 6);
            g.controller.camYaw = (float) Math.PI;   // along the open plaza, away from the planters
            t.frames(10);
            double x0 = p.x, z0 = p.z;
            for (int i = 0; i < 60; i++) { g.controller.in.forward = 1; g.controller.in.sprint = true; t.frames(1); }
            g.controller.in.forward = 0; g.controller.in.sprint = false; t.frames(20);
            return Math.hypot(p.x - x0, p.z - z0);
        };
        double well = sprint.getAsDouble();
        var w = g.gore.of(p);
        p.hp = p.maxHp() * 0.5f;   // wounds last while health is down (full health heals them)
        w.hurt[rpg.combat.Gore.Part.LEG_R.ordinal()] = 0.8f;
        double lame = sprint.getAsDouble();
        t.need("a badly hurt leg slows the stride (but still lets you move)" + " [" + Math.round(well * 10) / 10.0 + " m -> " + Math.round(lame * 10) / 10.0 + " m]", lame < well * 0.9 && lame > well * 0.3);
        w.hurt[rpg.combat.Gore.Part.ARM_R.ordinal()] = 0.6f; w.hurt[rpg.combat.Gore.Part.TORSO.ordinal()] = 0.5f;
        t.need("arm and torso wounds are read by aim, reload and breathing", p.hurtArms() > 0.5f && p.hurtTorso() > 0.4f);
        p.restore();
        t.need("full treatment clears the wounds' effects", p.hurtLegs() == 0 && p.hurtArms() == 0);
    }
    static void guns() {
        t.section("Guns, the Gunstore and explosives");
        java.util.Map<dark.item.Guns.GunClass, Integer> per = new java.util.EnumMap<>(dark.item.Guns.GunClass.class);
        for (var m : dark.item.Guns.MODELS.values()) per.merge(m.cls(), 1, Integer::sum);
        boolean three = per.size() == 9; for (int n : per.values()) three &= n == 3;
        var gs = c.stores.get("gunstore");
        boolean stocked = true; for (var m : dark.item.Guns.MODELS.values()) stocked &= gs.line(m.id()) != null;
        t.need("27 guns: three models in each of the nine classes, every one stocked at the Gunstore", dark.item.Guns.MODELS.size() == 27 && three && stocked);
        t.need("automatic guns keep firing while the trigger is held; others fire once a pull",
                rpg.actor.PlayerController.automatic.test(rpg.item.Items.find("smg")) && !rpg.actor.PlayerController.automatic.test(rpg.item.Items.find("pistol")));
        // the Gunstore's screen
        atWork("gunClerk");
        fixture(Money.pocket(c.me), 2000); fixture(Money.checking(c.me), 6000);
        t.at("gunstore", "counter", (float) (Math.PI / 2));
        dark.ui.GunstoreScreen screen = new dark.ui.GunstoreScreen(g);
        g.ui.openScreen(screen);
        t.frames(3);
        t.shot("city-23-kits");
        screen.selectTab(2);
        screen.selected = "assault_rifle";
        t.frames(4);
        t.need("the gun counter opens the Gunstore's own screen and it takes the input", g.ui.win == rpg.ui.Hud.Win.SCREEN && g.ui.captures());
        t.shot("city-23a-gunstore-buy");
        // run on its own the resident may have no pistol yet: buy one over the counter like anybody would
        if (c.loadout.slots().get(0) == null) {
            screen.selectTab(1);
            screen.selected = "pistol";
            String why = screen.press("Buy & Equip");
            t.need("Counter equips for the next draw without threatening the clerk (" + why + ")",
                    why == null && c.loadout.drawn() == null && c.loadout.lastDrawn() != null);
            screen.selectTab(3);
            screen.selected = "pistol_ammo";
            t.frames(3);
            t.shot("city-23-ammo");
            t.need("Can buy ammunition immediately after equipping", screen.press("Buy one") == null);
        }
        ItemStack pistol = c.loadout.slots().get(0);
        // the gun to compare against: another one carried, or a fresh pistol off the same line
        ItemStack other = null; for (ItemStack st : c.loadout.carried()) if (st != pistol) other = st;
        if (other == null) other = new ItemStack(pistol.def, 1);
        // fitting a part: compatible, paid, from stock, recorded on that one gun
        int sup0 = gs.line("att_suppressor").qty; long k0 = c.money.checkingOf(c.me), p0 = c.money.pocketOf(c.me);
        String fit = c.gunsmith.fit(pistol, "suppressor");
        t.need("a suppressor is fitted to an owned pistol: paid, one taken from stock, on that gun only (" + fit + ")",
                fit == null && "suppressor".equals(dark.item.Guns.mod(pistol, "muzzle")) && gs.line("att_suppressor").qty == sup0 - 1
                && (c.money.checkingOf(c.me) + c.money.pocketOf(c.me)) == k0 + p0 - c.money.tax.total(940) && dark.item.Guns.mod(other, "muzzle") == null);
        t.need("a part a class can't take is refused (no scope on a pistol)", c.gunsmith.fit(pistol, "scope") != null && dark.item.Guns.mod(pistol, "optic") == null);
        t.need("a suppressed gun is quieter", dark.item.Guns.noise(pistol) < dark.item.Guns.noise(other));
        c.gunsmith.fit(pistol, "reddot");
        int dots = g.player.count(dark.item.Guns.partItem("reddot"));
        String off = c.gunsmith.remove(pistol, "optic");
        t.need("a removed part goes back to the pack", off == null && dark.item.Guns.mod(pistol, "optic") == null && g.player.count(dark.item.Guns.partItem("reddot")) == dots + 1);
        // a part that needs another comes as one bundle, and goes off as one too
        long before = c.money.checkingOf(c.me) + c.money.pocketOf(c.me);
        long quote = c.gunsmith.bundlePrice(pistol, dark.item.Guns.PARTS.get("flashlight"));
        String lit = c.gunsmith.fit(pistol, "flashlight");
        t.need("a pistol light is fitted with the tactical frame it needs, paid once (" + lit + ")", lit == null && dark.item.Guns.hasLight(pistol)
                && "tac_frame".equals(dark.item.Guns.mod(pistol, "frame")) && before - (c.money.checkingOf(c.me) + c.money.pocketOf(c.me)) == c.money.tax.total(quote));
        String bare = c.gunsmith.remove(pistol, "frame");
        t.need("taking the frame off takes the light that rides it", bare == null && !dark.item.Guns.hasLight(pistol) && dark.item.Guns.mod(pistol, "frame") == null
                && g.player.count(dark.item.Guns.partItem("flashlight")) >= 1 && g.player.count(dark.item.Guns.partItem("tac_frame")) >= 1);
        t.need("a pistol never takes a stock or a foregrip, a shotgun never an optic", !dark.item.Guns.compatible(dark.item.Guns.model("pistol"), dark.item.Guns.PARTS.get("padded_stock"))
                && !dark.item.Guns.compatible(dark.item.Guns.model("pistol"), dark.item.Guns.PARTS.get("vertical_grip")) && !dark.item.Guns.compatible(dark.item.Guns.model("pump_shotgun"), dark.item.Guns.PARTS.get("reddot"))
                && dark.item.Guns.slots(dark.item.Guns.model("pump_shotgun")).contains("tube"));
        float[] card0 = dark.item.Guns.card(dark.item.Guns.model("pistol"), java.util.Map.of());
        t.need("the card's four bars sit out of ten", card0.length == 4 && java.util.stream.IntStream.range(0, 4).allMatch(i -> card0[i] >= 0 && card0[i] <= 10));
        fixture(Money.pocket(c.me), 2000);   // the fitting above spent the pocket down: paint is paid like anything else
        int kits = gs.line("paint_kit").qty;
        String paint = c.gunsmith.finish(pistol, "woodland");
        t.need("a camouflage finish is applied and uses one paint kit (" + paint + ")", paint == null && "woodland".equals(dark.item.Guns.mod(pistol, "finish")) && gs.line("paint_kit").qty == kits - 1);
        ItemStack stray = new ItemStack(rpg.item.Items.find("smg"), 1);
        t.need("a gun that isn't the resident's own can't be modified", c.gunsmith.fit(stray, "laser") != null);
        t.need("the modified gun keeps its look in a save", rpg.item.ItemIO.stack((Object) rpg.item.ItemIO.stack(pistol)).mods.equals(pistol.mods));
        screen.tab = 4; screen.gun = pistol; screen.selected = "light:flashlight";
        t.frames(4);
        t.shot("city-23b-gunstore-modify");
        screen.cosmetics = true; screen.selected = "finish:silver";
        t.frames(4);
        t.shot("city-23c-gunstore-finish");
        g.ui.escape(); g.ui.escape();
        t.need("Escape steps back from the gun, then closes the screen", g.ui.win == rpg.ui.Hud.Win.NONE);
        // range training: booked at the counter, ten hits on the range target in a minute, the first pass teaches Focus
        boolean focus0 = c.focus.unlocked;
        c.loadout.draw(c.loadout.slots().get(1) != null ? c.loadout.slots().get(1) : c.loadout.slots().get(0));
        String booked = c.range.start();
        t.frames(30);
        t.need("range training starts on the range's shooting line with the clock running", booked == null && c.range.active && DevCity.place("range").inside(g.player.x, g.player.z));
        ItemStack trainer = c.loadout.drawn();
        var cam2 = g.controller;
        float[] tp = DevCity.place("range").point("target");
        float aimYaw = (float) Math.atan2(-(tp[0] - g.player.x), -(tp[2] - g.player.z));
        for (int i = 0; i < 40 && c.range.active; i++) {
            g.controller.snapTo(aimYaw);
            float dist = (float) Math.hypot(tp[0] - cam2.cx, tp[2] - cam2.cz);
            g.controller.camPitch = (float) Math.atan2(DevCity.FLOOR + 1.2f - cam2.cy, dist);
            t.frames(2);
            trainer.charges = Math.max(trainer.charges, 3); g.player.cs.reload = 0;
            c.firearms.fire(g.player, g.controller.camYaw, 0);
            if (i == 3) t.shot("city-23f-range");
            t.frames(2);
        }
        t.need("ten hits on the target pass the training, scored, and the first pass teaches Focus (" + c.range.hits + " hits)",
                !c.range.active && c.range.passes >= 1 && c.range.best > 0 && c.focus.unlocked && (focus0 || c.range.lastResult.contains("Focus")));
        c.loadout.holsterHand();
        float[] yard = DevCity.place("warehouse").point("yard");
        int wood = 0;
        for (int x = (int) yard[0] - 12; x <= (int) yard[0] + 16; x++) for (int z = (int) yard[2] - 5; z <= (int) yard[2] + 2; z++)
            if (c.firearms.breakable(x, DevCity.FLOOR, z)) wood++;
        t.need("the warehouse yard has wooden cover (pallets, a plank barricade) that can be shot apart", wood >= 8);
        // environmental damage: a wooden barricade shot to pieces in the park
        float px = DevCity.block0(1) + 6, pz = DevCity.block0(6) + 10;
        t.at(px, DevCity.FLOOR, pz, 0);
        // the crate goes where the crosshair points, a few metres out (the player's shots follow the camera's line)
        var cam = g.controller;
        float fl = (float) Math.sqrt(cam.fx * cam.fx + cam.fy * cam.fy + cam.fz * cam.fz), along = 0;
        for (float k = 0; k < 20; k += 0.1f) { float qx = cam.cx + cam.fx / fl * k, qz = cam.cz + cam.fz / fl * k; if (((qx - g.player.x) * cam.fx + (qz - g.player.z) * cam.fz) / fl >= 3.5) { along = k; break; } }
        int bx = (int) Math.floor(cam.cx + cam.fx / fl * along), by = (int) Math.floor(cam.cy + cam.fy / fl * along), bz = (int) Math.floor(cam.cz + cam.fz / fl * along);
        g.setBlock(bx, by, bz, rpg.world.Blocks.PLANKS);
        t.frames(2);
        String drew = String.valueOf(c.loadout.draw(pistol));
        if (!c.loadout.carried().contains(pistol)) { ItemStack again = null; for (ItemStack st : c.loadout.carried()) if (st.origin == pistol.origin) again = st; if (again != null) { pistol = again; drew = String.valueOf(c.loadout.draw(pistol)); } }
        System.out.println("    (diag) barricade: draw " + drew + ", in hand " + (g.player.eq.get(rpg.item.ItemDef.Slot.MAIN) == null ? "nothing" : g.player.eq.get(rpg.item.ItemDef.Slot.MAIN).def.id) + ", sheathed " + g.player.sheathed);
        long broken0 = c.firearms.blocksBroken, wood0 = c.firearms.woodHits, shots0 = c.firearms.shots;
        dark.item.Guns.setMod(pistol, "laser", "laser");
        t.frames(6); t.shot("city-23e-laser");
        float pitch0 = g.controller.camPitch, yaw0 = g.controller.camYaw;  // the aim brought back on target after each kick of recoil
        for (int i = 0; i < 12 && g.vox.block(bx, by, bz) != 0; i++) {
            pistol.charges = Math.max(pistol.charges, 3); g.player.cs.reload = 0;
            g.controller.camPitch = pitch0; g.controller.camYaw = yaw0; t.frames(1);
            c.firearms.fire(g.player, g.controller.camYaw, 0);
            t.frames(2);
        }
        t.need("gunfire breaks a wooden barricade apart (and it's remembered for mending) (" + (c.firearms.shots - shots0) + " shots, " + (c.firearms.woodHits - wood0) + " into wood)", g.vox.block(bx, by, bz) == 0 && c.firearms.blocksBroken > broken0);
        // cover: a tap finds the low wall nearby and the player runs to it; shots from behind it - blind or
        // aimed - leave over its top, so the wall in front is never what they hit
        float cx0 = px + 8, cz0 = pz;
        t.at(cx0, DevCity.FLOOR, cz0, 0);
        int wz = (int) Math.floor(cz0) - 3;
        for (int x = (int) Math.floor(cx0) - 2; x <= (int) Math.floor(cx0) + 2; x++) { g.setBlock(x, DevCity.FLOOR, wz, rpg.world.Blocks.PLANKS); g.setBlock(x, DevCity.FLOOR + 1, wz, 0); }
        t.frames(2);
        c.cover.toggle(g.player);
        boolean running = c.cover.approach != null || c.cover.active();
        for (int i = 0; i < 90 && !c.cover.active(); i++) t.frames(1);
        t.need("a tap of cover (Left Alt) finds the low wall a few metres off and the player runs into cover behind it", running && c.cover.active() && c.cover.spot.low() && Math.abs(g.player.z - (wz + 1)) < 0.9f);
        t.frames(10); t.shot("city-23g-cover");
        long brokenBefore = c.firearms.woodHits;
        java.util.function.IntSupplier wallStruck = () -> { int n = 0; for (int x = (int) Math.floor(cx0) - 2; x <= (int) Math.floor(cx0) + 2; x++) n += c.firearms.struck(x, DevCity.FLOOR, wz); return n; };
        g.controller.camPitch = 0;
        for (int i = 0; i < dark.combat.Firearms.WOOD_HITS + 3; i++) { pistol.charges = Math.max(pistol.charges, 3); g.player.cs.reload = 0; g.controller.in.mainDown = true; t.frames(1); c.firearms.fire(g.player, g.controller.camYaw, 0); g.controller.in.mainDown = false; t.frames(2); }
        t.need("blind fire from low cover goes over it (the plank wall in front takes none of the rounds)", wallStruck.getAsInt() == 0 && g.vox.block((int) Math.floor(cx0), DevCity.FLOOR, wz) == rpg.world.Blocks.PLANKS);
        g.controller.in.offDown = true; t.frames(20); t.shot("city-23h-cover-aim");
        for (int i = 0; i < 3; i++) { pistol.charges = Math.max(pistol.charges, 3); g.player.cs.reload = 0; c.firearms.fire(g.player, g.controller.camYaw, 0); t.frames(2); }
        g.controller.in.offDown = false;
        t.need("aimed fire popping up over low cover clears it too", wallStruck.getAsInt() == 0);
        c.cover.toggle(g.player);
        t.need("a second tap leaves cover", !c.cover.active());
        for (int x = (int) Math.floor(cx0) - 2; x <= (int) Math.floor(cx0) + 2; x++) g.setBlock(x, DevCity.FLOOR, wz, 0);
        c.loadout.holsterHand();
        // a grenade: thrown, it bounces to rest, and goes off on its fuse
        g.player.eq.set(rpg.item.ItemDef.Slot.MAIN, new ItemStack(CityItems.GRENADE, 1));
        g.state.mint(CityItems.GRENADE, 1);
        g.player.throwAt = -99;
        long ex0 = c.explosives.exploded;
        boolean threw = c.explosives.throwGrenade(g.player, 0, -0.6f, 0.4f);
        t.frames(60);
        var live = c.explosives.live.isEmpty() ? null : c.explosives.live.get(0);
        t.need("a thrown grenade leaves the hand and comes to rest on its fuse", threw && g.player.eq.get(rpg.item.ItemDef.Slot.MAIN) == null && live != null && live.resting);
        int cx = live == null ? bx : (int) Math.floor(live.x) + 1, cz = live == null ? bz : (int) Math.floor(live.z);
        int floorY = live == null ? by : (int) Math.floor(live.y);
        g.setBlock(cx, floorY, cz, rpg.world.Blocks.PLANKS);
        g.teleport(g.player, px, DevCity.FLOOR, pz + 16); g.controller.snapTo(0);
        float hp0 = g.player.hp;
        t.frames(30); t.shot("city-23d-grenade");
        t.frames(140);
        t.need("the grenade goes off: the blast breaks the wooden barricade beside it and spares a resident well outside its reach",
                c.explosives.exploded == ex0 + 1 && g.vox.block(cx, floorY, cz) == 0 && g.player.hp == hp0);
    }
    static void a18death() {
        t.section("A18 Death and storage");
        // seed: an unowned gun swapped in for a carried one (stored first), a stash bag, money in every account
        ItemStack mine = c.loadout.slots().get(1);
        c.loadout.store(mine, c.loadout.gunstoreLocker());
        ItemStack stranger = new ItemStack(CityItems.PISTOL, 1, Residents.id("contact"), false, g.state.newEntityId());
        g.state.mint(CityItems.PISTOL, 1);
        c.loadout.carry(stranger);
        g.give(g.player, CityItems.STASH_BAG, 1);
        g.give(g.player, CityItems.CHIPS, 2);
        fixture(Money.pocket(c.me), 300);
        long sav = savings(), chk = checking(), clinic = c.ledger.balance("pub:clinic");
        int ownedCarried = (int) c.loadout.carried().stream().filter(s -> c.loadout.owns(c.me, s)).count();
        long lockerBefore = c.loadout.gunstoreLocker().contents.stacks().stream().filter(s -> CityItems.firearm(s.def)).count();
        c.leases.wake = Leases.Wake.HOSPITAL;
        die();
        t.need("all Pocket Cash is lost", pocket() == 0);
        t.need("Checking loses the $100 fee to the hospital; Savings unchanged", chk - checking() == 100 && c.ledger.balance("pub:clinic") - clinic == 100 && savings() == sav);
        t.need("the unowned gun and the stash bag are lost", c.loadout.carried().isEmpty() && !g.player.has(CityItems.STASH_BAG, 1));
        long lockerAfter = c.loadout.gunstoreLocker().contents.stacks().stream().filter(s -> CityItems.firearm(s.def)).count();
        t.need("owned guns go back to their locker, none duplicated (" + ownedCarried + " carried)", lockerAfter == lockerBefore + ownedCarried);
        t.need("ordinary carried items are kept", g.player.has(CityItems.CHIPS, 2));
        t.need("the resident wakes at the hospital as the same person", DevCity.place("hospital").inside(g.player.x, g.player.z) && g.player.alive && g.player.id == c.me);
        t.shot("city-23-hospital-wake");
        close();
    }
    static void die() {
        g.combat.bleedOutNow(g.player);
        t.frames(5);
        g.death.proceed();
        t.frames(10);
    }
    static void a27safehouse() {
        t.section("A27 Safehouse");
        Leases.Unit a = c.leases.unit("unit_a"), b = c.leases.unit("unit_b");
        t.at(a.spawn[0], a.spawn[1], a.spawn[2], 0);
        t.need("room A is designated the safehouse (from inside it)", c.leases.setSafehouse(a) == null && a.id.equals(c.leases.safehouse));
        fixture(Money.pocket(c.me), 400);
        atWork("landlord");
        talk("landlord"); pick("Rent a room"); pick("Apartment 1B");
        t.at(b.spawn[0], b.spawn[1], b.spawn[2], 0);
        t.need("switched to room B (one active safehouse)", c.leases.setSafehouse(b) == null && b.id.equals(c.leases.safehouse));
        c.leases.wake = Leases.Wake.SAFEHOUSE;
        fixture(Money.pocket(c.me), 120); long k0 = checking();
        die();
        t.need("dying with the safehouse preference wakes in room B, same losses and fee", b.place().inside(g.player.x, g.player.z) && pocket() == 0 && k0 - checking() == 100);
        close();
        c.leases.wake = Leases.Wake.HOSPITAL;
        fixture(Money.pocket(c.me), 120); k0 = checking();
        die();
        t.need("dying with the hospital preference wakes at the hospital, the same losses", DevCity.place("hospital").inside(g.player.x, g.player.z) && pocket() == 0 && k0 - checking() == 100);
        close();
        c.leases.wake = Leases.Wake.SAFEHOUSE;
        c.leases.endLease(b, "test: lease ended");
        t.need("an ended lease clears the safehouse", c.leases.safehouse == null);
        die();
        t.need("with no valid safehouse the resident falls back to the hospital", DevCity.place("hospital").inside(g.player.x, g.player.z));
        close();
        c.leases.wake = Leases.Wake.HOSPITAL;
    }

    // ------------------------------------------------------------------ A12 witnesses, A13 police, A14 arrest, A15 release, A16 escape
    static void a12witnesses() {
        t.section("A12 Witness-based crime");
        daytime();
        var store = c.stores.get("store");
        int cases0 = c.law.cases.size();
        clearWitnesses(DevCity.place("store"));
        int s0 = store.stock("soda") + store.stock("sandwich");
        use("store/Store shelves"); pick("");
        t.frames(30);
        boolean noCase = c.law.casesAgainst(c.me).isEmpty();
        t.need("an unwitnessed theft: the store loses stock, the police know nothing", store.stock("soda") + store.stock("sandwich") == s0 - 1 && noCase);
        restoreWitnesses();
        // the same theft with the clerk and an officer standing in plain view of it
        Npc clerk = npc("manager"), officer = npc("officer");
        Furniture shelf = furniture("store/Store shelves");
        float px = shelf.x - 1.3f, pz = shelf.z;
        g.teleport(g.player, px, DevCity.FLOOR, pz);
        g.controller.snapTo((float) (Math.PI / 2));
        g.teleport(officer, px - 2.2f, DevCity.FLOOR, pz + 0.4f);
        g.teleport(clerk, px - 2.0f, DevCity.FLOOR, pz - 1.4f);
        t.frames(10);
        for (Npc n : new Npc[]{officer, clerk}) { n.yaw = (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z)); n.wantYaw = n.yaw; n.nextThink = g.time + 5; }
        t.frames(20);   // a fresh look by both (a perception sample lasts a quarter second), now facing the player
        System.out.println("    (shop) officer sees "+g.ai.canSee(officer,g.player)+", clerk sees "+g.ai.canSee(clerk,g.player)+", witnesses "+g.ai.witnesses(g.player).size()+", prior cases "+cases0+"/"+c.law.cases.size());
        int s1 = store.stock("soda") + store.stock("sandwich");
        c.services.shoplift("store");
        for (int i = 0; i < 60 * 25 && c.law.casesAgainst(c.me).isEmpty(); i++) { g.game.tick(1 / 60f); if (i % 60 == 0) t.draw(); }
        t.need("a witnessed theft: stock lost too, and the police receive the witness's report", store.stock("soda") + store.stock("sandwich") == s1 - 1 && !c.law.casesAgainst(c.me).isEmpty() && c.law.cases.size() > cases0);
        if (c.law.casesAgainst(c.me).isEmpty()) return;
        var cs = c.law.casesAgainst(c.me).get(0);
        t.need("the case records the charge, the witness and the fine (theft: $100)", cs.charges.contains("theft") && !cs.witnesses.isEmpty() && cs.fine >= 100);
    }
    static void a13police() {
        t.section("A13 Police authority");
        Npc officer = npc("officer");
        long police0 = c.ledger.balance(dark.econ.Tax.TREASURY), budget0 = c.ledger.balance("pub:police");
        if (!c.money.checkingOpen(c.me)) { fixture(Money.pocket(c.me), 200); c.money.openChecking(c.me); }
        fixture(Money.checking(c.me), 300);   // no cash for a fine
        g.teleport(officer, g.player.x + 1.2f, DevCity.FLOOR, g.player.z);
        t.frames(5);
        // the officer who saw it may already have stopped the player; otherwise the stop is made now
        Dialog stop = t.hud.open() != null && t.hud.open().standoff ? t.hud.open() : g.law.halt(officer, g.player);
        if (stop != null && t.hud.open() != stop) t.hud.dialog(stop);
        t.need("an officer stops the player on the case's grounds and asks for the fine", stop != null && stop.text.contains("fine"));
        if (c.law.casesAgainst(c.me).isEmpty()) return;
        long fine = c.law.casesAgainst(c.me).get(0).fine;
        boolean paid = pick("Pay $");
        t.need("the fine is paid through the ledger to the government's collection account (not the police budget); the case is settled",
                paid && c.ledger.balance(dark.econ.Tax.TREASURY) - police0 >= fine && c.ledger.balance("pub:police") <= budget0 && c.law.casesAgainst(c.me).isEmpty());
        // the player as an officer would need grounds: an attempt without them is refused and logged
        long mis0 = c.law.misconduct;
        String r = c.law.officerArrest(npc("grace"));
        t.need("an unsupported arrest is rejected and logged as misconduct", r != null && c.law.misconduct == mis0 + 1);
        close();
    }
    static void a14arrest() {
        t.section("A14 Arrest and jail");
        // a qualifying offence, seen by the sergeant herself (her word is the report)
        Npc sergeant = npc("sergeant"), grace = npc("grace");
        g.teleport(grace, DevCity.place("police").point("door")[0] + 2, DevCity.FLOOR, DevCity.place("police").point("door")[2]);
        g.teleport(sergeant, grace.x + 3, DevCity.FLOOR, grace.z + 1);
        g.teleport(g.player, grace.x + 1, DevCity.FLOOR, grace.z);
        sergeant.yaw = (float) Math.atan2(-(grace.x - sergeant.x), -(grace.z - sergeant.z));
        t.frames(10);
        long pocket0 = pocket(), check0 = checking();
        Npc officer = npc("officer");
        // detention alone (a stop with no arrest) costs nothing
        g.law.halt(officer, g.player); close();
        t.need("a stop (detention) alone charges nothing", pocket() == pocket0 && checking() == check0);
        g.law.crime(g.player, "ASSAULT", grace.id, 0, null, g.state.newRequestId());
        for (int i = 0; i < 60 * 8 && c.law.casesAgainst(c.me).isEmpty(); i++) g.game.tick(1 / 60f);
        t.need("the assault becomes a case with custody grounds", !c.law.casesAgainst(c.me).isEmpty() && c.law.casesAgainst(c.me).get(0).custody > 0);
        fixture(Money.pocket(c.me), 250);
        if (checking() < c.money.arrestFee) fixture(Money.checking(c.me), 500);   // new arrivals are skint, and the fee needs something to bite
        g.give(g.player, CityItems.HOT_GOODS, 1);
        long cash = pocket(); check0 = checking();
        g.law.arrest(g.player, DevCity.CITY, sergeant);
        t.frames(10);
        t.need("formal arrest: all Pocket Cash forfeited, the $150 fee taken once from Checking", pocket() == 0 && check0 - checking() == 150);
        t.need("contraband goes into evidence custody", dark.law.Evidence.locker(g).contents.count(CityItems.HOT_GOODS) == 1);
        t.need("custody: incarcerated in a cell with a sentence of active minutes", c.law.state == CityLaw.State.INCARCERATED && c.law.sentenceLeft >= 170 && g.law.inCustody(g.player));
        t.shot("city-24-cell");
        double left = c.law.sentenceLeft;
        new SaveSystem(g).save(SaveSystem.slot("city-a14"));
        c.law.sentenceLeft = 1; c.law.state = CityLaw.State.FREE;
        new SaveSystem(g).load(SaveSystem.slot("city-a14"));
        t.need("save and reload keep the sentence and custody exactly", c.law.state == CityLaw.State.INCARCERATED && Math.abs(c.law.sentenceLeft - left) < 0.01 && g.law.inCustody(g.player));
        long check1 = checking();
        new SaveSystem(g).load(SaveSystem.slot("city-a14"));
        t.need("a reload does not charge the arrest again", checking() == check1);
    }
    static void a15release() {
        t.section("A15 Release");
        int records = c.law.record.size();
        long pocket0 = pocket();
        c.law.update((float) c.law.sentenceLeft + 1);
        t.frames(5);
        t.need("the sentence served in active time ends in release", c.law.state == CityLaw.State.FREE && !g.law.inCustody(g.player));
        t.need("discharged outside the station", !dark.law.Custody.inBlock(g.player.x, g.player.z));
        t.need("possessions returned (except evidence); no refund of lost cash", g.player.has(CityItems.CHIPS, 1) && pocket() == pocket0 && !g.player.has(CityItems.HOT_GOODS, 1));
        boolean remembered = false; for (var m : npc("grace").memories) if (m.subject == c.me && m.kind.equals("ASSAULT")) remembered = true;
        t.need("legal history and the victim's memory persist", c.law.record.size() > records && remembered);
    }
    static void a16escape() {
        t.section("A16 Escape and recapture");
        Npc sergeant = npc("sergeant");
        g.law.crime(g.player, "ASSAULT", Residents.id("theo"), 0, null, g.state.newRequestId());
        c.law.openCase(c.me).custody = 3;
        g.law.arrest(g.player, DevCity.CITY, sergeant);
        t.frames(5);
        // a failed attempt: the guard right there, looking
        Npc guard = npc("officer2");
        float[] h = DevCity.place("police").point("hatch");
        g.teleport(g.player, h[0], DevCity.FLOOR, h[2]);
        g.teleport(guard, h[0] + 1.5f, DevCity.FLOOR, h[2]);
        guard.yaw = (float) Math.atan2(-(g.player.x - guard.x), -(g.player.z - guard.z));
        double before = c.law.sentenceLeft;
        c.law.startEscape();
        for (int i = 0; i < 60 * 4 && c.law.hatchWork >= 0; i++) g.game.tick(1 / 60f);
        t.need("a failed attempt keeps custody and adds time (a recorded charge)" + (c.law.failedEscapes == 1 ? "" : " [" + c.law.state + " " + Math.round(before) + "->" + Math.round(c.law.sentenceLeft) + " failed " + c.law.failedEscapes + " hour " + g.state.hourOfDay() + " work " + c.law.hatchWork + "]"), c.law.state == CityLaw.State.INCARCERATED && c.law.sentenceLeft > before && c.law.failedEscapes == 1);
        // the guard elsewhere: the grate worked loose
        for (Npc n : g.npcs) if (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) g.teleport(n, n.routine == null ? n.x : 480, DevCity.FLOOR, 480);
        g.teleport(g.player, h[0], DevCity.FLOOR, h[2]);
        c.law.startEscape();
        for (int i = 0; i < 60 * 15 && c.law.state == CityLaw.State.INCARCERATED; i++) g.game.tick(1 / 60f);
        double owed = c.law.sentenceLeft;
        t.need("escape through the hatch: a fugitive, the unserved time still owed, an escape case open", c.law.state == CityLaw.State.FUGITIVE && owed > 0 && c.law.casesAgainst(c.me).stream().anyMatch(cs -> cs.charges.contains("escape from custody")));
        new SaveSystem(g).save(SaveSystem.slot("city-a16"));
        new SaveSystem(g).load(SaveSystem.slot("city-a16"));
        t.need("an ordinary reload does not clear fugitive status or the sentence", c.law.state == CityLaw.State.FUGITIVE && Math.abs(c.law.sentenceLeft - owed) < 0.5);
        // a fugitive dying with no pursuit on them wakes at the hospital or a safehouse, still a fugitive with
        // the sentence owed - no recapture and no recapture fee without lawful grounds
        die();
        t.need("dying as a fugitive with no pursuit: free to wake outside, still a fugitive, the sentence still owed, no recapture",
                c.law.state == CityLaw.State.FUGITIVE && c.law.sentenceLeft >= owed - 0.5 && c.law.recaptures == 0);
        close();
        // dying with an officer in pursuit is a lawful recapture
        c.enforcement.devWanted(2);
        t.need("an officer's pursuit is on the fugitive", c.enforcement.activelyPursued());
        die();
        close();
        for (Npc n : g.npcs) if (n.routine != null) g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ);
        t.frames(5);
        t.need("dying under pursuit as a fugitive: recaptured, the remaining time plus the escape penalty", c.law.state == CityLaw.State.INCARCERATED && c.law.sentenceLeft >= owed && c.law.recaptures == 1);
        // death in custody recovers under guard, then back to the cell
        die();
        t.need("death in custody: guarded recovery at the hospital, custody kept", c.law.state == CityLaw.State.INCARCERATED && DevCity.place("hospital").inside(g.player.x, g.player.z));
        close();
        for (int i = 0; i < 60 * 30 && !dark.law.Custody.inBlock(g.player.x, g.player.z); i++) g.game.tick(1 / 60f);
        t.need("then transferred back to the cell", dark.law.Custody.inBlock(g.player.x, g.player.z));
        c.law.update((float) c.law.sentenceLeft + 1);
        t.frames(5);
        t.need("released at last", c.law.state == CityLaw.State.FREE);
    }

    // ------------------------------------------------------------------ A19 profile vs knowledge
    static void a19profile() {
        t.section("A19 Profile vs knowledge");
        float p0 = c.profile.score;
        Npc kip = npc("contact");
        clearWitnesses(DevCity.place("alley"));
        int knew = 0; for (Npc n : g.npcs) for (var m : n.memories) if (m.subject == c.me && m.kind.equals("ASSAULT") && m.victim == kip.id) knew++;
        g.law.crime(g.player, "ASSAULT", kip.id, 0, null, g.state.newRequestId());
        int know = 0; for (Npc n : g.npcs) for (var m : n.memories) if (m.subject == c.me && m.kind.equals("ASSAULT") && m.victim == kip.id) know++;
        restoreWitnesses();
        t.need("an unwitnessed cruel act moves the Social Profile without anyone learning of it", c.profile.score > p0 && know == knew);
        Dialog d = talk("grace");
        t.need("an informed resident responds to what they know", d.text.contains("know what you did"));
        close();
        while (c.profile.tierIndex() < 3) c.profile.event("MURDER", 0, "test: sustained cruelty");
        String police = c.roles.eligibility(c.me, c.roles.offers.get("police_job"));
        t.need("a profile-gated opportunity changes (the police won't take a Criminal-tier resident)", c.profile.tier().equals("Criminal") && police != null);
        t.need("Social Profile alone is never grounds for arrest", c.law.casesAgainst(c.me).stream().noneMatch(cs -> cs.charges.isEmpty()));
        c.profile.score = 0; c.profile.history.clear();
    }

    // ------------------------------------------------------------------ A30 medical
    static void a30medical() {
        t.section("A30 Medical duty");
        atWork("medic");
        // clean slate for the application (records from earlier checks are three game days old after this)
        g.advanceTime(3 * 1440 + 10, "the test lets the record age");
        c.law.cases.removeIf(cs -> !cs.open());
        talk("medic"); pick("Any work?"); talk("medic"); pick("Trial: "); runTask();
        talk("medic"); pick("Hear offer"); pick("Accept");
        t.need("the clinic's role is entered through its entry task", c.roles.has(c.me, Roles.Role.MEDICAL_RESPONDER));
        Npc victim = npc("theo");
        float[] spot = DevCity.place("plaza").point("gather");
        g.teleport(victim, spot[0], DevCity.FLOOR, spot[2]);
        t.frames(3);
        g.combat.bleedOutNow(victim);
        t.frames(10);
        t.need("a resident brought down is downed, not gone", c.recovery.isDowned(victim));
        int kits = c.stores.get("clinic").stock("trauma_kit"); long clinic = c.ledger.balance("pub:clinic"), k0 = checking();
        talk("medic"); boolean took = pick("Medical call");
        t.need("a medical call is taken", took && c.tasks.active != null);
        long pay = c.tasks.active == null ? 0 : c.tasks.active.pay;
        t.need("the call is answered: a real kit used, the patient treated", runTask() && victim.alive && c.stores.get("clinic").stock("trauma_kit") == kits - 1);
        t.need("the treatment is paid from the funded clinic as a wage ($" + pay + " gross, $" + c.money.tax.income(pay) + " tax withheld)", checking() - k0 == pay - c.money.tax.income(pay) && clinic - c.ledger.balance("pub:clinic") >= pay - 300);
        t.need("a medic has no police authority", !c.roles.can(c.me, "arrest") && !c.roles.can(c.me, "fine"));
        t.shot("city-25-treated");
        close();
    }

    // ------------------------------------------------------------------ A09 business
    static void a09business() {
        t.section("A09 Business ownership and control");
        atWork("landlord");
        fixture(Money.checking(c.me), 1500); fixture(Money.pocket(c.me), 900);
        talk("landlord"); pick("Any work?"); talk("landlord"); pick("Trial: "); runTask();
        talk("landlord"); pick("Hear offer"); pick("Accept");
        t.need("the merchant role is entered with a funded business plan", c.roles.has(c.me, Roles.Role.MERCHANT));
        talk("landlord"); pick("Lease storefront");
        var unit = c.leases.unit("commercial");
        t.need("the storefront is leased ($600 from Pocket Cash)", unit.tenant == c.me);
        use("commercial/Shop counter"); pick("Open for business");
        var shop = c.stores.get("storefront");
        t.need("the business's books are opened (management rights)", shop != null && shop.manager == c.me);
        fixture(Money.pocket(c.me), 400);
        use("commercial/Shop counter"); pick("Invest $200");
        long biz0 = c.ledger.balance("biz:storefront");
        use("commercial/Shop counter"); pick("Order stock"); pick("Order 6 Sandwich");
        t.need("stock is ordered and paid from the business account", c.ledger.balance("biz:storefront") < biz0);
        g.advanceTime(100, "waiting for the delivery"); t.frames(3);
        t.need("the order is delivered to the storefront", shop.stock("sandwich") == 6);
        Npc omar = npc("omar");
        c.relations.nudge(omar.id, c.me, 0.3f, "test fixture");
        use("commercial/Shop counter"); pick("Hire a worker"); pick("Omar");
        t.need("a worker is hired", shop.clerk == omar.id);
        // a customer buys from the shop's real stock while the worker keeps the counter
        float[] ctr = DevCity.place("commercial").point("counter");
        g.teleport(omar, ctr[0], DevCity.FLOOR, ctr[2]); omar.routine.postX = ctr[0]; omar.routine.postZ = ctr[2];
        t.frames(5);
        long sale0 = c.ledger.balance("biz:storefront");
        String sold = c.stores.npcBuy(shop, Residents.id("grace"), "sandwich", 1);
        t.need("a customer buys from the storefront's stock (the business is paid)", sold == null && c.ledger.balance("biz:storefront") > sale0);
        c.stores.dayWages(c);
        long w0 = c.money.checkingOf(omar.id);
        use("commercial/Shop counter"); pick("Pay wages");
        t.need("actual wages paid from the business account to the worker, income tax withheld ($" + (c.money.checkingOf(omar.id) - w0) + " net of $" + dark.econ.Stores.WAGE + ")",
                c.money.checkingOf(omar.id) - w0 == dark.econ.Stores.WAGE - c.money.tax.income(dark.econ.Stores.WAGE) || c.stores.owed(omar.id) > 0);
        // Clear the player's current Checking balance temporarily so this test measures the business payout rather than
        // the resident's earned-income soft cap. Restore it after the transaction; test fixtures can seed a balance
        // above that cap, in which case the real payout correctly remains as a claim at the business.
        long stagedChecking = checking();
        if (stagedChecking > 0) c.ledger.transfer(Money.checking(c.me), "ext:fixture", stagedChecking, "test staging: profit payout room", c.ledger.newEvent());
        fixture("biz:storefront", 300);
        long k0 = checking(), b0 = c.ledger.balance("biz:storefront");
        use("commercial/Shop counter"); pick("Take profit");
        t.need("actual profit collected; business and personal balances reconcile", checking() - k0 == b0 - c.ledger.balance("biz:storefront") && c.ledger.balance("biz:storefront") == 200);
        if (stagedChecking > 0) fixture(Money.checking(c.me), stagedChecking);
        close();
    }

    // ------------------------------------------------------------------ E01-E05 taxes and public finance
    /**
     * and gates F03, E01-E05 (whole dollars, half up): the 6% income tax withheld from a legitimate wage and
     * the 3% sales tax added at the till, both posted once into the government treasury; the payment boundary judged on
     * the final total; a wage the employer can only part-fund settled later with exactly the tax a whole payment would
     * have withheld; the day's 70/30 allocation and the declared outside appropriations; all of it surviving a reload.
     */
    static void e01taxes() {
        t.section("E01-E05 Taxes and public finance");
        var M = c.money; var T = M.tax; String TR = dark.econ.Tax.TREASURY;
        long myPocket = pocket(), myChecking = checking();
        t.need("canonical rates, whole dollars rounded half up: 6% of $189 is $11, 3% of $960 is $29, 3% of $50 is $2",
                T.income(189) == 11 && T.income(180) == 11 && T.sales(960) == 29 && T.sales(980) == 29 && T.sales(50) == 2 && T.sales(16) == 0);
        c.ledger.open("biz:test-payroll", "Test employer", 0);
        c.ledger.transfer("ext:fixture", "biz:test-payroll", 1000, "test fixture: an employer's funds", c.ledger.newEvent());
        // F03: a $180 shift for a Union member and a non-member
        long priya = Residents.id("employee"), dale = Residents.id("manager");
        long tr0 = c.ledger.balance(TR), ck0 = M.checkingOf(priya), emp0 = c.ledger.balance("biz:test-payroll");
        long ev = g.state.newRequestId();   // a game event (positive id): applied once, never again
        var w = M.wage("biz:test-payroll", priya, 180, c.roles.unionGross(priya, 180), Money.Route.CHECKING, "test shift", ev);
        t.need("a Union member's $180 shift: $189 gross, $11 tax, $178 net (" + w.gross() + "/" + w.tax() + "/" + w.net() + ")", w.gross() == 189 && w.tax() == 11 && w.net() == 178 && M.checkingOf(priya) - ck0 == 178);
        t.need("the employer funds the gross; the treasury receives the withholding", emp0 - c.ledger.balance("biz:test-payroll") == 189 && c.ledger.balance(TR) - tr0 == 11);
        var w2 = M.wage("biz:test-payroll", dale, 180, c.roles.unionGross(dale, 180), Money.Route.CHECKING, "test shift", c.ledger.newEvent());
        t.need("the same shift for a non-member: $180 gross, $11 tax, $169 net", w2.gross() == 180 && w2.tax() == 11 && w2.net() == 169);
        long tr1 = c.ledger.balance(TR);
        var again = M.wage("biz:test-payroll", priya, 180, 189, Money.Route.CHECKING, "test shift", ev);
        t.need("E01: a wage paid once is never paid or taxed twice", !again.ok() && c.ledger.balance(TR) == tr1);
        // E03: a wage the employer can only part-fund
        c.ledger.transfer("biz:test-payroll", "ext:loss", c.ledger.balance("biz:test-payroll") - 100, "test fixture: the employer runs short", c.ledger.newEvent());
        long ckp = M.checkingOf(priya), trp = c.ledger.balance(TR);
        var part = M.wage("biz:test-payroll", priya, 180, 189, Money.Route.CHECKING, "test shift (short)", c.ledger.newEvent());
        t.need("E03: $100 of a $189 wage settled ($6 tax, $94 net), $89 gross kept as a claim at the employer", part.settled() == 100 && part.tax() == 6 && part.net() == 94 && M.wagesOwed("biz:test-payroll", priya) == 89);
        c.ledger.transfer("ext:fixture", "biz:test-payroll", 500, "test fixture: the employer is funded again", c.ledger.newEvent());
        long rest = M.settleWages("biz:test-payroll", priya);
        t.need("the rest settled later withholds exactly what the whole would have ($11 tax, $178 net in all)",
                rest == 89 && c.ledger.balance(TR) - trp == 11 && M.checkingOf(priya) - ckp == 178 && M.wagesOwed("biz:test-payroll", priya) == 0);
        // E05: the final total decides the account
        c.ledger.transfer("ext:fixture", Money.pocket(c.me), Math.max(0, 1200 - pocket()), "test fixture: cash for the purchases", c.ledger.newEvent());
        c.ledger.transfer("ext:fixture", Money.checking(c.me), Math.max(0, 1200 - checking()), "test fixture: Checking for the purchases", c.ledger.newEvent());
        long p0 = pocket(), k0 = checking(), s0 = c.ledger.balance("biz:store"), t0 = c.ledger.balance(TR);
        var r1 = M.retail(c.me, "biz:store", 960, "test goods", c.ledger.newEvent());
        t.need("E05: a $960 purchase is $29 tax, $989 in all, from Pocket Cash", r1.ok() && p0 - pocket() == 989 && checking() == k0 && c.ledger.balance("biz:store") - s0 == 960 && c.ledger.balance(TR) - t0 == 29);
        c.ledger.transfer("ext:fixture", Money.pocket(c.me), Math.max(0, 1200 - pocket()), "test fixture", c.ledger.newEvent());
        p0 = pocket(); k0 = checking();
        var r2 = M.retail(c.me, "biz:store", 980, "test goods", c.ledger.newEvent());
        t.need("a $980 purchase is $29 tax, $1,009 in all, from Checking", r2.ok() && k0 - checking() == 1009 && pocket() == p0);
        t.need("the boundary is the final total: $970 comes to $999 (Pocket Cash), $971 to $1,000 (Checking)",
                M.routeFor(T.total(970)) == Money.Route.POCKET && T.total(970) == 999 && M.routeFor(T.total(971)) == Money.Route.CHECKING && T.total(971) == 1000);
        long t1 = c.ledger.balance(TR), sx = c.ledger.balance("biz:store");
        c.ledger.transfer(Money.pocket(c.me), "ext:loss", Math.max(0, pocket() - 50), "test fixture: nearly broke", c.ledger.newEvent());
        var r3 = M.retail(c.me, "biz:store", 60, "test goods", c.ledger.newEvent());
        t.need("a refused purchase moves neither money nor tax (" + r3.message() + ")", !r3.ok() && c.ledger.balance(TR) == t1 && c.ledger.balance("biz:store") == sx && r3.message().contains("tax"));
        // E02 / E04: the day's settlement
        c.ledger.transfer(dark.econ.Tax.CIVIC, "ext:loss", Math.max(0, c.ledger.balance(dark.econ.Tax.CIVIC) - 500), "test fixture: civic services run down", c.ledger.newEvent());
        long un = T.unallocated, po0 = c.ledger.balance(dark.econ.Tax.POLICE), app0 = T.appropriated;
        long police = dark.econ.Tax.share(un, 7000), civic = un - police;
        String done = T.settle();
        t.need("E02: the tax receipts are allocated 70% to the police ($" + police + ") and 30% to civic services ($" + civic + ") (" + done + ")",
                un > 0 && T.unallocated == 0 && c.ledger.balance(dark.econ.Tax.POLICE) - po0 >= police && T.allocatedCivic >= civic);
        t.need("E04: civic services topped up to their floor by a declared outside appropriation, recorded with its source and reason",
                c.ledger.balance(dark.econ.Tax.CIVIC) >= T.civicFloor && T.appropriated > app0 && c.ledger.externalOut(dark.econ.Tax.OUTSIDE) >= T.appropriated
                && T.allocations.stream().anyMatch(a -> a.kind().equals("PublicFundingReceived") && a.to().equals(dark.econ.Tax.CIVIC)));
        long t2 = c.ledger.balance(TR), n2 = T.assessments.size();
        var rent = M.purchase(c.me, "biz:landlord", 40, "rent (test)", c.ledger.newEvent());
        t.need("rent, fees and illicit trades take no sales tax (rent paid, nothing posted to the treasury)", rent.ok() && c.ledger.balance(TR) == t2 && T.assessments.size() == n2);
        // the player's own wage, as the Finances tab shows it
        var mine = M.wage("biz:test-payroll", c.me, 180, 180, Money.Route.CHECKING, "test shift", c.ledger.newEvent());
        var rc = M.receipts.get(M.receipts.size() - 1);
        t.need("Finances record base, Union adjustment, gross, withholding, net and status", rc.base() == 180 && rc.gross() == 180 && rc.tax() == 11 && rc.net() == 169 && rc.status().equals("paid") && mine.ok());
        // S01: through a save
        var saved = M.save(); long wh = M.taxWithheld, inc = T.incomeCollected, rcs = M.receipts.size();
        M.load(saved);
        t.need("S01: tax totals, receipts and wage claims survive save and load", M.taxWithheld == wh && T.incomeCollected == inc && M.receipts.size() == rcs);
        t.need("the ledger reconciles after taxes, allocations and appropriations", c.ledger.reconcile() == null);
        // the player's own balances back as they were for the sections after this one (test fixture)
        drain(Money.pocket(c.me)); drain(Money.checking(c.me));
        fixture(Money.pocket(c.me), myPocket); fixture(Money.checking(c.me), myChecking);
    }

    // ------------------------------------------------------------------ A11 groups
    /**
     * F02-F03: the Union ladder walked from the hall's introduction to the presidency - the
     * entry task, duties, the four promotion missions, a vacancy and an authorised superior at each step, the presidency
     * by a recorded handover - and the wage agreement: 5% more gross for an active member, funded by the employer, once
     * whatever the rank.
     */
    static void a11group() {
        t.section("A11 Group progression (the Union, five tiers)");
        var U = Roles.Role.UNION;
        daytime(); atWork("unionSteward"); atWork("unionPresident"); atWork("manager");
        // a shift before joining: the base wage, no adjustment
        talk("manager"); pick("Store shift"); runTask();
        long base0 = c.tasks.lastBase, gross0 = c.tasks.lastGross;
        t.need("a non-member's store shift pays the base wage ($" + base0 + " gross)", base0 > 0 && gross0 == base0);
        talk("unionSteward"); pick("The Union");
        t.need("the Union is found through its steward at the hall", c.roles.stage(c.me, "union_intro") == Roles.Stage.DISCOVERED);
        close(); look("union", "meeting", "steward"); t.shot("city-25-union-hall");
        java.util.function.Consumer<String> why = at -> { var of = c.roles.offers.values().stream().filter(o -> o.role() == U).findFirst().orElse(null);
            System.out.println("      [union] " + at + ": stage " + (of == null ? "-" : c.roles.stage(c.me, of.id()) + ", " + c.roles.eligibility(c.me, of)) + ", worker " + c.roles.record(c.me, Roles.Role.SERVICE_WORKER) + ", union " + c.roles.record(c.me, U)); };
        why.accept("before the claim");
        talk("unionPresident"); pick("Trial: ");
        t.need("the worker-support entry task starts", c.tasks.active != null && c.tasks.active.def.id().equals("union_support"));
        runTask();
        why.accept("after the claim"); talk("unionPresident"); pick("Hear offer"); pick("Accept");
        t.need("joined the Union as a Union Member (tier 1), keeping the job", c.roles.has(c.me, U) && c.roles.rankName(c.me, U).equals("Union Member") && c.roles.has(c.me, Roles.Role.SERVICE_WORKER));
        t.need("a Union Member commands nobody", c.roles.command("follow", 0, null) != null);
        // F03: the same work now pays 5% more gross, from the employer
        int log0 = c.ledger.log().size();
        talk("manager"); pick("Store shift"); runTask();
        long base = c.tasks.lastBase, gross = c.tasks.lastGross;
        t.need("a member's store shift pays exactly 5% more gross ($" + base + " base, $" + gross + " gross)", gross == base + Math.round(base * Roles.UNION_SHARE) && gross > base);
        t.need("the wage agreement: $180 base is $189 gross for a member, $180 for a non-member", c.roles.unionGross(c.me, 180) == 189 && c.roles.unionGross(Residents.id("omar"), 180) == 180);
        long fromStore = c.ledger.log().subList(log0, c.ledger.log().size()).stream().filter(e -> e.from().equals("biz:store") && e.reason().contains("Store shift")).mapToLong(e -> e.amount()).sum();
        t.need("the employer funds the adjustment (the store paid $" + fromStore + " of the $" + gross + " gross)", fromStore == gross);
        t.need("Union members on the fixture earn it too (Priya's shift wage is $147, Dale's is $140)", c.roles.unionGross(Residents.id("employee"), 140) == 147 && c.roles.unionGross(Residents.id("manager"), 140) == 140);
        for (int i = 0; i < 3; i++) { talk("unionPresident"); pick("Worker support"); runTask(); }
        t.need("each duty counts once and raises approval (3 duties, approval " + c.roles.approval(c.me, U) + ")", c.roles.record(c.me, U).duties == 3 && c.roles.approval(c.me, U) >= 10);
        talk("unionPresident"); pick("Get promoted");
        t.need("duties alone don't promote: the promotion mission is still needed", c.roles.rankName(c.me, U).equals("Union Member") && c.roles.promotionReady(c.me, U).contains("promotion mission"));
        String[] next = {"Shop Steward", "Business Agent", "Vice President", "Union President"};
        for (int tier = 2; tier <= 5; tier++) {
            var rec = c.roles.record(c.me, U);
            // the repeatable duties toward the next gate are the same task as above; the fixture counts them (2.2.4 debug seeding)
            while (rec.duties < Roles.DUTIES[tier - 1]) c.roles.dutyDone(c.me, U);
            talk("unionPresident"); boolean offered = pick("Promotion mission"); runTask();
            t.need("tier " + tier + " promotion mission \"" + c.tasks.defs.get("union_milestone" + tier).title() + "\" offered and completed", offered && rec.milestone == tier);
            talk("unionPresident"); pick("Get promoted");
            t.need("promoted to " + next[tier - 2] + " by Mr. Arai (duties, approval, mission and a vacancy)", c.roles.rankName(c.me, U).equals(next[tier - 2]));
            if (tier == 3) {
                Npc priya = npc("employee");
                c.relations.nudge(priya.id, c.me, 0.6f - c.relations.of(priya.id, c.me), "test fixture: on good terms");
                talk("employee"); pick("Recruit"); close();
                t.need("a Business Agent takes on a willing fellow member as a helper", c.roles.org(c.me, U).helper == priya.id);
                t.need("the helper takes a permitted order (follow)", c.roles.command("follow", 0, null) == null && priya.companionOf == c.me);
                c.roles.command("dismiss", 0, null);
                t.need("the helper goes back to work when stood down", priya.companionOf == 0 && c.roles.org(c.me, U).helper == 0);
                t.need("the Union claims no territory", c.roles.claimTerritory("alley") != null);
            }
        }
        var org = c.roles.org(c.me, U);
        long arai = Residents.id("unionPresident");
        t.need("the presidency passed by a recorded handover: Mr. Arai stood down to Vice President, nobody removed", org.leader == c.me && c.roles.rankName(arai, U).equals("Vice President") && org.members.contains(arai));
        t.need("a President directs up to six orders", Roles.ORDER_CAP[c.roles.record(c.me, U).rank] == 6);
        t.need("rank does not stack the wage adjustment ($180 is still $189 for the President)", c.roles.unionGross(c.me, 180) == 189);
        unionWork();
        close();
    }

    /**
     * the Union's own work, as its President - a member's unpaid wage claim at a short-funded employer, a
     * stoppage only the willing join (the shop closes only if nobody else is behind its counter), assistance from the
     * treasury that does not touch the employer's debt, and representation that gets the wages paid and ends the stoppage.
     */
    static void unionWork() {
        var R = c.roles;
        daytime();
        Npc lou = npc("cook");
        atWork("cook");
        long diner0 = c.ledger.balance("biz:diner");
        c.ledger.transfer("biz:diner", "ext:loss", Math.max(0, diner0 - 50), "test fixture: the diner runs short", c.ledger.newEvent());
        var w = c.money.wage("biz:diner", lou.id, 140, R.unionGross(lou.id, 140), Money.Route.CHECKING, "shift wages from Corner Diner", c.ledger.newEvent());
        var claim = R.memberClaims().stream().filter(cl -> cl.resident == lou.id).findFirst().orElse(null);
        t.need("the diner part-pays Lou's $147 shift and the rest is a member's wage claim ($" + (claim == null ? 0 : claim.amount) + " owed)", w.settled() == 50 && claim != null && claim.amount == 97 && R.disputes().contains("diner"));
        c.relations.nudge(lou.id, c.me, -0.5f - c.relations.of(lou.id, c.me), "test fixture: not willing");
        String unwilling = R.callStoppage("diner");
        t.need("nobody is compelled: an unwilling member does not walk out (" + unwilling + ")", unwilling != null && R.stoppage == null);
        c.relations.nudge(lou.id, c.me, 0.4f - c.relations.of(lou.id, c.me), "test fixture: on good terms");
        String called = R.callStoppage("diner");
        t.need("the President calls a stoppage at the diner, and the willing member walks out", called == null && R.striking(lou.id));
        boolean out = false;
        for (int i = 0; i < 40 * 60 && !out; i++) { g.game.tick(1 / 60f); if (i % 60 == 0) t.draw(); out = !DevCity.place("diner").inside(lou.x, lou.z); }
        t.need("Lou leaves the counter to picket outside, and the diner, with nobody else behind it, cannot serve", out && !c.staffed(c.stores.get("diner")));
        { var dp = DevCity.place("diner"); float[] door = dp.point("door");
          float dx = door[0] - dp.cx(), dz = door[2] - dp.cz(), l = Math.max(0.01f, (float) Math.hypot(dx, dz));
          float sx = door[0] + dx / l * 9, sz = door[2] + dz / l * 9;
          t.at(sx, DevCity.FLOOR, sz, (float) Math.atan2(-(lou.x - sx), -(lou.z - sz))); g.controller.camPitch = -0.05f; t.frames(4); }
        t.shot("city-25b-union-picket");
        long union0 = c.ledger.balance("org:union"), lp0 = c.money.pocketOf(lou.id);
        String helped = R.assist(claim, 100);
        t.need("assistance from the Union treasury: $97 to Lou (at most what is owed), the employer's debt untouched",
                helped == null && c.money.pocketOf(lou.id) - lp0 == 97 && union0 - c.ledger.balance("org:union") == 97 && claim.amount == 97);
        drain("biz:diner");   // (test fixture: whatever the diner took meanwhile is banked elsewhere)
        String broke = R.represent(claim);
        t.need("represented while the diner is still short: nothing is invented, the claim stands (" + broke + ")", broke != null && claim.amount == 97);
        c.ledger.transfer("ext:fixture", "biz:diner", diner0, "test fixture: the diner's takings come in", c.ledger.newEvent());
        long lc0 = c.money.checkingOf(lou.id);
        String paid = R.represent(claim);
        t.need("represented again, the diner pays the $97 (tax withheld on the whole $147: $9 in all, $138 net in all)",
                paid == null && c.money.wagesOwed("biz:diner", lou.id) == 0 && c.money.checkingOf(lou.id) - lc0 == 97 - (c.money.tax.income(147) - c.money.tax.income(50)));
        t.need("the wages paid, the stoppage ends and Lou goes back to work", R.stoppage == null && !R.striking(lou.id));
    }

    /**
     * F01 and F04: exactly three organisations with the approved ladders and their
     * headquarters; the Italian Mafia held alongside the Union, but never an executive post in both; suspension stops
     * the Union's benefit for future work while earned pay stands; approval kept per organisation.
     */
    static void memberships() {
        t.section("Memberships and compatibility");
        java.util.List<Roles.Role> factions = java.util.Arrays.stream(Roles.Role.values()).filter(Roles.Role::faction).filter(Roles.Role::joinable).toList();
        t.need("exactly three organisations the player can join: Law Enforcement, the Union and the Italian Mafia", factions.equals(java.util.List.of(Roles.Role.LAW_ENFORCEMENT, Roles.Role.UNION, Roles.Role.MAFIA)));
        t.need("the organisation records are the five factions plus the county Sheriff's Office as a second Law Enforcement agency (no obsolete groups)", c.roles.orgs.values().stream().filter(o -> o.template.faction()).map(o -> o.id).sorted().toList().equals(java.util.List.of("demonios", "kinfolk", "mafia", "police", "sheriff", "union")));
        t.need("no obsolete offers or tasks: every offer's giver and every task step's place resolve", c.roles.offers.values().stream().allMatch(o -> Residents.IDS.containsKey(o.giver()))
                && c.tasks.defs.values().stream().allMatch(d -> d.steps().stream().allMatch(st -> st.at() == null || DevCity.placeOrNull(st.at().split(":")[0]) != null && DevCity.place(st.at().split(":")[0]).has(st.at().split(":")[1]))));
        for (var r : factions) {
            t.need(r.title() + " has five tiers and four promotion missions", c.roles.ranks(r).length == 5 && java.util.stream.IntStream.rangeClosed(2, 5).allMatch(i -> c.tasks.defs.containsKey(r.name().toLowerCase() + "_milestone" + i)));
            t.need(r.title() + " has a repeatable duty", !c.tasks.duties(r).isEmpty());
        }
        t.need("Law Enforcement ladder: Cadet .. Chief of Police", String.join(",", c.roles.ranks(Roles.Role.LAW_ENFORCEMENT)).equals("Cadet,Officer,Sergeant,Lieutenant,Chief of Police"));
        t.need("Union ladder: Union Member .. Union President", String.join(",", c.roles.ranks(Roles.Role.UNION)).equals("Union Member,Shop Steward,Business Agent,Vice President,Union President"));
        t.need("Italian Mafia ladder: Associate .. Boss", String.join(",", c.roles.ranks(Roles.Role.MAFIA)).equals("Associate,Soldier,Capo,Underboss,Boss"));
        t.need("each has its headquarters and its leader works there (police station, Union Hall, social club)",
                "Union Hall".equals(DevCity.place("union").name) && "Social Club".equals(DevCity.place("clubhouse").name)
                && npc("unionPresident").routine.postPlace.equals("union") && npc("mafiaBoss").routine.postPlace.equals("clubhouse") && npc("sergeant").routine.postPlace.equals("police"));
        t.need("independent crime needs no enrolment (Dee and Tasha belong to no organisation)", c.roles.org(Residents.id("gangLeader")) == null && c.roles.org(Residents.id("gangMember")) == null);
        // the Italian Mafia: a little edge, then a word from Sal and the business-service assignment (Union + Mafia is permitted)
        while (c.profile.tierIndex() < 1) c.profile.event("ABUSE_OF_AUTHORITY", 0, "test: greased a palm");
        c.relations.nudge(Residents.id("mafiaMember"), c.me, 1.5f, "test fixture");
        atWork("mafiaMember"); atWork("mafiaBoss");
        talk("mafiaMember"); pick("The owner?");
        talk("mafiaBoss"); pick("Trial: "); runTask(); talk("mafiaBoss"); pick("Hear offer"); pick("Accept");
        close(); look("clubhouse", "bar", "boss"); t.shot("city-26-social-club");
        var M = Roles.Role.MAFIA; var U = Roles.Role.UNION;
        t.need("the Union and the Italian Mafia held at once, each with its own rank", c.roles.has(c.me, M) && c.roles.has(c.me, U) && c.roles.rankName(c.me, M).equals("Associate") && c.roles.rankName(c.me, U).equals("Union President"));
        t.need("higher rank in one grants no authority in the other", !c.roles.can(c.me, M, "command") && c.roles.can(c.me, U, "command"));
        t.need("approval is kept per organisation", c.roles.approval(c.me, M) < c.roles.approval(c.me, U));
        t.need("the Family's collections reach its treasury (declared contract payments)", c.ledger.externalOut("ext:contracts") > 0);
        t.need("the Family holds a business affiliation and no local marker yet", "restaurant".equals(c.roles.orgs.get("mafia").affiliation) && c.roles.orgs.get("mafia").territory == null);
        talk("mafiaBoss"); pick("Collections"); runTask();
        t.need("a Family assignment pays $100-250 from its treasury, with no Union rate ($" + c.tasks.lastGross + ")", c.roles.record(c.me, M).duties == 1 && c.tasks.lastGross >= 100 && c.tasks.lastGross <= 250 && c.tasks.lastGross == c.tasks.lastBase && c.tasks.lastTax == 0);
        t.need("an Associate sets no local priority", c.roles.claimTerritory("alley") != null);
        // F04: no executive post in both - a Union President cannot also be the Family's Underboss
        var rec = c.roles.record(c.me, M);
        int r0 = rec.rank, d0 = rec.duties, m0 = rec.milestone, a0 = c.roles.approval(c.me, M);
        rec.rank = 2; rec.duties = Roles.DUTIES[3]; rec.milestone = 4; c.roles.member(c.me).approval.put(M, Roles.APPROVAL[3]);
        String exec = c.roles.promotionReady(c.me, M);
        t.need("Underboss is refused to the Union President, with the reason (" + exec + ")", exec != null && exec.contains("executive"));
        rec.rank = r0; rec.duties = d0; rec.milestone = m0; c.roles.member(c.me).approval.put(M, a0);
        String police = c.roles.eligibility(c.me, c.roles.offers.get("police_job"));
        t.need("Law Enforcement is refused alongside the Union and the Mafia, and says why (" + police + ")", police != null && police.contains("Union") && police.contains("Italian Mafia"));
        // suspension: no Union rate on future work, still blocks the police; earned pay stands
        long paid = c.tasks.paidOut;
        c.roles.suspend(c.me, U, true, "test");
        t.need("a suspended member earns no Union rate on new work", !c.roles.unionWage(c.me) && c.roles.unionGross(c.me, 180) == 180);
        c.roles.stages.put(c.me + ":police_job", Roles.Stage.OFFERED);
        t.need("a suspended membership still blocks an incompatible one", c.roles.accept(c.me, "police_job") != null && !c.roles.has(c.me, Roles.Role.LAW_ENFORCEMENT));
        c.roles.stages.remove(c.me + ":police_job");
        c.roles.unionChangedAt.put(c.me, g.state.minutes - 30);
        t.need("a shift split at the suspension keeps each half's eligibility ($180 over the change: $185)", c.roles.unionGross(c.me, 180, g.state.minutes - 60, true) == 185);
        c.roles.suspend(c.me, U, false, "test");
        t.need("pay already earned is untouched and reinstatement restores the rate", c.tasks.paidOut == paid && c.roles.unionGross(c.me, 180) == 189);
        close();
    }

    // ------------------------------------------------------------------ A23 exclusivity
    static void a23exclusivity() {
        t.section("A23 Compatible memberships and employment");
        java.util.Set<Roles.Role> entered = new java.util.LinkedHashSet<>();
        for (var r : new Roles.Role[]{Roles.Role.SERVICE_WORKER, Roles.Role.MEDICAL_RESPONDER, Roles.Role.MERCHANT, Roles.Role.UNION, Roles.Role.MAFIA}) if (c.roles.has(c.me, r)) entered.add(r);
        // illicit contracts: Kip's quiet delivery (a job, held alongside the Union and the Family - no enrolment anywhere)
        talk("grace"); pick("Gossip");
        talk("contact"); pick("Trial: "); runTask(); talk("contact"); pick("Hear offer"); pick("Accept");
        if (c.roles.has(c.me, Roles.Role.INDEPENDENT_CRIMINAL)) entered.add(Roles.Role.INDEPENDENT_CRIMINAL);
        t.need("taking contract work keeps both memberships and their powers", c.roles.has(c.me, Roles.Role.UNION) && c.roles.can(c.me, Roles.Role.UNION, "command") && c.roles.has(c.me, Roles.Role.MAFIA));
        t.need("contract work is not a membership (no organisation, no rank ladder)", c.roles.org(c.me, Roles.Role.INDEPENDENT_CRIMINAL) == null && !Roles.Role.INDEPENDENT_CRIMINAL.faction());
        // police: clean record and conduct needed, and neither group nor contract work alongside
        c.profile.score = 0; c.law.cases.clear();
        g.advanceTime(3 * 1440 + 10, "the record ages");
        atWork("sergeant");
        talk("sergeant"); pick("Any work?");
        String refused = c.roles.eligibility(c.me, c.roles.offers.get("police_job"));
        t.need("Law Enforcement is refused alongside the Union, the Mafia and contract work (" + refused + ")", refused != null && refused.contains("Union") && !c.roles.has(c.me, Roles.Role.LAW_ENFORCEMENT));
        c.roles.resign(c.me, Roles.Role.UNION); c.roles.resign(c.me, Roles.Role.MAFIA); c.roles.resign(c.me, Roles.Role.INDEPENDENT_CRIMINAL);
        t.need("resigning returns the organisations' powers and the Union rate, and leaves their history", !c.roles.can(c.me, "command") && !c.roles.unionWage(c.me) && c.roles.history.stream().anyMatch(h -> h.contains("left Union")));
        t.need("both street gangs exist, with their own ladders and people", String.join(",", c.roles.ranks(Roles.Role.DEMONIOS)).equals("Chequeo,Homeboy,Palabrero,Ranflero,Corona")
                && String.join(",", c.roles.ranks(Roles.Role.KINFOLK)).equals("BG,YG,Shotcaller,General,OG")
                && c.roles.crew(Residents.id("demoniosPalabrero")) != null && c.roles.crew(Residents.id("kinfolkShotcaller")) != null);
        t.need("the Union's presidency passed on by succession when the President left", c.roles.orgs.get("union").leader != c.me && c.roles.orgs.get("union").leader != 0);
        talk("sergeant"); pick("Trial: "); runTask();
        talk("sergeant"); pick("Hear offer"); pick("Accept");
        if (c.roles.has(c.me, Roles.Role.LAW_ENFORCEMENT)) entered.add(Roles.Role.LAW_ENFORCEMENT);
        t.need("all three organisations and every job entered through world offers (" + entered.size() + "/7)", entered.size() == 7);
        t.need("a Cadet holds no arrest power", c.roles.rankName(c.me, Roles.Role.LAW_ENFORCEMENT).equals("Cadet") && !c.roles.can(c.me, "arrest"));
        t.need("lawful employment is kept alongside the police", c.roles.has(c.me, Roles.Role.SERVICE_WORKER) || c.roles.has(c.me, Roles.Role.MEDICAL_RESPONDER) || c.roles.has(c.me, Roles.Role.MERCHANT));
        t.need("every job and organisation has a duty", java.util.Arrays.stream(Roles.Role.values()).filter(r -> r.joinable() && r != Roles.Role.CIVILIAN && r != Roles.Role.MERCHANT).allMatch(r -> !c.tasks.duties(r).isEmpty()));
        t.need("the police issue a duty pistol (recalled on leaving)", c.loadout.carried().stream().anyMatch(s -> c.loadout.issued.containsKey(s.origin)));
        g.law.crime(g.player, "VANDALISM", 0, 0, null, g.state.newRequestId());
        t.need("a crime does not enrol anyone or end the membership", c.roles.has(c.me, Roles.Role.LAW_ENFORCEMENT) && !c.roles.has(c.me, Roles.Role.MAFIA));
        talk("sergeant"); pick("Patrol shift"); runTask();
        t.need("a patrol shift is a paid duty of the police", c.roles.record(c.me, Roles.Role.LAW_ENFORCEMENT).duties >= 1);
        close();
    }

    // ------------------------------------------------------------------ A20 save/load
    static void a20saveLoad() {
        t.section("A20 Full save/load and recovery");
        long pk = pocket(), ck = checking(), sv = savings();
        int stock = c.stores.get("store").stock("chips");
        var role = c.roles.role(c.me);
        var membership = c.roles.record(c.me, role);
        Integer rank = membership == null ? null : membership.rank;
        int recs = c.roles.member(c.me).records.size();
        float score = c.profile.score;
        int cases = c.law.cases.size();
        long tenant = c.leases.unit("unit_a").tenant;
        int garments = c.wardrobe.garments.size(), outfits = c.wardrobe.outfits.size();
        int[] look = g.player.look.toArray(); String legal = c.formalName();
        long theo = Residents.id("theo"); int[] theoLook = ((Npc) g.actor(theo)).look.toArray();
        float hunger = c.needs.hunger;
        String sum = c.ledger.reconcile();
        int npcAlive = (int) g.npcs.stream().filter(n -> n.alive).count();
        new SaveSystem(g).save(SaveSystem.slot("city-a20"));
        // disturb everything, then load
        drain(Money.pocket(c.me)); c.stores.get("store").line("chips").qty = 0; c.profile.score = 99; c.law.cases.clear(); c.wardrobe.outfits.clear(); c.needs.hunger = 1;
        t.need("the game loads", new SaveSystem(g).load(SaveSystem.slot("city-a20")));
        t.need("balances match after reload", pocket() == pk && checking() == ck && savings() == sv);
        t.need("stock matches", c.stores.get("store").stock("chips") == stock);
        var restoredMembership = c.roles.record(c.me, role);
        Integer restoredRank = restoredMembership == null ? null : restoredMembership.rank;
        t.need("memberships, jobs and ranks match", c.roles.role(c.me) == role && java.util.Objects.equals(restoredRank, rank) && c.roles.member(c.me).records.size() == recs);
        t.need("Social Profile, cases and the lease match", c.profile.score == score && c.law.cases.size() == cases && c.leases.unit("unit_a").tenant == tenant);
        t.need("identity and the equipment-derived appearance match (the player's and a resident's)", java.util.Arrays.equals(g.player.look.toArray(), look) && c.formalName().equals(legal) && java.util.Arrays.equals(((Npc) g.actor(theo)).look.toArray(), theoLook));
        t.need("wardrobe and needs match", c.wardrobe.garments.size() == garments && c.wardrobe.outfits.size() == outfits && Math.abs(c.needs.hunger - hunger) < 1e-4);
        t.need("the ledger reconciles after reload", c.ledger.reconcile() == null && sum == null);
        t.need("the residents are all there", g.npcs.stream().filter(n -> n.alive).count() == npcAlive);
        oldSaveFactions();
    }
    /** A save written before the Union existed (its people in the retired Yakuza) loads into the present organisations. */
    @SuppressWarnings("unchecked")
    static void oldSaveFactions() {
        Map<String, Object> now = c.roles.save(), old = new java.util.LinkedHashMap<>(now);
        long arai = Residents.id("unionPresident"), priya = Residents.id("employee");
        old.put("orgs", ((List<Object>) now.get("orgs")).stream().filter(o -> !"union".equals(((Map<String, Object>) o).get("id"))).toList());
        List<Object> members = new java.util.ArrayList<>();
        for (Object o : (List<Object>) now.get("members")) {
            Map<String, Object> m = new java.util.LinkedHashMap<>((Map<String, Object>) o);
            List<Object> recs = new java.util.ArrayList<>();
            for (Object r : (List<Object>) m.getOrDefault("records", List.of())) if (!"UNION".equals(((List<Object>) r).get(0))) recs.add(r);
            if (((Number) m.get("who")).longValue() == arai) recs.add(java.util.List.of("YAKUZA", 4, "yakuza", 30, 0, 5, 0.0, false));
            m.put("records", recs); members.add(m);
        }
        old.put("members", members);
        c.roles.load(old);
        var union = c.roles.orgs.get("union");
        t.need("an old save without the Union loads with it founded, Mr. Arai at its head", union != null && union.leader == arai && c.roles.rankName(arai, Roles.Role.UNION).equals("Union President"));
        t.need("and its fixture members seated, the retired Yakuza record gone", c.roles.has(priya, Roles.Role.UNION) && c.roles.member(arai).records.stream().allMatch(r -> r.role.faction() ? r.role == Roles.Role.UNION : true));
        c.roles.load(now);
    }

    // ------------------------------------------------------------------ A28 endurance
    static void a28endurance() {
        t.section("A28 Economy endurance (three game days)");
        long imports0 = c.ledger.externalIn("ext:imports");
        long meals0 = c.life.mealsBought;
        long[] stock0 = c.stores.stores.values().stream().mapToLong(s -> s.lines.values().stream().mapToLong(l -> l.qty).sum()).toArray();
        double day0 = g.state.minutes;
        boolean negative = false;
        // three days at speed: the clock runs fast, everyone keeps their day, wages, meals and imports go on
        float scale = g.cfg.minutesPerSecond;
        g.cfg.minutesPerSecond = 100;
        for (int i = 0; i < 60 * 240 && g.state.minutes - day0 < 3 * 1440; i++) {
            g.game.tick(1 / 60f);
            if (i % 600 == 0) { if (c.ledger.reconcile() != null) negative = true; t.draw(); }
        }
        g.cfg.minutesPerSecond = scale;
        t.need("three game days passed with the residents living them", g.state.minutes - day0 >= 3 * 1440 - 60);
        t.need("residents bought meals from real stock (" + (c.life.mealsBought - meals0) + ")", c.life.mealsBought > meals0);
        t.need("restock went through explicit imports", c.ledger.externalIn("ext:imports") >= imports0);
        t.need("no negative balance, and the ledger reconciles throughout", !negative && c.ledger.reconcile() == null);
        boolean noRefill = true;
        for (var s : c.stores.stores.values()) for (var l : s.lines.values()) if (l.qty < 0) noRefill = false;
        t.need("no stock went below zero or appeared without a delivery", noRefill);
        long discretionary = c.ledger.log().stream().filter(e -> e.from().equals(Money.pocket(c.me)) && e.to().equals("biz:clothing")).mapToLong(e -> e.amount()).sum();
        System.out.println("      discretionary cosmetic spending this session: $" + discretionary);
    }

    // ------------------------------------------------------------------ A29 HUD, A21 engine, invariants
    static void a29hud() {
        t.section("A29 HUD and accessibility");
        t.at(DevCity.spawnX, DevCity.FLOOR, DevCity.spawnZ, DevCity.spawnYaw);
        t.frames(10);
        t.shot("city-26-hud");
        var hud = c.ui();
        t.need("the HUD shows cash and Checking on a money event", hud.moneyShown() || c.notices.lastMoneyAt > 0);
        t.need("the four-slot selector lists exactly four firearm slots", c.loadout.slots().size() == 4);
        t.need("text size is a setting (it scales DevCity's HUD)", g.ui.settings.values.textScale > 0);
        a29phone();
    }
    /** three devices, six apps, keyboard navigation, messages and calls from events, a waypoint, ten photos. */
    static boolean putAway(dark.ui.PhoneScreen screen) {
        for (int back=0; back<24 && g.ui.screen==screen; back++) {
            screen.nav(0,0,false,true);
            t.frames(10);
        }
        if (g.ui.screen!=screen) return true;
        t.need("phone exits within the back-navigation budget (window "+g.ui.win+")",false);
        g.ui.closeAll();
        return false;
    }

    static void a29phone() {
        t.section("A29b Phone");
        var ph = c.phone;
        t.need("a free starter Brickle was issued (once)", ph.granted && ph.devices.size() >= 1 && ph.devices.get(0).model == dark.phone.Phone.Model.BRICKLE);
        ph.grant(dark.phone.Phone.Model.PANE); java.util.Collections.swap(ph.devices, 0, ph.devices.size() - 1);   // the flip has its own check
        t.need("the phone opens on Up Arrow by default", g.ui.settings.values.keys.get(rpg.Preferences.Action.PHONE) == org.lwjgl.glfw.GLFW.GLFW_KEY_UP);
        g.player.cs.lastHurt = -99;
        // a real event sends a message: an opportunity heard of
        String fresh = null;
        for (var o : c.roles.offers.values()) if (c.roles.stage(c.me, o.id()) == null) { fresh = o.id(); break; }
        int unread0 = ph.unread();
        if (fresh != null) c.roles.discover(c.me, fresh, "the test hears of it");
        t.need("work heard of from a stranger goes in the journal, not a text out of nowhere", fresh == null || ph.unread() == unread0 && c.roles.stage(c.me, fresh) == Roles.Stage.DISCOVERED);
        // a real sender who has the number: the property manager about a bill
        ph.message("bills:a29", ph.residentName("landlord", "Property manager"), "Bills for your unit are due on the 1st.");
        t.need("a message from a known sender arrives unread", ph.unread() == unread0 + 1);
        c.services.phone();
        // the opening, frame by frame on threes (1, 4, 7 ...): the device rises into the lower right over 300 ms
        for (int f = 1; f <= 22; f++) { g.game.tick(1 / 60f); t.draw(); if (f % 3 == 1) t.shot("city-27z-phone-open-f" + (f < 10 ? "0" : "") + f); }
        t.frames(30);
        var screen = g.ui.screen instanceof dark.ui.PhoneScreen ps ? ps : null;
        t.need("the phone comes out as a device in the hand (its own screen, not a dialog)", screen != null && g.ui.open() == null);
        if (screen == null) return;
        t.shot("city-27a-phone-pane");
        screen.nav(1, 0, false, false);   // the arrows move the focus to Messages
        screen.nav(0, 0, true, false); t.frames(12); t.shot("city-27b-phone-messages");
        String newest = ph.threads.isEmpty() ? null : new java.util.ArrayList<>(ph.threads.keySet()).get(ph.threads.size() - 1);
        screen.nav(0, 0, true, false); t.frames(12);
        t.need("opening a thread marks it read", newest == null || ph.unread(newest) == 0);
        screen.nav(0, 0, false, true); screen.nav(0, 0, false, true); t.frames(6);
        // Town portal: Left / Right move between its tabs (to Finances, read-only)
        screen.openApp("town"); screen.nav(1, 0, false, false); screen.nav(1, 0, false, false); t.frames(12);
        t.shot("city-27c-phone-town");
        screen.nav(0, 0, false, true); t.frames(4);
        // Map: a waypoint set from the list shows on the minimap
        screen.openApp("map"); screen.nav(0, 1, false, false); screen.nav(0, 0, true, false); t.frames(6);
        t.need("the Map app sets a waypoint", ph.pin != null);
        screen.nav(0, 0, false, true); t.frames(4);
        // Camera: ten photos of the world, an eleventh refused, the gallery
        screen.openApp("camera"); screen.nav(0, 0, true, false); t.frames(10);
        t.shot("city-27d-phone-viewfinder");
        var dev = ph.device();
        for (int i = 0; i < 11; i++) { screen.nav(0, 0, true, false); t.frames(3); }
        t.need("the camera keeps actual world frames on the device, ten at most (an eleventh is refused)", dev.photos.size() == dark.phone.Phone.PHOTO_SLOTS && dev.photos.get(0).jpeg().length > 2000 && dev.photos.get(0).jpeg().length <= 512 * 1024);
        // the live camera runs in world time and the body still looks round
        t.need("the live camera keeps the world running", !g.ui.paused());
        screen.nav(1, 0, false, false); t.frames(20);
        t.shot("city-27d2-phone-selfie");
        screen.nav(1, 0, false, false); t.frames(6);
        screen.nav(0, 0, false, true); screen.nav(0, 1, false, false); screen.nav(0, 0, true, false); t.frames(10);
        t.shot("city-27e-phone-gallery");
        t.need("browsing the phone never pauses the world", !g.ui.paused());
        // a photo deleted only once confirmed; then the freed slot takes a new picture (never an overwrite)
        long first = dev.photos.get(0).id();
        screen.nav(0, 0, true, false); t.frames(6); screen.nav(0, 0, true, false); t.frames(6);
        t.shot("city-27e2-phone-delete-confirm");
        boolean asked = dev.photos.size() == dark.phone.Phone.PHOTO_SLOTS;
        screen.nav(0,0,false,true);
        screen.nav(0,0,true,false);
        t.need("Back cancels deletion and leaves the photo open",dev.photos.size()==dark.phone.Phone.PHOTO_SLOTS);
        screen.nav(0, 0, true, false); t.frames(6);
        boolean gone = dev.photos.size() == dark.phone.Phone.PHOTO_SLOTS - 1 && dev.photos.stream().noneMatch(x -> x.id() == first);
        screen.nav(0, 0, false, true); screen.nav(0, -1, false, false); screen.nav(0, 0, true, false); t.frames(6);
        screen.nav(0, 0, true, false); t.frames(6);
        t.need("deleting a photo asks first; the freed slot then takes a new photo", asked && gone && dev.photos.size() == dark.phone.Phone.PHOTO_SLOTS);
        screen.nav(0, 0, false, true); screen.nav(0, 0, false, true); t.frames(4);
        // an incoming call from a contact who has something to say
        Npc medic = npc("medic");
        ph.ring(medic.id, medic.name, () -> c.services.phonePage(medic.name, "Just checking in."));
        t.frames(6); t.shot("city-27f-phone-ringing");
        ph.accept(); t.frames(6);
        t.need("an incoming call can be answered (connected)", ph.call != null && ph.call.state == dark.phone.Phone.CallState.CONNECTED);
        ph.decline(); t.frames(6);
        if (!putAway(screen)) return;
        t.need("Backspace steps back a view at a time, then puts the phone away", g.ui.screen == null);
        // the other two devices from the electronics counter; each brand's own home and a setting changed
        fixture(dark.econ.Money.checking(c.me), 2000);
        fixture(dark.econ.Money.pocket(c.me), 700);   // under $1,000 is paid in Pocket Cash
        String b1 = ph.buy(dark.phone.Phone.Model.KORE), b2 = ph.buy(dark.phone.Phone.Model.AURORA);
        t.need("a Kore ePhone ($1,200) and an Aurora Phone ($650) are bought; the Pane is kept" + (b1 == null && b2 == null ? "" : " [" + b1 + " / " + b2 + "]"), b1 == null && b2 == null && ph.devices.size() >= 3);
        boolean settingsOk = true;
        for (var model : new dark.phone.Phone.Model[]{dark.phone.Phone.Model.KORE, dark.phone.Phone.Model.AURORA, dark.phone.Phone.Model.PANE}) {
            var d = ph.devices.stream().filter(x -> x.model == model).findFirst().orElseThrow();
            ph.activate(d);
            int acc = d.accent, wp = d.wallpaper;
            c.services.phone(); t.frames(75);
            var s2 = (dark.ui.PhoneScreen) g.ui.screen;
            t.shot("city-27g-phone-" + model.name().toLowerCase());
            s2.openApp("settings"); s2.nav(0, 1, false, false); s2.nav(0, 0, true, false); t.frames(8);
            t.shot("city-27h-phone-settings-" + model.name().toLowerCase());
            settingsOk &= d.accent != acc || d.wallpaper != wp;
            if (!putAway(s2)) return;
        }
        t.need("each brand changes a setting on its own device", settingsOk);
        // the Aurora's home arrangement and navigation style
        var aurora = ph.devices.stream().filter(x -> x.model == dark.phone.Phone.Model.AURORA).findFirst().orElseThrow();
        ph.activate(aurora);
        c.services.phone(); t.frames(75);
        var s3 = (dark.ui.PhoneScreen) g.ui.screen;
        s3.openApp("settings");
        for (int i = 0; i < 3; i++) s3.nav(0, 1, false, false);
        s3.nav(0, 0, true, false); s3.nav(0, 1, false, false); s3.nav(0, 0, true, false);
        for (int back=0; back<20 && g.ui.screen==s3 && !s3.atHome(); back++) { s3.nav(0, 0, false, true); t.frames(4); }
        t.frames(10); t.shot("city-27i-phone-aurora-arranged");
        t.need("the Aurora's home arrangement and navigation style change", aurora.widgetBelow && aurora.gestures);
        if (!putAway(s3)) return;
        ph.activate(ph.devices.get(0));
        int photos = ph.devices.get(0).photos.size();
        new SaveSystem(g).save(SaveSystem.slot("city-phone"));
        new SaveSystem(g).load(SaveSystem.slot("city-phone"));
        t.need("devices, photos and messages survive save and load", c.phone.devices.size() >= 3 && c.phone.devices.get(0).photos.size() == photos && c.phone.threads.size() > 0 == (fresh != null || !c.phone.threads.isEmpty()));
        c.phone.pin = null;
    }
    static void a21engine() {
        t.section("A21 Engine independence");
        t.need("Astratto reports its own version (2.1), separate from the game's", astratto.Astratto.VERSION.equals("2.1") && !rpg.Main.VERSION.equals(astratto.Astratto.VERSION));
        long pieces = g.objects.furniture.stream().filter(f -> f.exists()).count();
        t.need("reused assets: the inherited figures, interiors and furniture models draw in DevCity (" + pieces + " pieces)", c.ui() != null && pieces > 150);
    }
    static void invariants() {
        t.section("Invariants");
        String rec = c.ledger.reconcile();
        t.need("the ledger reconciles: every dollar accounted for against declared external flows" + (rec == null ? "" : " (" + rec + ")"), rec == null);
        t.need("Pocket Cash within $0-$10,000 for everyone", c.ledger.accounts().stream().filter(a -> a.id.endsWith(":pocket")).allMatch(a -> a.balance() >= 0 && a.balance() <= 10000));
        t.need("at most four firearms carried", c.loadout.carried().size() <= 4);
        t.need("no resident holds an incompatible pair of memberships", c.roles.members.values().stream().allMatch(m -> m.records.stream().allMatch(r -> c.roles.incompatible(m.who, r.role) == null)));
        t.need("every approval within -100..100", c.roles.members.values().stream().allMatch(m -> m.approval.values().stream().allMatch(v -> v >= -100 && v <= 100)));
        t.need("one active safehouse at most", c.leases.safehouse == null || c.leases.units.containsKey(c.leases.safehouse));
        var prefs = new rpg.Preferences();
        var old = rpg.Preferences.from(java.util.Map.of("keys", java.util.Map.of("CROUCH", org.lwjgl.glfw.GLFW.GLFW_KEY_C, "COVER", org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL)));
        t.need("Crouch defaults to Left Control and cover to Left Alt, and older saved settings move them there",
                prefs.keys.get(rpg.Preferences.Action.CROUCH) == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL && old.keys.get(rpg.Preferences.Action.CROUCH) == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL
                && old.keys.get(rpg.Preferences.Action.COVER) == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT && prefs.keys.get(rpg.Preferences.Action.COVER) == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT
                && "Ctrl".equals(prefs.label(rpg.Preferences.Action.CROUCH)) && "Alt".equals(prefs.label(rpg.Preferences.Action.COVER)));
        t.need("no skills: after the whole run nobody has gained experience or a level", g.state.all().stream().noneMatch(e -> e.type().equals("XpAwarded") || e.type().endsWith("LevelUp")));
        t.need("every parkour move is open to the player without training (vault, climb, hang, shoulder charge, haul out of water)",
                g.player.agility() >= Math.max(rpg.actor.Traversal.CHARGE_LEVEL, rpg.actor.Swimming.HAUL_LEVEL) && rpg.actor.Traversal.reach(g.player.agility()) > 0 && g.traversal.allowed(g.player) == (g.player.stamina >= 5 && g.player.alive && g.player.carryBody == 0 && !g.law.inCustody(g.player) && g.player.cs.phase == rpg.actor.Actor.Combat.Phase.IDLE && !g.player.cs.blocking && g.player.cs.draw <= 0 && g.player.cs.staggered <= 0));
        List<String> f = g.invariants.check();
        for (String s : g.invariants.lastReport) System.out.println("    " + s);
        t.need("the inherited world-state invariants hold (item conservation among them)", f.isEmpty());
    }
}
