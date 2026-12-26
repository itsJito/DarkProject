package dark;

import static dark.CityChecks.*;

import dark.ai.People;
import dark.econ.Drug;
import dark.law.Raids;
import dark.role.Compounds;
import dark.role.Compounds.Hit;
import dark.role.Compounds.Life;
import dark.role.Compounds.Mood;
import dark.role.Compounds.Operation;
import dark.role.Compounds.Site;
import dark.role.Roles.Role;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.world.Blocks;

/** Somebody's place of business, and everybody who'd like to kick the door in. CITY_ONLY=compoundSave,compoundBatch,compoundWorkshop,compoundBook,compoundWarehouse,compoundOffice,compoundRivals,compoundBoth */
final class CityChecksCompound {
    private CityChecksCompound() {}
    private static final int F = DevCity.FLOOR;
    private static final List<int[]> cleared = new ArrayList<>();
    private static final List<Npc> cast = new ArrayList<>();

    private static Site stand(String id, String plan) {
        CityChecksEvents.bind();
        g.ui.console.core.set("ai_ignore_player", "1");
        c.loadout.holsterHand(); c.klasp.aimHeld = false; CityChecksEvents.hour(14);
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        var p = c.compounds.plans.get(plan);
        int w = p.w() + 14, d = p.d() + 6;
        int[] lot = CityChecksStress.openLot(w, d);
        t.need("there's room for the " + p.name() + " (" + lot[2] + " columns in the way)", lot[2] <= 60);
        float[] at = CityChecks005.clearSpot(lot[0] + w / 2f, lot[1] + d + 20, 1, 1);
        g.teleport(g.player, at[0], F, at[1]); t.frames(40);
        g.plannedEdits = true;
        for (int x = lot[0]; x < lot[0] + w; x++) for (int z = lot[1]; z < lot[1] + d; z++) for (int y = F; y < F + 9; y++) { int was = g.vox.block(x, y, z); if (was != Blocks.AIR) { cleared.add(new int[]{x, y, z, was}); g.setBlock(x, y, z, Blocks.AIR); } }
        g.plannedEdits = false; t.frames(4);
        Site s = c.compounds.raise(id, plan, lot[0] + 7, lot[1] + 3, F);
        t.frames(6); c.compounds.fit(s); t.frames(20);
        return s;
    }
    /** Every plan put up once, every piece in it: which way it would have gone before, which way it goes now. */
    static void compoundFacings() {
        t.section("Compounds: everything the right way round"); int all = 0, turned = 0; var bad = new ArrayList<String>();
        for (String plan : c.compounds.plans.keySet()) {
            Site s = stand("facings_" + plan, plan);
            try {
                rpg.world.Facing.Room room = (x, y, z) -> g.vox.solid(x, y, z) && g.objects.furnitureAt(x, y, z) == null;
                for (var f : s.fittings) {
                    all++; int was;
                    if (f.kind == rpg.objects.Furniture.Kind.CHAIR) { double d = 99; for (char k : new char[]{'T', 'K'}) for (var a : s.at(k)) d = Math.min(d, Math.hypot(a.x() - f.x, a.z() - f.z)); was = d > 3 ? 2 : f.facing; }
                    else { var boxes = new ArrayList<float[]>(); for (var l : rpg.render.Props.furniture(f.kind, 1, 1, f.h, 7)) boxes.addAll(l.boxes().list); was = rpg.world.Facing.solve(room, f.x0, f.z0, f.x1, f.z1, f.floor, f.h, rpg.world.Facing.front(boxes), 0, null); }
                    if (was != f.facing) { turned++; System.out.println("    (turned) " + plan + ": " + f.name + " at " + (f.x0 - s.x0) + "," + (f.z0 - s.z0) + " was " + was + ", now " + f.facing); }
                }
                for (String w : dark.world.Placing.wrong(g)) if (s.fittings.stream().anyMatch(f -> w.startsWith(f.name + " at " + f.x0 + "," + f.z0 + " "))) { bad.add(w); System.out.println("    (facing) " + plan + ": " + w); }
            } finally { done(s); }
        }
        System.out.println("    (turned) " + turned + " of " + all + " pieces go another way than before"); t.need("every piece in every compound faces the right way (" + bad.size() + " don't)", bad.isEmpty());
    }
    private static List<Npc> crew(People.Kind k, int n, Site s) {
        List<Npc> l = new ArrayList<>(); var spots = s.at('P');
        for (int i = 0; i < n; i++) { var a = spots.get(i % spots.size()); Npc o = make(k, a.x() + (i >= spots.size() ? .8f : 0), a.z()); l.add(o); }
        return l;
    }
    private static Npc make(People.Kind k, float x, float z) { Npc n = People.make(g, k, x, z, 0); n.duty = null; n.hunt = null; n.hostileToPlayer = false; cast.add(n); return n; }
    /** Bought and paid for somewhere else: these are what's in the crates. */
    private static List<ItemStack> goods(String who, Object... what) {
        List<ItemStack> l = new ArrayList<>();
        for (int i = 0; i < what.length; i += 2) { var d = rpg.item.Items.find((String) what[i]); int n = (Integer) what[i + 1]; ItemStack st = Drug.of(d) != null ? Drug.lot(d, n, who) : new ItemStack(d, n); if (dark.item.CityItems.firearm(d)) st.origin = g.state.newEntityId(); g.state.mint(d, n); l.add(st); }
        return l;
    }
    private static void done(Site s) {
        for (Npc n : cast) if (!n.alive || !g.law.inCustody(n)) {
            if (g.objects.get(n.corpse) instanceof rpg.objects.Corpse body) { for (var st : body.contents.stacks()) if (st != null && !st.def.natural) g.state.burn(st.def, st.amount); body.removed = true; }
            g.ai.discard(n);
        }
        cast.clear(); c.raids.now = null; c.compounds.raze(s);
        g.plannedEdits = true; for (int[] q : cleared) g.setBlock(q[0], q[1], q[2], q[3]); g.plannedEdits = false; cleared.clear();
        g.reviewCam = null; g.ui.console.core.set("ai_ignore_player", "0"); t.frames(10);
    }
    private static void look(String name, float[] cam) { float[] was = g.reviewCam; g.reviewCam = cam; t.frames(1); for (int i = 0; i < 60; i++) t.draw(); t.shot("compound-" + name); g.reviewCam = was; }
    private static float[] inside(Site s, char k) { var a = s.at(k).getFirst(); float dx = s.cx() - a.x(), dz = s.cz() - a.z(), l = (float) Math.max(1, Math.hypot(dx, dz)); return back(a.x(), a.z(), dx / l, dz / l, 6); }
    /** As far back as the room goes, not into the wall behind. */
    private static float[] back(float x, float z, float dx, float dz, float far) {
        float best = 0, ba = 0;
        for (int k = 0; k < 16; k++) {
            float a = (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * .39f, ux = dx * (float) Math.cos(a) - dz * (float) Math.sin(a), uz = dx * (float) Math.sin(a) + dz * (float) Math.cos(a), r = 0;
            while (r < far && !g.vox.solid((int) Math.floor(x + ux * (r + .5f)), F + 2, (int) Math.floor(z + uz * (r + .5f)))) r += .25f;
            if (r > best + .8f) { best = r; ba = a; }
        }
        float ux = dx * (float) Math.cos(ba) - dz * (float) Math.sin(ba), uz = dx * (float) Math.sin(ba) + dz * (float) Math.cos(ba);
        return new float[]{x + ux * best, F + 2.4f, z + uz * best, x, F + .9f, z};
    }
    /** Whoever's in the thick of it, from inside the room. */
    private static float[] action(Site s, List<Npc> of) {
        Npc n = null; for (Npc o : of) if (!CityChecksStress.down(o) && s.holds(o.x, o.z) && (n == null || o.fightTarget != 0 && n.fightTarget == 0)) n = o;
        return n == null ? street(s) : back(n.x, n.z, (float) Math.sin(n.yaw), (float) Math.cos(n.yaw), 4.5f);
    }
    private static float[] street(Site s) { float[] o = c.compounds.outside(s, s.ways.getFirst(), 8); var d = s.ways.getFirst(); boolean wall = d.cells[0][1] == d.cells[d.cells.length - 1][1]; return new float[]{o[0] + (wall ? 6 : 0), F + 2.6f, o[1] + (wall ? 0 : 6), d.x, F + 1.4f, d.z}; }

    // ------------------------------------------------------------------ the rules
    static void compoundBook() {
        t.section("Compounds: who can run what, where");
        CityChecksEvents.bind();
        var faults = c.compounds.faults();
        t.need("24 activities, six each; 32 sites in 16 districts; every plan has two ways in " + faults, faults.isEmpty());
        Site s = stand("CMP-TEST-BOOK", "bar");
        t.need("both ways in reach every corner " + c.compounds.unreachable(s), s.ways.size() == 2 && c.compounds.unreachable(s).isEmpty());
        List<Npc> kin = crew(People.Kind.KINFOLK, 5, s); t.frames(10);
        var bag = goods("kinfolk", "package_a", 10);
        var K = Role.KINFOLK;
        t.need("not somebody else's business", c.compounds.refusal(s, K, "IMF-06", List.of(), kin, bag) != null);
        t.need("not in the wrong building", c.compounds.refusal(s, K, "KFN-05", List.of(), kin, bag) != null);
        t.need("not without the kit for it", c.compounds.refusal(s, K, "KFN-04", List.of(), kin, bag) != null);
        t.need("not three sidelines", c.compounds.refusal(s, K, "KFN-06", List.of("KFN-01", "KFN-02", "KFN-04"), kin, bag) != null);
        t.need("not the same thing twice", c.compounds.refusal(s, K, "KFN-06", List.of("KFN-06"), kin, bag) != null);
        t.need("not with an empty stockroom", c.compounds.refusal(s, K, "KFN-06", List.of(), kin, List.of()) != null);
        t.need("not with one person", c.compounds.refusal(s, K, "KFN-06", List.of(), kin.subList(0, 1), bag) != null);
        t.need("a refusal leaves nothing behind", s.op == null && s.stock() == 0);
        String no = c.compounds.commission(s, K, "KFN-06", List.of(), kin, bag);
        t.need("the right people with the right place open up (" + no + ")", no == null && s.op.life == Life.OPERATING && s.stock() == 1);
        var extra = goods("kinfolk", "package_b", 1);
        t.need("nobody else can move in on top of them", c.compounds.commission(s, K, "KFN-06", List.of(), kin, extra) != null && s.stock() == 1);
        for (var x : extra) g.state.burn(x.def, x.amount);
        // a normal afternoon
        Map<Long, float[]> from = new HashMap<>(); Map<Long, Integer> stuck = new HashMap<>(); int settled = 0, watched = 0;
        for (Npc n : kin) from.put(n.id, new float[]{n.x, n.z});
        Set<Long> moved = new HashSet<>();
        for (int i = 0; i < 60 * 55; i++) { t.frames(1); for (Npc n : kin) { if (n.stuck) stuck.merge(n.id, 1, Integer::sum); if (n.distTo(from.get(n.id)[0], from.get(n.id)[1]) > 2) moved.add(n.id); if (i > 900) { watched++; if (s.holds(n.x, n.z)) settled++; } } if (i == 1500) { look("work-a", inside(s, 'T')); look("work-b", inside(s, 'K')); look("outside", street(s)); } }
        t.need("they stay on the job (" + 100 * settled / Math.max(1, watched) + "%) and move about (" + moved.size() + " of 5)", settled > watched * .95 && moved.size() >= 4);
        t.need("nobody's stuck on the furniture " + stuck, stuck.values().stream().noneMatch(v -> v > 240));
        t.need("nothing's going on and nobody thinks there is", s.op.mood == Mood.ROUTINE);
        // a copper walks past the window
        float[] o = c.compounds.outside(s, s.ways.getFirst(), 4);
        Npc cop = make(People.Kind.POLICE, o[0], o[1]); s.ways.getFirst().setOpen(g, true, null, g.state.newRequestId());
        Mood worst = Mood.ROUTINE; int aware = 0;
        for (int i = 0; i < 60 * 12; i++) { cop.yaw = cop.wantYaw = (float) Math.PI; g.teleport(cop, o[0], F, o[1]); t.frames(1); if (s.op.mood.ordinal() > worst.ordinal()) worst = s.op.mood; int k = 0; for (Npc n : kin) if (s.op.knows(n.id) != Mood.ROUTINE) k++; aware = Math.max(aware, k); }
        t.need("a copper outside makes them careful, not violent (" + worst + ", " + aware + " noticed)", worst == Mood.SUSPICIOUS || worst == Mood.ROUTINE && aware == 0);
        g.ai.discard(cop); cast.remove(cop);
        for (int i = 0; i < 60 * 15; i++) t.frames(1);
        t.need("and it blows over (" + s.op.mood + ")", s.op.mood == Mood.ROUTINE && s.op.life == Life.OPERATING);
        for (String h : s.op.history) System.out.println("      (compound) " + h);
        done(s);
    }

    /** Saved with the doors kicked about and a crate half empty, loaded, and it's the same place. */
    static void compoundSave() {
        t.section("Compounds: saved, loaded, still open");
        Site s = stand("CMP-TEST-SAVE", "bar");
        List<Npc> kin = crew(People.Kind.KINFOLK, 4, s); t.frames(10);
        String no = c.compounds.commission(s, Role.KINFOLK, "KFN-06", List.of(), kin, goods("kinfolk", "package_a", 40, "package_b", 4, "package_e", 7));
        t.need("open (" + no + ")", no == null);
        s.ways.get(1).setLocked(g, false); t.frames(120);
        int stock = s.stock(), crates = s.stores.size(), doors = g.objects.doors().size(); long wall = g.vox.block(s.x0, F + 1, s.z0);
        Set<Long> staff = new HashSet<>(s.op.staff); boolean lock0 = s.ways.get(0).locked, lock1 = s.ways.get(1).locked;
        var file = java.nio.file.Path.of("build", "compound-save.json");
        t.need("saved", new rpg.SaveSystem(g).save(file));
        // and then it all goes to shit
        s.stores.getFirst().contents.clear(); for (Npc n : kin) g.teleport(n, 20, F, 20);
        t.need("loaded", new rpg.SaveSystem(g).load(file));
        t.frames(60);
        t.need("one of them, not two or none (" + c.compounds.sites.size() + ")", c.compounds.sites.size() == 1);
        Site q = c.compounds.sites.getFirst(), first = q;
        t.need("walls up, both ways in (fitted " + q.fitted + ", wall " + g.vox.block(q.x0, F + 1, q.z0) + "/" + wall + ", " + q.ways.size() + " ways, cut off " + c.compounds.unreachable(q) + ")", q.fitted && g.vox.block(q.x0, F + 1, q.z0) == wall && q.ways.size() == 2 && c.compounds.unreachable(q).isEmpty());
        t.need("the doors are how they were left", q.ways.get(0).locked == lock0 && q.ways.get(1).locked == lock1);
        t.need("no doors breeding (" + g.objects.doors().stream().filter(d -> !d.removed).count() + ")", g.objects.doors().stream().filter(d -> !d.removed && first.holds(d.x, d.z)).count() == q.ways.size() + q.inner.size());
        t.need("the same goods (" + q.stock() + " of " + stock + ") in the same crates (" + q.stores.size() + " of " + crates + ")", q.stock() == stock && q.stores.size() == crates);
        t.need("same people, same business (" + (q.op == null ? "none" : q.op.primary.id() + " " + q.op.life) + ")", q.op != null && q.op.staff.equals(staff) && q.op.life == Life.OPERATING && q.op.primary.id().equals("KFN-06"));
        for (int i = 0; i < 60 * 15; i++) t.frames(1);
        t.need("and they're in there working (" + c.compounds.present(q.op).size() + " of " + staff.size() + ")", c.compounds.present(q.op).size() == staff.size());
        // and again on top of the one that's stood there
        t.need("loaded twice", new rpg.SaveSystem(g).load(file)); t.frames(60);
        q = c.compounds.sites.getFirst();
        t.need("walls still up (" + g.vox.block(q.x0, F + 1, q.z0) + "/" + wall + ")", g.vox.block(q.x0, F + 1, q.z0) == wall && c.compounds.unreachable(q).isEmpty());
        done(q);
        t.need("taken down again, nothing left behind", c.compounds.sites.isEmpty() && g.vox.block(q.x0, F + 1, q.z0) == Blocks.AIR);
    }

    // ------------------------------------------------------------------ the police
    static void compoundWarehouse() {
        police("Loading Dock, Demonios shipment", "CMP-TEST-DOCK", "warehouse", People.Kind.DEMONIOS, Role.DEMONIOS, "LDM-06", 9, 6, 5, 0,
                goods("demonios", "package_a", 200, "package_e", 40, "package_b", 12, "package_f", 15));
    }
    static void compoundOffice() {
        police("Back Office, Family treasury", "CMP-TEST-OFFICE", "office", People.Kind.MAFIA, Role.MAFIA, "IMF-01", 5, 5, 4, 0,
                goods("mafia", "package_c", 20, "pistol", 1, "package_a", 30));
    }
    /** Which of the two bad days this is: 1 they give up, 2 it goes wrong. */
    private static int tag; private static boolean soft, bloody;
    /** People with no stomach for it, for once. */
    private static List<Npc> soft(People.Kind k, int n, Site s) {
        List<Npc> l = new ArrayList<>(); var spots = s.at('P');
        for (int i = 0; i < 90 && l.size() < n; i++) {
            var a = spots.get(l.size() % spots.size()); Npc o = make(k, a.x(), a.z());
            switch (dark.social.Ways.of(o).plan()) { case FINISH, GIVE_UP, TALK_OUT, ODDS -> l.add(o); default -> { cast.remove(o); g.ai.discard(o); } }
        }
        return l;
    }
    static void compoundYield() {
        tag = 1; soft = true;
        police("Corner bar, nobody fancies it", "CMP-TEST-YIELD", "bar", People.Kind.KINFOLK, Role.KINFOLK, "KFN-06", 4, 5, 4, 0, goods("kinfolk", "package_a", 40, "package_b", 4));
    }
    static void compoundPull() {
        tag = 2; bloody = true;
        police("Loading Dock, it goes wrong", "CMP-TEST-PULL", "warehouse", People.Kind.DEMONIOS, Role.DEMONIOS, "LDM-06", 8, 6, 5, 0, goods("demonios", "package_a", 200, "package_b", 12));
    }
    static void compoundWorkshop() {
        police("Machine Shop, Demonios production", "CMP-TEST-SHOP", "workshop", People.Kind.DEMONIOS, Role.DEMONIOS, "LDM-01", 6, 6, 4, 0,
                goods("demonios", "sealed_supplies", 1, "package_b", 6, "package_a", 60));
    }
    private static int has(Site s, String id) { int k = 0; for (var c : s.stores) for (var i : c.contents.stacks()) if (i != null && i.def.id.equals(id)) k += i.amount; return k; }
    /** One goes in and one comes out, or nothing happened. */
    static void compoundBatch() {
        t.section("Compounds: the batch station");
        Site s = stand("CMP-TEST-BATCH", "workshop");
        t.need("both ways in reach every corner " + c.compounds.unreachable(s), c.compounds.unreachable(s).isEmpty());
        List<Npc> crew = crew(People.Kind.DEMONIOS, 4, s); t.frames(10);
        String no = c.compounds.commission(s, Role.DEMONIOS, "LDM-01", List.of(), crew, goods("demonios", "sealed_supplies", 1, "sealed_supplies", 1));
        t.need("open (" + no + ")", no == null);
        if (no != null) { done(s); return; }
        var op = s.op; int there = 0, seen = 0;
        for (int i = 0; i < 60 * 25; i++) { t.frames(1); if (op.job != null && i > 900) { seen++; if (g.actor(op.job.worker) instanceof Npc n && n.distTo(op.job.at.x(), op.job.at.z()) < 1.4) there++; } if (i == 1200) look("batch", inside(s, 'X')); }
        t.need("somebody's stood at it (" + there + " of " + seen + " frames), nothing used yet", seen > 300 && there > seen * .9 && has(s, "sealed_supplies") == 2 && has(s, "package_b") == 0);
        g.advanceTime(50, "the batch runs"); t.frames(60);
        t.need("one used, six made, once (" + has(s, "sealed_supplies") + " left, " + has(s, "package_b") + " made)", op.made == 1 && has(s, "sealed_supplies") == 1 && has(s, "package_b") == 6);
        // the next one gets walked in on
        for (int i = 0; i < 60 * 12 && op.job == null; i++) t.frames(1);
        t.need("they start another", op.job != null);
        List<Npc> foe = new ArrayList<>(); float[] o = c.compounds.outside(s, s.ways.getFirst(), 5);
        for (int i = 0; i < 3; i++) foe.add(make(People.Kind.KINFOLK, o[0], o[1] - 1.5f + i * 1.5f));
        s.ways.getFirst().setLocked(g, false); s.ways.getFirst().setOpen(g, true, null, g.state.newRequestId()); t.frames(10);
        no = c.compounds.raid(s, foe);
        for (int i = 0; i < 60 * 20 && op.job != null; i++) t.frames(1);
        t.need("trouble stops it, and nothing's wasted (" + no + ", " + has(s, "sealed_supplies") + " left)", op.job == null && op.made == 1 && op.spoiled == 1 && has(s, "sealed_supplies") + op.hit.taken >= 1 && has(s, "package_b") <= 6);
        for (String h : op.history) System.out.println("      (compound) " + h);
        done(s);
    }
    private static void police(String title, String id, String plan, People.Kind kind, Role who, String act, int staff, int swatN, int patrolN, int guests, List<ItemStack> stock) {
        t.section("Stress: compound raid - " + title);
        Site s = stand(id, plan);
        t.need("no lamp posts in the living room", g.objects.furniture.stream().noneMatch(f -> f.exists() && !s.fittings.contains(f) && s.holds(f.x, f.z)));
        t.need("both ways in reach every corner " + c.compounds.unreachable(s), c.compounds.unreachable(s).isEmpty());
        List<Npc> crew = soft ? soft(kind, staff, s) : crew(kind, staff, s); t.frames(10);
        String no = c.compounds.commission(s, who, act, List.of(), crew, stock);
        t.need("they're open for business (" + no + ")", no == null);
        if (no != null) { done(s); return; }
        t.frames(60 * 8);
        look(plan + "-before", street(s)); look(plan + "-stash", inside(s, 'S'));
        List<Npc> swat = new ArrayList<>(), patrol = new ArrayList<>();
        for (int i = 0; i < swatN; i++) { float[] o = c.compounds.outside(s, s.ways.get(i % 2), 5); swat.add(make(People.Kind.SWAT, o[0] + (i / 2) * .3f, o[1] - 4 + (i / 2) * 1.5f)); }
        for (int i = 0; i < patrolN; i++) patrol.add(make(People.Kind.POLICE, s.x0 + i * 2.2f, s.z1 + 5));
        t.frames(20);
        int packed = s.stock();
        var r = c.compounds.warrant(s, swat, patrol);
        for (Npc n : crew) if (!r.suspects.contains(n.id)) r.suspects.add(n.id);
        Watch w = new Watch(s, plan, crew, swat, patrol);
        double start = g.time, entry = -1; int again = 0; Raids.Phase phase = null; boolean early = false; soft = false;
        for (int i = 0; i < 60 * 230 && r.phase != Raids.Phase.DONE; i++) { t.frames(1); w.frame(start); if (r.phase == Raids.Phase.ENTRY && entry < 0) { entry = g.time; early = r.nerve.walkedOut > 0; }
            if (r.phase != phase) { phase = r.phase; if (phase == Raids.Phase.ENTRY) again++; if (phase == Raids.Phase.REGROUP) look(plan + "-pulled", street(s)); }
            // it goes wrong in the doorway: three of them, all at once
            if (bloody && entry > 0 && g.time - entry > 2.5) { bloody = false; for (Npc n : List.copyOf(swat).subList(0, 3)) if (n.alive) g.combat.bleedOutNow(n); System.out.println("      (compound) three SWAT down on purpose"); } if (entry > 0 && g.time - entry > 3 && w.shots.add("entry")) look(plan + "-entry", action(s, swat)); }
        double took = g.time - start;
        int left = s.stock();
        look(plan + "-after", street(s)); look(plan + "-after-in", inside(s, 'S'));
        for (int i = 0; i < 60 * 20; i++) t.frames(1);
        w.tally(took);
        for (String h : s.op.history) System.out.println("      (compound) " + h);
        System.out.println("      (nerve) " + r.nerve.count + ", came out " + r.nerve.walkedOut + ", threw it down " + r.nerve.quit + ", carried off " + r.nerve.carried + ", door held " + r.held + ", pulled back " + r.pulled + ", filled in " + r.stoodIn.size());
        t.need("they don't all do the same thing " + r.nerve.count, crew.size() < 5 || r.nerve.count.size() >= 3);
        if (tag == 1) t.need("they came out with their hands up, and nobody broke the door on them (" + r.nerve.walkedOut + ", held " + r.held + ")", r.nerve.walkedOut >= 1 && (early || r.held));
        if (tag == 2) t.need("half the team down: out, two uniforms in, called it again, went back (" + r.pulled + ", " + r.stoodIn.size() + ", " + again + " goes)", r.pulled && !r.stoodIn.isEmpty() && again == 2);
        tag = 0;
        t.need("finished in under four minutes (" + r.phase + ", " + String.format("%.0f s", took) + ")", r.phase == Raids.Phase.DONE);
        t.need("they went in (" + w.inside.size() + " of " + swatN + ") and looked at every spot (" + r.clear() + "/" + r.rooms() + ")", w.inside.size() >= Math.min(3, swatN) && r.clear() == r.rooms());
        t.need("one of them saw it, the rest were told (" + w.told() + ")", s.op.history.stream().anyMatch(h -> h.contains("saw it")));
        t.need("nearly all of them accounted for (" + w.loose + " loose), some alive (" + w.cuffed + ")", w.loose <= 1 && w.cuffed >= 1);
        t.need("the goods are evidence: " + (r.packages + r.guns + r.lots) + " taken, " + r.dumped + " destroyed, " + left + " missed, " + r.nerve.carried + " pocketed of " + packed, left == 0 && r.packages + r.guns + r.lots + r.dumped + r.nerve.carried >= packed);
        t.need("the place is shut (" + s.op.life + ")", s.op.life == Life.WITHDRAWN);
        w.common(0);
        done(s);
    }

    // ------------------------------------------------------------------ the competition
    static void compoundRivals() { rivals(false); }
    /** Halfway through robbing the place, the warrant turns up. Nobody's having a good day. */
    static void compoundBoth() { rivals(true); }
    private static void rivals(boolean warrant) {
        t.section("Stress: compound raid - Corner Clubhouse, Kinfolk hit by Demonios" + (warrant ? ", then the police" : ""));
        Site s = stand("CMP-TEST-CLUB", "bar");
        List<Npc> kin = crew(People.Kind.KINFOLK, 5, s); t.frames(10);
        String no = c.compounds.commission(s, Role.KINFOLK, "KFN-06", List.of(), kin, goods("kinfolk", "package_a", 40, "package_e", 10, "package_b", 4, "package_f", 5));
        t.need("they're open for business (" + no + ")", no == null);
        if (no != null) { done(s); return; }
        // two people who only came in for a drink
        List<Npc> guests = new ArrayList<>(); for (var a : s.at('v').subList(0, 2)) guests.add(make(People.Kind.CIVILIAN, a.x(), a.z()));
        t.frames(60 * 6);
        String tag = warrant ? "both" : "rivals";
        look(tag + "-before", street(s));
        List<Npc> dem = new ArrayList<>(); float[] o = c.compounds.outside(s, s.ways.getFirst(), 12);
        for (int i = 0; i < 7; i++) dem.add(make(People.Kind.DEMONIOS, o[0] - 4 + i * 1.3f, o[1]));
        t.frames(20);
        int had = s.stock();
        t.need("three's the least you'd bring", c.compounds.raid(s, dem.subList(0, 2)) != null);
        no = c.compounds.raid(s, dem);
        t.need("off they go (" + no + ")", no == null);
        if (no != null) { done(s); return; }
        t.need("nobody else gets to join the queue", c.compounds.raid(s, dem) != null);
        Hit h = s.op.hit;
        List<Npc> all = new ArrayList<>(kin); all.addAll(dem);
        List<Npc> swat = new ArrayList<>(), patrol = new ArrayList<>();
        Watch w = new Watch(s, tag, all, swat, patrol); w.sides(kin, dem);
        Raids.Raid r = null; double start = g.time;
        Set<Hit.Step> steps = new LinkedHashSet<>();
        for (int i = 0; i < 60 * 230; i++) {
            t.frames(1); w.frame(start); steps.add(h.step);
            if (h.step == Hit.Step.FIGHT && g.time - h.since > 3 && w.shots.add("fight")) look(tag + "-fight", action(s, all));
            if (h.step == Hit.Step.LOOT && !h.carried.isEmpty() && w.shots.add("loot")) look(tag + "-loot", inside(s, 'S'));
            if (warrant && r == null && h.step != Hit.Step.APPROACH && g.time - h.began > 12) {
                for (int k = 0; k < 5; k++) { float[] q = c.compounds.outside(s, s.ways.get(k % 2), 15); swat.add(make(People.Kind.SWAT, q[0] + k * .4f, q[1] - 2 + k)); }
                for (int k = 0; k < 4; k++) patrol.add(make(People.Kind.POLICE, s.x0 - 5 + k * 2.2f, s.z1 + 12));
                r = c.compounds.warrant(s, swat, patrol);
                for (Npc n : all) if (!CityChecksStress.down(n) && !r.suspects.contains(n.id)) r.suspects.add(n.id);
            }
            if (h.step == Hit.Step.OVER && (r == null ? !warrant : r.phase == Raids.Phase.DONE)) break;
        }
        double took = g.time - start;
        look(tag + "-after", street(s));
        for (int i = 0; i < 60 * 40; i++) t.frames(1);
        w.tally(took);
        for (String x : s.op.history) System.out.println("      (compound) " + x);
        int carried = h.carried.values().stream().mapToInt(Integer::intValue).sum(), left = s.stock();
        System.out.printf("    (compound) %s: %s; %d of %d taken, %d left%n", tag, h.outcome, h.taken, had, left);
        t.need("it went somewhere: " + steps, steps.contains(Hit.Step.FIGHT) && h.step == Hit.Step.OVER);
        t.need("somebody shouted and the rest heard (" + w.told() + ")", s.op.history.stream().anyMatch(x -> x.contains("saw it")));
        if (!warrant) {
            t.need("what's gone is in somebody's pockets (" + h.taken + " taken, " + carried + " carried, " + left + " left of " + had + ")", h.taken == carried && h.taken + left == had);
            t.need("it counted for something: beaten off, or cleaned out (" + h.outcome + ", " + s.op.life + ")", h.taken > 0 || h.outcome.equals("beaten off") || h.outcome.equals("all of them down"));
            t.need("the place knows how it's doing (" + s.op.life + ")", s.op.life == Life.WITHDRAWN || s.op.life == Life.RECOVERING || s.op.life == Life.OPERATING);
        } else {
            t.need("the police finish it (" + (r == null ? "never came" : r.phase + ", " + r.clear() + "/" + r.rooms()) + ")", r != null && r.phase == Raids.Phase.DONE && r.clear() == r.rooms());
            t.need("the place is shut (" + s.op.life + ")", s.op.life == Life.WITHDRAWN);
        }
        t.need("the people having a drink didn't get treated like gangsters", guests.stream().noneMatch(n -> g.law.inCustody(n)));
        t.need("and they're alive", guests.stream().allMatch(n -> n.alive));
        w.common(0);
        done(s);
    }

    /** Everything worth counting in a raid, whoever's doing it. */
    private static final class Watch {
        final Site s; final String tag; final List<Npc> crew, swat, patrol; final int hits0 = c.firearms.hitLog.size();
        final Set<Long> inside = new HashSet<>(); final Set<String> shots = new HashSet<>(), heard = new LinkedHashSet<>();
        final Map<Long, String> last = new HashMap<>(); final Map<Long, Integer> stuck = new LinkedHashMap<>(), bare = new LinkedHashMap<>(), idle = new LinkedHashMap<>();
        final Map<Long, Integer> side = new HashMap<>();
        int read, friendly, strays, across, loose, cuffed, dead, down, copsDown; int f;
        Watch(Site s, String tag, List<Npc> crew, List<Npc> swat, List<Npc> patrol) { this.s = s; this.tag = tag; this.crew = crew; this.swat = swat; this.patrol = patrol; for (Npc n : crew) side.put(n.id, 1); }
        void sides(List<Npc> a, List<Npc> b) { for (Npc n : a) side.put(n.id, 1); for (Npc n : b) side.put(n.id, 2); }
        int side(long id) { return swat.stream().anyMatch(n -> n.id == id) || patrol.stream().anyMatch(n -> n.id == id) || g.actor(id) instanceof Npc n && n.watch() ? 3 : side.getOrDefault(id, 0); }
        void frame(double start) {
            for (List<Npc> l : List.of(crew, swat, patrol)) for (Npc n : l) {
                if (n.speech != null && !n.speech.equals(last.get(n.id))) { last.put(n.id, n.speech); if (heard.add(n.speech)) System.out.printf("      [%5.1f] %s: %s%n", g.time - start, n.name, n.speech); }
                if (CityChecksStress.down(n)) continue;
                if (n.stuck) stuck.merge(n.id, 1, Integer::sum);
                if (g.time - n.gunShotAt < .02 && !n.inHand(n.gunShotAt)) bare.merge(n.id, 1, Integer::sum);
            }
            for (Npc n : swat) if (!CityChecksStress.down(n) && s.holds(n.x, n.z)) inside.add(n.id);
            var rl = c.raids.now == null ? null : c.raids.now.log;
            if (rl != null) for (; read < rl.size(); read++) System.out.println("      raid " + rl.get(read));
            if (f++ % 600 == 0) {
                StringBuilder b = new StringBuilder(String.format("      [t%3.0f %s %s]", g.time - start, s.op.mood, s.op.hit != null ? s.op.hit.step : c.raids.now == null ? "" : c.raids.now.phase));
                for (List<Npc> l : List.of(crew, swat, patrol)) for (Npc n : l) b.append(' ').append(n.name.split(" ")[0]).append(':').append(c.recovery.isDowned(n) ? "down" : !n.alive ? "dead" : g.law.inCustody(n) ? "cuffed" : n.fightTarget != 0 ? "fighting" : n.duty == null ? "-" : n.duty.why.replace(' ', '_'));
                System.out.println(b);
            }
        }
        long told() { return s.op.history.stream().filter(h -> h.contains("heard it from")).count(); }
        void tally(double took) {
            for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
                long[] h = c.firearms.hitLog.get(i); int a = side(h[0]), b = side(h[1]);
                if (a == 0) continue;
                if (a == b) { friendly++; System.out.printf("    (diag) friendly fire: %s hit %s at %.1f m%n", g.nameOf(h[0]), g.nameOf(h[1]), h[4] / 100f); }
                else if (b == 0) { strays++; System.out.printf("    (diag) stray: %s hit %s at %.1f m%n", g.nameOf(h[0]), g.nameOf(h[1]), h[4] / 100f); } else across++;
            }
            for (Npc n : crew) if (c.recovery.isDowned(n)) down++; else if (!n.alive) dead++; else if (g.law.inCustody(n)) cuffed++; else if (!CityChecksStress.down(n)) loose++;
            for (List<Npc> l : List.of(swat, patrol)) for (Npc n : l) if (CityChecksStress.down(n)) copsDown++;
            for (var e : stuck.entrySet()) if (e.getValue() > 360) System.out.printf("    (diag) stuck %.1fs: %s%n", e.getValue() / 60.0, g.nameOf(e.getKey()));
            System.out.printf("    (compound) %s in %.0f s: %d dead, %d down, %d cuffed, %d loose, %d officers down; %d hits, %d friendly, %d strays%n", tag, took, dead, down, cuffed, loose, copsDown, across, friendly, strays);
        }
        void common(int x) {
            t.need("nobody shoots their own (" + friendly + ") or a bystander (" + strays + ")", friendly == 0 && strays == 0);
            t.need("nobody fires a gun that isn't in their hand " + bare, bare.isEmpty());
            t.need("nobody's stuck " + stuck, stuck.values().stream().noneMatch(v -> v > 360));
        }
    }
}
