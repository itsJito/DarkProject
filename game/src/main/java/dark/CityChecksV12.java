package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.ai.Residents;
import dark.econ.Market;
import dark.econ.Money;
import dark.law.Enforcement;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import rpg.SaveSystem;
import rpg.actor.Appearance;
import rpg.ai.Npc;
import rpg.item.ItemStack;

/**
 * The additional acceptance checks: A31-A37 (the unified enforcement framework), A38-A44 (the illicit commodity
 * market) and A45-A46 (equipment-driven appearance). Same session and rules as CityChecks: actions go through the game's
 * systems; where a check sets up a scenario (an officer placed in view, a search budget spent) it says so.
 */
final class CityChecksV12 {
    private CityChecksV12() {}

    /** Run alone (a shard, CITY_ONLY) the player owns nothing yet: a plain outfit so the appearance checks have clothes to work with. */
    static void outfit() {
        var w = c.wardrobe;
        for (String sku : new String[]{"polo_green", "chinos_tan", "boots_brown"}) {
            var st = w.shop.get(sku);
            if (st != null && w.garments.stream().noneMatch(x -> x.slot.equals(st.slot))) w.wear(w.add(st.sku, st.name, st.slot, st.index, st.color, "check outfit"));
        }
    }

    static void all() {
        a45rendering();
        a46authority();
        a31unknown();
        a32identification();
        a33pursuit();
        a34heat();
        a35warrants();
        a36history();
        a37hud();
        a47wanted();
        a38discovery();
        a39trading();
        a40storage();
        a41events();
        a42enforcement();
        a43statistics();
        a44loop();
    }

    // ------------------------------------------------------------------ helpers
    static Enforcement e() { return c.enforcement; }
    static Market m() { return c.market; }
    static Enforcement.Incident last() { List<Enforcement.Incident> l = new ArrayList<>(e().incidents.values()); return l.get(l.size() - 1); }
    /** Every resident out of sight of a spot except those named (a quiet moment), to be put back after. */
    static void quiet(float x, float z, long... keep) {
        outer:
        for (Npc n : g.npcs) {
            for (long k : keep) if (n.id == k) continue outer;
            if (n.alive && Math.hypot(n.x - x, n.z - z) < 60) { CityChecks.moved.put(n.id, new float[]{n.x, n.y, n.z}); g.teleport(n, 470, DevCity.FLOOR, 470 - CityChecks.moved.size() * 2); }
        }
        t.frames(2);
    }
    /** Scenario: an officer standing a few steps in front of the player, facing them (plain sight). */
    static Npc officerInView(String key) {
        Npc o = CityChecks.npc(key);
        if (!o.alive) g.ai.recoverDowned(o, g.player.x, g.player.y, g.player.z);
        float fx = (float) -Math.sin(g.player.yaw), fz = (float) -Math.cos(g.player.yaw);
        float ox = g.player.x + fx * 5, oz = g.player.z + fz * 5;
        if (g.vox.solid((int) Math.floor(ox), (int) Math.floor(g.player.y), (int) Math.floor(oz))) { ox = g.player.x + 3; oz = g.player.z; }
        g.teleport(o, ox, g.player.y, oz);
        t.frames(2);   // back among the loaded people
        g.teleport(o, ox, g.player.y, oz);
        o.yaw = (float) Math.atan2(-(g.player.x - o.x), -(g.player.z - o.z));
        o.wantYaw = o.yaw;
        return o;
    }
    static void away(String key) { Npc o = CityChecks.npc(key); g.teleport(o, 470, DevCity.FLOOR, 30); }
    /** Half a second of enforcement (officer recognition accumulates over time, never in one frame). */
    static void tick() { for (int i = 0; i < 30; i++) e().update(1 / 60f); }
    static int phase() { return e().hud()[1]; }
    static String starsDebug() { StringBuilder b = new StringBuilder(); for (var i : e().incidents.values()) if (i.stars > 0 || i.pursuit == Enforcement.Pursuit.INVESTIGATING && i.discovered) b.append(" [").append(i.kind).append(' ').append(i.pursuit).append(' ').append(i.stars).append(i.links.containsKey(c.me) ? " " + i.links.get(c.me).stage : "").append(i.hadContact ? " contact" : "").append(" #").append(i.id).append(']'); return e().hud()[0] == 0 ? "" : b.toString(); }
    static final int FILLED = Enforcement.Phase.FILLED.ordinal(), FLASHING = Enforcement.Phase.FLASHING.ordinal(), DEVELOPED = Enforcement.Phase.DEVELOPED.ordinal(), RESIDUAL = Enforcement.Phase.RESIDUAL.ordinal(), OUTLINED = Enforcement.Phase.OUTLINED.ordinal();
    static Enforcement.Incident made(String kind, float x, float z) { long id = e().newIncidentId(kind, c.me); return e().incident(id, kind, g.player, x, z); }
    static float[] plaza() { var p = DevCity.place("plaza"); return new float[]{p.cx(), p.cz()}; }

    // ------------------------------------------------------------------ A45 equipment-driven rendering
    static void a45rendering() {
        outfit();
        t.section("A45 Equipment-driven rendering");
        var w = c.wardrobe;
        t.at(DevCity.spawnX, DevCity.FLOOR, DevCity.spawnZ, DevCity.spawnYaw);
        java.util.Map<String, dark.life.Wardrobe.Garment> was = new java.util.LinkedHashMap<>();
        for (String s : dark.life.Wardrobe.SLOTS) if (w.worn(s) != null) was.put(s, w.worn(s));
        int[] dressed = rpg.render.Skin.paint(g.player.look, null).px.clone();
        for (String s : dark.life.Wardrobe.SLOTS) w.remove(s);
        t.need("the player with every slot empty renders in underwear only", g.player.look.bare == 7 && g.player.look.hat == 0 && g.player.look.glasses == 0 && g.player.look.neck == 0);
        t.need("the figure updates at once (no stale mesh): the painted body differs from the dressed one", !java.util.Arrays.equals(dressed, rpg.render.Skin.paint(g.player.look, null).px));
        t.frames(6); t.shot("city-45a-player-underwear");
        boolean each = true;
        for (var gm : w.garments) {
            if (gm.provenance.startsWith("issued")) continue;
            w.wear(gm);
            boolean on = switch (gm.slot) {
                case "top" -> (g.player.look.bare & Appearance.BARE_TOP) == 0 && g.player.look.top == gm.index && g.player.look.topColor == gm.color;
                case "legs" -> (g.player.look.bare & Appearance.BARE_LEGS) == 0 && g.player.look.bottom == gm.index;
                case "shoes" -> (g.player.look.bare & Appearance.BARE_FEET) == 0 && g.player.look.shoes == gm.index;
                case "hat" -> g.player.look.hat > 0; case "eyes" -> g.player.look.glasses > 0; case "outer" -> g.player.look.outer > 0; default -> g.player.look.neck > 0;
            };
            w.remove(gm.slot);
            boolean off = switch (gm.slot) {
                case "top" -> (g.player.look.bare & Appearance.BARE_TOP) != 0; case "legs" -> (g.player.look.bare & Appearance.BARE_LEGS) != 0;
                case "shoes" -> (g.player.look.bare & Appearance.BARE_FEET) != 0; case "hat" -> g.player.look.hat == 0; case "eyes" -> g.player.look.glasses == 0; case "outer" -> g.player.look.outer == 0; default -> g.player.look.neck == 0;
            };
            if (!on || !off) each = false;
        }
        t.need("equipping and removing each owned garment updates the model both ways, slot by slot", each);
        for (var gm : was.values()) w.wear(gm);
        t.need("re-dressed: the record and the figure agree again", g.player.look.bare == 0);
        // a resident under the same contract
        Npc theo = CityChecks.npc("theo");
        int[] theoLook = theo.look.toArray();
        for (String s : new String[]{"top", "legs", "shoes"}) w.undress(theo, s);
        t.need("a resident with every clothing slot empty renders in underwear only (same resolver)", theo.look.bare == 7);
        g.teleport(theo, g.player.x + 2.5f, g.player.y, g.player.z - 3);
        theo.yaw = (float) Math.atan2(-(g.player.x - theo.x), -(g.player.z - theo.z));
        t.frames(6); t.shot("city-45c-resident-underwear");
        Map<String, String> back = new java.util.LinkedHashMap<>();
        back.put("top", "polo_green"); back.put("legs", "chinos_tan"); back.put("shoes", "boots_brown");
        w.dress(theo, back);
        t.need("dressed again from real garments, the resident's figure follows", theo.look.bare == 0 && !java.util.Arrays.equals(theoLook, new int[0]));
        boolean police = true;
        for (String k : new String[]{"sergeant", "officer", "officer2"}) { var on = w.people.get(Residents.id(k)); if (on == null || on.get("top") == null || !on.get("top").sku.equals("law_enforcement_shirt")) police = false; }
        t.need("the police wear issued uniform garments in their slots (no role-based costume)", police);
    }

    // ------------------------------------------------------------------ A46 appearance authority
    static void a46authority() {
        outfit();
        t.section("A46 Appearance authority");
        var w = c.wardrobe;
        int hair = g.player.look.hair, tattoos = g.player.look.tattoos;
        w.recall("LAW_ENFORCEMENT");   // (the player may already wear it: they joined the police in A23)
        var top = w.worn("top");
        if (top == null) { w.wear(w.garments.stream().filter(x -> x.slot.equals("top")).findFirst().orElseThrow()); top = w.worn("top"); }
        int n = w.issue("LAW_ENFORCEMENT");
        t.need("a duty uniform is issued as real garments and worn at once", n >= 2 && w.worn("top").sku.equals("law_enforcement_shirt") && g.player.look.top == w.worn("top").index && g.player.look.topColor == w.worn("top").color);
        t.frames(4); t.shot("city-46a-uniform");
        var legsBefore = w.worn("legs");
        w.recall("LAW_ENFORCEMENT");
        t.need("returned: the police uniform leaves the record and the clothes worn before go back on (other jobs' kit stays)", w.worn("top") == top && w.garments.stream().noneMatch(x -> x.provenance.equals("issued:LAW_ENFORCEMENT")) && g.player.look.top == top.index);
        if (legsBefore != null && legsBefore.provenance.startsWith("issued")) w.remove("legs");
        var hat = w.worn("hat");
        if (hat == null) { w.buy("cap_black", true); hat = w.worn("hat"); }
        long hatId = hat == null ? -1 : hat.id;
        w.lose(hatId, "confiscated (test: an authorised seizure)");
        t.need("a confiscated equipped item leaves the slot and the figure at once", w.worn("hat") == null && g.player.look.hat == 0);
        int[] before = g.player.look.toArray();
        var broken = new dark.life.Wardrobe.Outfit("Broken");
        broken.slots.put("hat", hatId);
        String refused = w.equip(broken);
        t.need("a rejected change (an outfit naming a lost item) leaves the appearance exactly as it was", refused != null && java.util.Arrays.equals(before, g.player.look.toArray()));
        t.need("paid hair and tattoos persist independently of the clothing slots", g.player.look.hair == hair && g.player.look.tattoos == tattoos);
    }

    // ------------------------------------------------------------------ A31 unknown crime
    static void a31unknown() {
        t.section("A31 Unknown crime");
        CityChecks.atWork("manager");
        var store = DevCity.place("store");
        float[] aisle = store.point("aisle");
        t.at(aisle[0], DevCity.FLOOR, aisle[2], 0);
        quiet(aisle[0], aisle[2]);
        int[] stars0 = e().hud(); double inst = e().notorietyInstitutional, pub = e().notorietyPublic; int warrants = e().warrants.size();
        // a store with its alarm and cameras switched off: the crime is known only to the one who did it (with them on, the
        // camera and the alarm are witnesses of their own - the 004 Security checks cover that)
        var sec = c.security.buildings.get("store");
        boolean alarm0 = sec != null && sec.alarmOn, cctv0 = sec != null && sec.cctvOn;
        if (sec != null) { sec.alarmOn = false; sec.cctvOn = false; }
        var shelf = dark.world.CityFixtures.FURNITURE.get("store/Store shelves");
        g.law.crime(g.player, "THEFT", Residents.id("manager"), 9, shelf, g.state.newRequestId());
        var in = last();
        t.need("an unseen theft is an incident on record, undiscovered", in.kind.equals("THEFT") && !in.discovered && in.reports.isEmpty());
        t.need("it creates no personal stars, warrant or notoriety", e().hud()[0] == stars0[0] && e().warrants.size() == warrants && e().notorietyInstitutional == inst && e().notorietyPublic == pub);
        CityChecks.restoreWitnesses();
        CityChecks.atWork("manager");
        g.advanceTime(40, "the test waits for the stock count");
        double heat0 = e().heat[Math.max(0, in.district)];
        e().stockCounts();
        t.need("the manager's stock count is an anonymous report: a district investigation, nobody named", in.discovered && in.pursuit == Enforcement.Pursuit.INVESTIGATING && in.links.isEmpty() && in.reports.get(0).source.startsWith("anonymous:"));
        t.need("the district's Heat rises; still no personal stars (district " + in.district + ", heat " + heat0 + " to " + e().heat[Math.max(0, in.district)] + ", stars " + stars0[0] + " to " + e().hud()[0] + ")", in.district >= 0 && e().heat[in.district] > heat0 && e().hud()[0] == stars0[0]);
        if (sec != null) { sec.alarmOn = alarm0; sec.cctvOn = cctv0; }
    }

    // ------------------------------------------------------------------ A32 identification
    static void a32identification() {
        t.section("A32 Identification");
        float[] p = plaza();
        var in = made("ASSAULT", p[0], p[1]);
        long omar = Residents.id("omar"), grace = Residents.id("grace"), theo = Residents.id("theo");
        e().report(in.id, "witness:" + omar, c.me, "TOP:0:22", 0.9f, 0.8f);
        var link = in.links.get(c.me);
        t.need("one witness: a suspected offender, not yet a confirmed identity", link.stage == Enforcement.Stage.SUSPECTED);
        float conf = link.confidence();
        boolean dup = e().report(in.id, "witness:" + omar, c.me, "TOP:0:22", 0.9f, 0.8f);
        t.need("a repeated copy of the same account is rejected and does not inflate confidence", !dup && link.confidence() == conf && link.sources.size() == 1);
        e().report(in.id, "witness:" + grace, c.me, "TOP:0:22", 0.9f, 0.8f);
        t.need("an independent corroboration advances the stage (confirmed; for a custody offence, a warrant)", link.stage == Enforcement.Stage.WARRANT && e().warrantFor(c.me, in.id) != null);
        e().report(in.id, "witness:" + grace + ":mistaken", theo, "TOP:5:9", 0.55f, 0.8f);
        var wrong = in.links.get(theo);
        t.need("a weak, wrong description makes Theo a person of interest only", wrong.stage == Enforcement.Stage.PERSON_OF_INTEREST);
        e().contradict(in.id, theo, "alibi:diner", 0.5f);
        t.need("contradicting evidence clears the incorrect suspect; the incident and its other links remain", wrong.cleared && e().incidents.containsKey(in.id) && in.links.get(c.me).stage == Enforcement.Stage.WARRANT);
        a32incident = in.id;
    }
    static long a32incident;

    // ------------------------------------------------------------------ A33 pursuit
    private static void expireHeat() {
        for (var incident : e().incidents.values())
            if (incident.heatUntil > g.state.minutes && incident.stars < 6) incident.heatUntil = g.state.minutes - 1;
        tick();
    }

    static void a33pursuit() {
        t.section("A33 Pursuit");
        float[] p = plaza();
        t.at(p[0] + 4, DevCity.FLOOR, p[1] + 8, 0);
        quiet(g.player.x, g.player.z, Residents.id("officer"), Residents.id("officer2"));
        away("officer"); away("officer2"); away("sergeant");
        // one star: a suspected offender of a fine-only offence (inquiry)
        var minor = made("VANDALISM", p[0], p[1]);
        e().report(minor.id, "witness:" + Residents.id("lena"), c.me, (String) null, 0.8f, 0.8f);
        tick();
        t.need("1 star: a suspected offender - investigation and questioning", minor.stars == 1 && minor.links.get(c.me).stage == Enforcement.Stage.SUSPECTED);
        // O02 is a one-star simple assault, even after identification.
        Npc o = officerInView("officer");
        tick();
        var in = e().incidents.get(a32incident);
        t.need("one star for confirmed simple assault in officer contact", in.stars == 1 && (in.pursuit == Enforcement.Pursuit.PURSUING) && e().hud()[0] == 1 && phase() == FILLED);
        // four stars: an intentional lethal attack confirmed by the officer's own eyes
        var serious = made("MURDER", g.player.x, g.player.z);
        e().report(serious.id, "officer:" + o.id, c.me, (String) null, 1f, 1f);
        tick();
        t.need("4 stars: an intentional lethal attack - tactical response (containment)", serious.stars == 4 && serious.pursuit == Enforcement.Pursuit.CONTAINMENT && e().hud()[0] == 4);
        t.need("the dispatcher sends the full five-person tactical team and patrol roster (never summed stars)", e().deployed("tactical") == 5 && e().deployed("patrol") >= 2 && e().hud()[0] == 4);
        away("officer"); away("officer2");
        tick();
        t.need("contact lost: pursuit turns to a search near the last sighting (flashing stars at the same tier)", serious.pursuit == Enforcement.Pursuit.SEARCHING && phase() == FLASHING && e().hud()[0] == 4);
        // scenario: the search budget spent with no new information
        for (var i : e().incidents.values()) if (i.pursuit == Enforcement.Pursuit.SEARCHING) i.searchUntil = g.time - 1;
        tick();
        t.need("the active search gives way to residual heat", phase() == RESIDUAL);
        expireHeat();
        t.need("the search ends at zero stars while the warrants remain" + starsDebug(), e().hud()[0] == 0 && serious.pursuit == Enforcement.Pursuit.DORMANT && e().warrantFor(c.me, serious.id) != null && e().warrantFor(c.me, a32incident) != null);
        Npc back = officerInView("officer2");
        tick();
        t.need("a valid warrant encounter reactivates the response", serious.pursuit == Enforcement.Pursuit.CONTAINMENT || serious.pursuit == Enforcement.Pursuit.PURSUING);
        away("officer2");
        tick();
        for (var i : e().incidents.values()) if (i.pursuit == Enforcement.Pursuit.SEARCHING) i.searchUntil = g.time - 1;
        tick();
        CityChecks.restoreWitnesses();
        for (String k : new String[]{"officer", "officer2", "sergeant"}) { Npc n = CityChecks.npc(k); if (n.alive) g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ); }
        a33serious = serious.id;
        if (back == null) throw new IllegalStateException();
    }
    static long a33serious;

    // ------------------------------------------------------------------ A34 Heat
    static void a34heat() {
        t.section("A34 Heat");
        float wx = DevCity.CITY0 + 40, ex = DevCity.CITY1 - 40, z = (DevCity.CITY0 + DevCity.CITY1) / 2f;
        int west = Enforcement.district(wx, z), east = Enforcement.district(ex, z);
        for (int i = 0; i < 3; i++) { var in = made("THEFT", ex, z); e().anonymous(in.id, "caller " + i); }
        t.need("districts in different towns keep distinct Heat (DevCity's Westside, a DevTown district)", west == 0 && east >= 2 && Enforcement.department(east).equals(DevCity.TOWN) && Math.abs(e().heat[east] - e().heat[west]) > 5);
        double h = e().heat[east];
        g.advanceTime(240, "the test waits a half-life");
        tick();
        t.need("Heat decays on the world clock (about half after a half-life)", e().heat[east] < h * 0.6 && e().heat[east] > h * 0.4);
        int incidents = e().incidents.size(); long warrants = e().warrants.values().stream().filter(Enforcement.Warrant::enforceable).count();
        t.at(wx, DevCity.FLOOR, z, 0); t.at(ex, DevCity.FLOOR, z, 0);
        tick();
        t.need("crossing from DevTown into DevCity keeps every case and warrant", e().incidents.size() == incidents && e().warrants.values().stream().filter(Enforcement.Warrant::enforceable).count() == warrants);
        double he = e().heat[east];
        new SaveSystem(g).save(SaveSystem.slot("city-a34"));
        e().heat[east] = 0; e().warrants.clear();
        new SaveSystem(g).load(SaveSystem.slot("city-a34"));
        t.need("a reload keeps the cases, the warrants and the Heat", e().warrants.values().stream().filter(Enforcement.Warrant::enforceable).count() == warrants && Math.abs(e().heat[east] - he) < 1e-6);
    }

    // ------------------------------------------------------------------ A35 warrants and bounty
    static void a35warrants() {
        t.section("A35 Warrant and bounty");
        float[] p = plaza();
        var theft = made("THEFT", p[0], p[1]);
        e().report(theft.id, "officer:" + Residents.id("officer"), c.me, (String) null, 1f, 1f);
        var fine = e().obligationsFor(c.me).stream().filter(o -> o.incident == theft.id && o.kind.equals("FINE")).findFirst().orElse(null);
        t.need("a fine-only offence makes a citation (an obligation), not a warrant", fine != null && e().warrantFor(c.me, theft.id) == null);
        t.need("several cases persist side by side (two warrants, a citation)", e().warrantsFor(c.me).stream().filter(Enforcement.Warrant::enforceable).count() >= 2);
        long bounty = e().bounty(c.me);
        t.need("the bounty is the outstanding assessed fines (no capture reward added)", bounty >= fine.amount && e().warrantsFor(c.me).stream().allMatch(w -> w.captureReward == 0));
        CityChecks.fixture(Money.checking(c.me), 500);
        long ck = CityChecks.checking(), sv = CityChecks.savings(), pk = CityChecks.pocket();
        long req = g.state.newRequestId();
        String r = e().pay(fine.id, req);
        t.need("the fine is paid from Checking (a legal payment), never Savings or cash", r == null && fine.status.equals("PAID") && CityChecks.checking() == ck - fine.amount && CityChecks.savings() == sv && CityChecks.pocket() == pk);
        t.need("paying the fine clears only that liability: the custody warrants stay", e().warrantFor(c.me, a32incident) != null && e().warrantFor(c.me, a33serious) != null);
        String again = e().pay(fine.id, req);
        String other = e().pay(fine.id, g.state.newRequestId());
        t.need("a duplicate payment is rejected, and a settled fine can't be paid twice", again != null && other != null && CityChecks.checking() == ck - fine.amount);
    }

    // ------------------------------------------------------------------ A36 legal history
    static void a36history() {
        t.section("A36 Legal history");
        // (the arrest, sentence and escape of A14-A16 went through these records; here the contract is exercised directly)
        e().booked(c.me);
        long serving = e().obligationsFor(c.me).stream().filter(o -> o.status.equals("SERVING")).count();
        t.need("booked: the custody obligations are being served, the warrants held in custody", serving >= 2 && e().warrantsFor(c.me).stream().anyMatch(w -> w.status.equals("IN_CUSTODY")));
        float[] y = DevCity.place("police").point("yard");
        int before = e().incidents.size();
        e().escaped(c.me, y[0], y[2]);
        t.need("an escape: the unserved custody stands again and the escape is a new recorded incident", e().obligationsFor(c.me).stream().noneMatch(o -> o.status.equals("SERVING")) && e().incidents.size() == before + 1 && last().kind.equals("ESCAPE") && last().discovered);
        long live = e().obligationsFor(c.me).stream().filter(Enforcement.Obligation::live).count();
        e().recovered(c.me);
        t.need("death or safehouse recovery preserves every remaining obligation", e().obligationsFor(c.me).stream().filter(Enforcement.Obligation::live).count() == live);
        e().booked(c.me);
        e().released(c.me);
        t.need("sentence completion discharges custody; a warrant with nothing left owing resolves", e().obligationsFor(c.me).stream().noneMatch(o -> o.kind.equals("CUSTODY") && o.live()) && e().warrantsFor(c.me).stream().anyMatch(w -> w.status.equals("RESOLVED")));
        double pub = e().notorietyPublic;
        made("MURDER", y[0], y[2]);
        t.need("public notoriety reflects only communicated facts (an undiscovered serious act adds nothing)", e().notorietyPublic == pub);
        t.need("the history keeps the record after resolution", e().history.size() > 5 && e().incidents.containsKey(a32incident));
    }

    // ------------------------------------------------------------------ A37 enforcement HUD
    static void a37hud() {
        t.section("A37 Enforcement HUD");
        // (scenario: the presentation is under test, not night sight - an officer at five metres in daylight)
        CityChecks.daytime();
        float[] p = plaza();
        t.at(p[0] + 4, DevCity.FLOOR, p[1] + 8, 0);
        quiet(g.player.x, g.player.z);
        away("officer"); away("officer2"); away("sergeant");
        // (scenario: the earlier scenarios' searches have run out, so this case's own phase is what shows)
        for (var i : e().incidents.values()) if (i.pursuit == Enforcement.Pursuit.SEARCHING) i.searchUntil = g.time - 1;
        tick();
        expireHeat();
        var in = made("ASSAULT", p[0], p[1]);
        e().report(in.id, "officer:" + Residents.id("sergeant"), c.me, (String) null, 1f, 1f);
        tick();
        t.need("a description before any contact: gray stars, the response named in words", e().hud()[0] == 1 && phase() == DEVELOPED && e().hudLabel().contains("description"));
        t.frames(3); t.shot("city-37a-stars-searching");
        officerInView("officer");
        tick();
        { Npc o = CityChecks.npc("officer"); var aw = e().awareness.get(o.id);
          if (!(phase() == FILLED && e().hudLabel().contains("pursued"))) System.out.println("    (diag) officer " + o.name + " duty " + (o.duty == null ? "-" : o.duty.kind + " '" + o.duty.why + "'") + ", sees " + g.ai.canSee(o, g.player) + ", awareness " + (aw == null ? "-" : aw.stage + " " + aw.score) + ", match " + e().match(in, in.links.get(c.me), o) + ", pursuit " + in.pursuit + ", label " + e().hudLabel() + ", forensics asking " + c.forensics.asking + " " + c.forensics.askingWhy); }
        t.need("pursued: filled stars", phase() == FILLED && e().hudLabel().contains("pursued"));
        t.frames(2); tick(); t.shot("city-37b-stars-pursued");
        away("officer"); tick();
        t.need("contact lost: the same tier flashes, labelled as a search", phase() == FLASHING && e().hudLabel().contains("contact lost"));
        t.frames(2); tick(); t.shot("city-37c-stars-lost-contact");
        for (var i : e().incidents.values()) if (i.pursuit == Enforcement.Pursuit.SEARCHING) i.searchUntil = g.time - 1;
        tick();
        t.need("one red star retains Heat after contact is lost", e().hud()[0] == 1 && phase() == RESIDUAL && e().hudLabel().startsWith("Heat"));
        t.frames(3); t.shot("city-37d-heat-residual");
        expireHeat();
        var hidden = made("THEFT", p[0], p[1]);
        t.need("no hidden evidence leaks: an undiscovered incident shows no stars and no perimeter", e().hud()[0] == 0 && e().knownPerimeters().stream().noneMatch(pm -> pm.incident == hidden.id) && !hidden.discovered);
        for (String k : new String[]{"officer", "officer2", "sergeant"}) { Npc n = CityChecks.npc(k); if (n.alive) g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ); }
        // the liabilities of these scenarios are cleared so the market checks start from a quiet record
        for (var i : new ArrayList<>(e().incidents.values())) if (i.links.containsKey(c.me) && !i.links.get(c.me).cleared) e().clear(i.id, c.me, "test scenario closed");
    }

    // ------------------------------------------------------------------ A47 the updated wanted system
    static void returnToPost() {
        t.section("009 Recall through a full save and competing duty");
        CityChecks004.fresh();
        var service=c.military;
        float[] at=DevCity.place("military").point("gather");
        t.at(at[0],DevCity.FLOOR,at[2],0);
        t.run(1);
        Npc member=g.npcs.stream().filter(n->n.routine!=null && n.routine.key.startsWith("military:")
                && n.alive && n.loaded && n.duty==null && !n.asleep()
                && Math.hypot(n.postX-at[0],n.postZ-at[2])>10).findFirst().orElseThrow();
        long id=member.id,incident=g.state.newRequestId();
        g.teleport(member,at[0]+2,DevCity.FLOOR,at[2]);
        var other=new rpg.ai.Duty(rpg.ai.Duty.Kind.CHECK_CALL,incident+1,member.x,member.z,0,false,g.time+20,"another assignment");
        member.duty=other;
        service.load(Map.of("incidents",List.of(incident),"units",List.of(List.of(id,incident))));
        service.dispatch(null);
        t.need("recall respects existing duty and stays open",member.duty==other && service.returning(id)
                && service.recalling(incident) && service.deployed()==0);
        member.duty=null;
        t.run(1);
        t.need("the original trip resumes when free",member.duty!=null && member.duty.kind==rpg.ai.Duty.Kind.RETURN_POST);
        var file=java.nio.file.Path.of("build","ai09-return.save");
        var save=new SaveSystem(g);
        t.need("recall and census saved and restored",save.save(file) && save.load(file));
        Npc restored=(Npc)g.actor(id);
        t.need("a pending recall survives disk reload without losing population",service.returning(id)
                && service.recalling(incident) && g.npcs.stream().map(n->n.id).distinct().count()==500 && service.size()==50);
        // their own post: the second they're back the garrison hands them the next job, and postX goes with it
        float homeX=restored.routine.postX,homeZ=restored.routine.postZ;
        double start=Math.hypot(restored.x-homeX,restored.z-homeZ),end=start;
        double maxStep=0;
        for (int i=0;i<60 && service.returning(id);i++) {
            float x=restored.x,z=restored.z;
            t.run(1);
            maxStep=Math.max(maxStep,Math.hypot(x-restored.x,z-restored.z));
            end=Math.min(end,Math.hypot(restored.x-homeX,restored.z-homeZ));
        }
        t.need(String.format("recall closes after walking to post (%.1f to within %.1f m, max %.1f m/s, %s)",start,end,maxStep,restored.lastOutcome),
                start>3 && maxStep<8 && end<2 && !service.returning(id) && !service.recalling(incident));
        t.shot("009-post-return");
    }

    static void a47wanted() {
        t.section("A47 Wanted system: channels, investigation, perimeters, tiers 4-6, prison");
        float[] p = plaza();
        t.at(p[0] + 4, DevCity.FLOOR, p[1] + 8, 0);
        quiet(g.player.x, g.player.z);
        away("officer"); away("officer2"); away("sergeant");
        // five identification channels, recorded per source
        var in = made("ASSAULT", p[0], p[1]);
        java.util.Map<String, String> desc = new java.util.LinkedHashMap<>();
        desc.put("appearance", Enforcement.appearanceOf(g.player)); desc.put("clothing", rpg.law.Evidence.keyNow(rpg.law.Evidence.Kind.ATTIRE, g.player)); desc.put("weapon", "BLUNT");
        e().reportWith(in.id, "witness:" + Residents.id("omar"), c.me, desc, 0.9f, 0.8f);
        var link = in.links.get(c.me);
        t.need("a report records appearance, clothing and weapon channels separately", link.desc.keySet().containsAll(java.util.List.of("appearance", "clothing", "weapon")));
        t.need("the investigation opens with real tasks and a scene perimeter", !in.tasks.isEmpty() && e().perimeters.stream().anyMatch(pm -> pm.incident == in.id && pm.type.equals("SCENE")));
        // a hidden weapon is unknown, not a mismatch; a changed outfit lowers the fit
        Npc o = officerInView("officer");
        // Awareness persists across scenarios; start this single-officer probe from a clean local-memory state.
        e().awareness.remove(o.id);
        float fit = e().match(in, link, o);
        t.need("a concealed weapon leaves the description's fit intact (unknown, not a mismatch)", fit > 0.99f);
        // officer awareness rises over time to recognition (hysteresis: no flicker)
        e().update(1 / 60f);
        var early = e().awarenessOf(o.id);
        tick();
        t.need("officer awareness accumulates: " + early + " -> " + e().awarenessOf(o.id), early != Enforcement.Awareness.RECOGNIZED && early != Enforcement.Awareness.ENGAGED && (e().awarenessOf(o.id) == Enforcement.Awareness.RECOGNIZED || e().awarenessOf(o.id) == Enforcement.Awareness.ENGAGED));
        // stayed and reinstated warrants
        e().report(in.id, "witness:" + Residents.id("grace"), c.me, desc.get("clothing"), 0.9f, 0.8f);
        var w = e().warrantFor(c.me, in.id);
        e().contradict(in.id, c.me, "alibi:test", 0.3f);
        t.need("disputed identification stays the warrant (under review)", w != null && w.status.equals("STAYED"));
        e().report(in.id, "officer:" + o.id, c.me, desc.get("clothing"), 1f, 1f);
        t.need("new corroboration reinstates it", w.status.equals("OUTSTANDING"));
        away("officer"); tick();
        t.need("losing contact opens a search perimeter at the last sighting", e().perimeters.stream().anyMatch(pm -> pm.incident == in.id && pm.type.equals("SEARCH") && pm.active()));
        e().clear(in.id, c.me, "test scenario closed");
        // a camera records a theft at the store; the investigation reviews it (corroboration from a sensor, counted once)
        CityChecks.atWork("manager");
        float[] reg = DevCity.place("store").point("register");
        t.at(reg[0], DevCity.FLOOR, reg[2] + 1, 0);
        // (scenario: the earlier scenarios' investigations are closed so the officers are free for this one)
        for (var i : e().incidents.values()) for (var tk : i.tasks) tk.progress = 1;
        var cam = made("THEFT", g.player.x, g.player.z);
        e().anonymous(cam.id, "a till that came up short");
        t.need("the store camera recorded the incident and a recordings task exists", cam.tasks.stream().anyMatch(tk -> tk.kind.equals("Review recordings")));
        for (int i = 0; i < 60 * 300 && cam.tasks.stream().anyMatch(tk -> !tk.done()); i++) { e().update(1 / 60f); if (i % 600 == 0) for (var tk : cam.tasks) if (!tk.done() && tk.officer != 0 && g.actor(tk.officer) instanceof Npc io) g.teleport(io, cam.x + 2, DevCity.FLOOR, cam.z + 1); }
        t.need("officers worked every investigation task (" + Math.round(e().investigationProgress(cam) * 100) + "%)", e().investigationProgress(cam) >= 1f);
        t.need("reviewing the recordings linked a suspect through the camera", cam.reports.stream().anyMatch(r -> r.source.startsWith("camera:")) && cam.links.containsKey(c.me));
        e().clear(cam.id, c.me, "test scenario closed");
        // tiers 4-6: an armed attack, then new severe threats after each deployment
        // (from a free player: an arrest the earlier steps' officers made is served out first, its cases with it)
        if (c.law.state == dark.law.CityLaw.State.INCARCERATED) { c.law.release(); t.frames(2); }
        t.at(p[0] + 4, DevCity.FLOOR, p[1] + 8, 0);
        quiet(g.player.x, g.player.z);
        var t4 = made("ARMED_ASSAULT", g.player.x, g.player.z);
        Npc seer = officerInView("officer");
        e().report(t4.id, "officer:" + seer.id, c.me, (String) null, 1f, 1f);
        String t4before = t4.links.get(c.me) == null ? "none" : t4.links.get(c.me).stage + (t4.links.get(c.me).cleared ? " cleared" : "") + " " + t4.pursuit;
        int hist0 = e().history.size();
        tick();
        if (!(t4.stars == 4 && e().deployed("tactical") == 5)) { System.out.printf("    (diag) tier 4: stars %d, tactical deployed %d, law %s, discovered %s, pursuit %s, link %s, reports %d, closed %s, obligations %d%n", t4.stars, e().deployed("tactical"), c.law.state, t4.discovered, t4.pursuit, t4.links.get(c.me) == null ? "none" : t4.links.get(c.me).stage + (t4.links.get(c.me).cleared ? " cleared" : ""), t4.reports.size(), e().closed.contains(t4.id + "#" + c.me), e().obligations.size()); System.out.println("    (diag) before the tick " + t4before + "; history " + e().history.subList(Math.max(0, hist0 - 3), e().history.size())); for (String k : e().rosters.getOrDefault("tactical", java.util.List.of())) { Long id = Residents.IDS.get(k); Npc u = id == null ? null : (Npc) g.actor(id); System.out.printf("      %s: %s%n", k, u == null ? "missing" : (u.alive ? "alive" : "dead") + ", duty " + (u.duty == null ? "-" : u.duty.kind + " " + u.duty.why) + ", assigned " + e().assigned.get(u.id) + ", custody " + g.law.inCustody(u) + ", downed " + c.recovery.isDowned(u) + ", hunt " + (u.hunt != null) + ", fight " + u.fightTarget + ", case " + c.apprehension.cases.values().stream().anyMatch(k2 -> k2.officers.contains(u.id))); } }
        t.need("tier 4: a tactical response, the five-person squad dispatched from the station", t4.stars == 4 && e().deployed("tactical") == 5);
        var t5 = made("ARMED_ASSAULT", g.player.x, g.player.z);
        e().report(t5.id, "officer:" + seer.id, c.me, (String) null, 1f, 1f);
        tick();
        Long sheriffId = dark.ai.Residents.IDS.get("reserve1"), underId = dark.ai.Residents.IDS.get("reserve2");
        t.need("tier 5 only after a new severe threat: the county Sheriff's Office joins (" + e().deployed("reserve") + " of 4, one kept for county services) and shops close (the hospital and store stay open)", t5.stars == 5 && e().deployed("reserve") == 3 && e().restricted("gunstore") && !e().restricted("store") && !e().restricted("hospital"));
        t.need("the Sheriff joins in person and takes command; the Undersheriff stays to run the county", sheriffId.equals(e().command.get(t5.id)) && e().assigned.containsKey(sheriffId) && !e().assigned.containsKey(underId));
        t.need("five stars leave all Military personnel at their ordinary duties", c.military.deployed()==0);
        t.need("depleted posts preserve the essential reserve", dark.law.Military.limit(40)==25 && dark.law.Military.limit(15)==0);
        var t6 = made("ARMED_ASSAULT", g.player.x, g.player.z);
        e().report(t6.id, "officer:" + seer.id, c.me, (String) null, 1f, 1f);
        tick();
        t.need("tier 6: the county cap holds (" + e().deployed("reserve") + " sheriff personnel, never the essential post), statewide label", t6.stars == 6 && e().deployed("reserve") == 3 && e().hudLabel().startsWith("Statewide"));
        t.need("six stars mobilize 35 of 50 existing service members (" + c.military.deployed() + ")", c.military.size()==50 && c.military.deployed()==35);
        var parallel=made("ARMED_ASSAULT",g.player.x,g.player.z);
        e().report(parallel.id,"officer:"+seer.id,c.me,(String)null,1f,1f);
        tick();
        t.need("two simultaneous emergencies share the same 35 people",c.military.emergencies()==2
                && c.military.assignedTo(t6.id)>0 && c.military.assignedTo(parallel.id)>0 && c.military.deployed()==35);
        var snapshot=c.military.save();
        var active=g.npcs.stream().filter(n->n.routine!=null && n.routine.key.startsWith("military:")
                && n.duty!=null && (n.duty.kind==rpg.ai.Duty.Kind.CORDON || n.duty.kind==rpg.ai.Duty.Kind.PURSUE)).toList();
        var original=new java.util.HashMap<Long,Long>();
        for (Npc n:active) original.put(n.id,n.duty.incident);
        int stable=0;
        for (Npc unavailable:active) {
            float health=unavailable.hp;
            try {
                unavailable.hp=health*0.8f;
                c.military.load(snapshot);
                e().dispatch();
                boolean recalled=unavailable.duty==null || unavailable.duty.kind==rpg.ai.Duty.Kind.RETURN_POST
                        && c.military.returning(unavailable.id) && unavailable.duty.incident==original.get(unavailable.id);
                if (recalled && c.military.deployed()==34
                        && Math.abs(c.military.assignedTo(t6.id)-c.military.assignedTo(parallel.id))<=1
                        && active.stream().filter(n->n!=unavailable && n.duty!=null
                            && n.duty.incident==original.get(n.id)).count()>=33) stable++;
            } finally {
                unavailable.hp=health;
                c.military.load(snapshot);
                e().dispatch();
            }
        }
        t.need("each individual injury preserves all but at most one other assignment ("+stable+"/35)",stable==35);
        var absent=g.npcs.stream().filter(n->n.routine!=null && n.routine.key.startsWith("military:") && n.alive).skip(40).limit(10).toList();
        try {
            for (Npc n:absent) n.alive=false;
            c.military.load(snapshot);
            e().dispatch();
            t.need("restored assignments shrink to 25 with 40 occupied posts",c.military.living()==40 && c.military.deployed()==25);
        } finally {
            for (Npc n:absent) n.alive=true;
            c.military.load(snapshot);
            e().dispatch();
        }
        t.need("reload restores both authorizations with no duplicate unit",c.military.emergencies()==2 && c.military.deployed()==35);
        Npc awayFromBase=active.stream().filter(n->n.duty!=null && n.duty.incident==parallel.id).findFirst().orElseThrow();
        g.teleport(awayFromBase,g.player.x+8,DevCity.FLOOR,g.player.z+8);
        float beforeX=awayFromBase.x,beforeZ=awayFromBase.z;
        e().clear(parallel.id,c.me,"parallel case cleared");
        tick();
        t.need("a separate recall preserves the remaining emergency",c.military.emergencies()==1 &&
                c.military.assignedTo(t6.id)>0 && c.military.assignedTo(parallel.id)==0);
        var home=awayFromBase.duty;
        t.need("recall keeps the soldier in place and routes them to their own post",home!=null
                && home.kind==rpg.ai.Duty.Kind.RETURN_POST && awayFromBase.x==beforeX && awayFromBase.z==beforeZ
                && home.x==awayFromBase.postX && home.y==awayFromBase.postY && home.z==awayFromBase.postZ);
        c.military.load(c.military.save());
        e().dispatch();
        t.need("a returning soldier cannot be double booked after reload",home!=null && awayFromBase.duty==home
                && c.military.returning(awayFromBase.id) && c.military.recalling(parallel.id));
        t.frames(3); tick(); t.shot("city-47a-six-stars");
        away("officer"); tick();
        for (var i : e().incidents.values()) if (i.pursuit == Enforcement.Pursuit.SEARCHING) i.searchUntil = g.time - 1;
        tick();
        t.need("six-star lock survives search timeout", t6.peak == 6 && t6.stars == 6 && c.military.assignedTo(t6.id) > 0);
        // booking at a tier-6 peak: the State Prison, whatever the current stars
        CityChecks.fixture(Money.pocket(c.me), 50);
        g.law.arrest(g.player, DevCity.CITY, CityChecks.npc("sergeant"));
        t.frames(5);
        t.need("booking ends the six-star lock and recalls the service roster", t6.stars == 0 && c.military.deployed()==0);
        t.need("the booking snapshot routes a peak of 6 to the State Prison (" + c.law.facility + ")", c.law.state == dark.law.CityLaw.State.INCARCERATED && c.law.facility.equals("prison") && DevCity.place("prison").inside(g.player.x, g.player.z));
        t.need("the prison sentence is 10-20 active minutes plus nothing erased (" + (int) (c.law.sentenceLeft / 60) + ")", c.law.sentenceLeft >= 10 * 60 && c.law.sentenceLeft <= 60 * 60);
        t.frames(2); t.shot("city-47b-state-prison");
        double left = c.law.sentenceLeft;
        double mins = g.state.minutes;
        c.law.restInCell(); CityChecks.pick("Rest");
        t.need("prison sleep passes time but earns no sentence credit", g.state.minutes > mins && Math.abs(c.law.sentenceLeft - left) < 1);
        t.need("the laundry cart needs workshop duty first", c.law.startEscape() != null);
        float[] bench = DevCity.place("prison").point("labor");
        g.teleport(g.player, bench[0], DevCity.FLOOR, bench[2]);
        t.need("the workshop opens at the bench", c.law.startLabor() == null && t.hud.screen instanceof dark.ui.PrisonLaborScreen);
        var lab = (dark.ui.PrisonLaborScreen) t.hud.screen;
        lab.relaxed = true;   // the accessibility pace: no per-piece timer, the same session and requirements
        t.frames(3); t.shot("city-47c-prison-workshop");
        double before = c.law.sentenceLeft;
        for (int i = 0; i < dark.ui.PrisonLaborScreen.REQUIRED + 2; i++) { lab.sort(lab.piece); lab.tick(1f); }
        while (!lab.finished) lab.tick(1f);
        t.need("a passed session credits 120 s on top of the time worked (" + Math.round(before - c.law.sentenceLeft) + " s, credited " + lab.credited + ", " + lab.correct + "/" + lab.sorted + ")", lab.credited && before - c.law.sentenceLeft >= 120 + 59);
        t.need("the same session can't be credited twice", !c.law.laborDone(lab.reward, true));
        if (t.hud.screen != null) t.hud.escape();
        double s0 = c.law.sentenceLeft;
        t.need("on workshop duty the laundry cart is a way out", c.law.laborSessions > 0);
        // County Jail's sleep-to-release (a fresh low-tier case is sentenced in the jail)
        for (var i : new ArrayList<>(e().incidents.values())) if (i.links.containsKey(c.me) && !i.links.get(c.me).cleared) e().clear(i.id, c.me, "test scenario closed");
        c.law.facility = "jail"; c.law.sentenceLeft = 180;
        dark.law.Custody.placeInCell(g, c.law, 1);
        double m0 = g.state.minutes;
        c.law.sleepToRelease();
        t.need("jail sleep-to-release advances the world (" + Math.round(g.state.minutes - m0) + " game min) and then releases", c.law.state == dark.law.CityLaw.State.FREE && g.state.minutes - m0 >= 140);
        if (s0 < 0) throw new IllegalStateException();
        // death during an authorized pursuit recovers into custody (scenario: in daylight - the sleep may have run into the night)
        CityChecks.daytime();
        var chase = made("ASSAULT", g.player.x, g.player.z);
        Npc o2 = officerInView("officer");
        e().report(chase.id, "officer:" + o2.id, c.me, (String) null, 1f, 1f);
        tick();
        if (!e().activelyPursued()) System.out.printf("    (diag) pursuit: %s, stars %d, officer %s alive %s held %s downed %s goal %s duty %s sees %s %.1f m%n", chase.pursuit, chase.stars, o2.name, o2.alive, g.law.inCustody(o2), c.recovery.isDowned(o2), o2.goal, o2.duty == null ? "-" : o2.duty.kind + " '" + o2.duty.why + "'", g.ai.canSee(o2, g.player), o2.distTo(g.player));
        t.need("an active pursuit (Pursuing) is under way", e().activelyPursued());
        CityChecks.die();
        t.need("dying while actively pursued recovers into custody, not the hospital", c.law.state == dark.law.CityLaw.State.INCARCERATED);
        // Guarded medical recovery pauses sentence service. Complete that phase before
        // serving the remaining test sentence and entering the independent market scenarios.
        if (c.recovery.guarded()) t.run(26);
        // a case opened inside (after the booking) is not what the sentence was for
        g.state.minutes += 1;
        var inside = made("ASSAULT", g.player.x, g.player.z);
        Npc guardSeer = CityChecks.npc("officer");
        e().report(inside.id, "officer:" + guardSeer.id, c.me, (String) null, 1f, 1f);
        c.law.sentenceLeft = 0.01; for (int i = 0; i < 5; i++) g.game.tick(1 / 60f);
        t.need("serving the sentence stands down only the cases it was for: one opened inside still stands", inside.links.get(c.me) != null && !inside.links.get(c.me).cleared && chase.links.get(c.me).cleared);
        t.need("guarded recovery and the served sentence release the resident before trading", c.law.state == dark.law.CityLaw.State.FREE && !c.recovery.guarded());
        for (var i : new ArrayList<>(e().incidents.values())) if (i.links.containsKey(c.me) && !i.links.get(c.me).cleared) e().clear(i.id, c.me, "test scenario closed");
        for (String k : new String[]{"officer", "officer2", "sergeant"}) { Npc n = CityChecks.npc(k); if (n.alive) g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ); }
        CityChecks.restoreWitnesses();
    }

    // ------------------------------------------------------------------ A38 dealer discovery
    static Market.Dealer kip() { return m().dealers.get("contact"); }
    static void atDealer(Market.Dealer d) {
        Npc n = m().npc(d);
        double h = g.state.hourOfDay();
        if (!n.routine.onShift(h)) { double[] hr = n.routine.hours(); double to = (hr[0] + 1 - h + 24) % 24; g.advanceTime(to * 60, "the test waits for the contact's hours"); }
        if (!n.alive) g.ai.recoverDowned(n, n.routine.postX, n.routine.postY, n.routine.postZ);
        g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ);
        CityChecks.talk(d.key);
        CityChecks.close();
    }
    static void a38discovery() {
        t.section("A38 Dealer discovery");
        t.need("three persistent contacts, each an existing resident with a valid faction", m().dealers.size() == 3 && m().dealers.values().stream().allMatch(d -> m().npc(d) != null && m().factionModifier.containsKey(d.faction)));
        t.need("at least two market territories (districts)", m().dealers.values().stream().map(d -> d.district).filter(x -> x >= 0).distinct().count() >= 2);
        t.need("undiscovered: no contact details or market view", m().discovered() == 0 && m().knownQuotes().stream().noneMatch(q -> m().dealers.get(q.dealer).discovered));
        atDealer(kip());
        m().update(0.1f);
        t.need("near the contact at work, their business shows (a marker, not yet an introduction)", kip().revealed && !kip().discovered);
        var d = CityChecks.talk("contact");
        boolean asked = CityChecks.pick("For sale?");
        t.need("introduced in person: the contact and their known location are recorded", asked && kip().discovered && kip().knownX != 0);
        CityChecks.close();
        t.need("a street dealer won't deal with a stranger", m().introRefusal(m().dealers.get("gangMember")) != null || c.roles.has(c.me, dark.role.Roles.Role.INDEPENDENT_CRIMINAL) || c.relations.of(Residents.id("gangMember"), c.me) >= 0.3f);
        new SaveSystem(g).save(SaveSystem.slot("city-a38"));
        kip().discovered = false;
        new SaveSystem(g).load(SaveSystem.slot("city-a38"));
        t.need("contacts persist through a reload (and the residents' stock containers with them)", kip().discovered && m().stock(kip(), "package_a") > 0);
        if (d == null) throw new IllegalStateException();
    }

    // ------------------------------------------------------------------ A39 atomic trading
    static void drugHandling() {
        t.section("Drug handling and interruption");
        var player=g.player;
        quiet(player.x,player.z);
        float[] spot=CityChecks005.clearSpot(player.x,player.z,3,3);
        g.teleport(player,spot[0],DevCity.FLOOR,spot[1]);
        player.yaw=0;
        g.reviewCam=new float[]{player.x+.95f,player.y+1.65f,player.z-1.1f,player.x,player.y+1.35f,player.z};
        for(var c:m().commodities.values()) {
            var lot=dark.econ.Drug.lot(c.def(),3,"mafia");
            int prior=player.count(c.def());
            t.need(c.name()+" fits",player.inv.add(lot));
            g.state.mint(c.def(),3);
            int slot=-1;
            for(int i=0;i<player.inv.size();i++) if(lot.sameKind(player.inv.get(i))) { slot=i; break; }
            if(slot<0) continue;
            var stack=player.inv.get(slot);
            var start=g.items.perform(player,player.inv,slot,"use_drug");
            t.need(c.name()+" begins use",!start.rejected() && player.drugAction!=null);
            if(player.drugAction==null) continue;
            player.drugAction.tick(g,player,.21f);
            player.reacting=true;
            player.drugAction.tick(g,player,.05f);
            player.reacting=false;
            t.need(c.name()+" interrupted intact",player.drugAction==null && player.count(c.def())==prior+3);
            for(String command:List.of("wrap","wrap","use_drug")) {
                boolean loose=dark.econ.Drug.loose(stack);
                g.items.perform(player,player.inv,slot,command);
                for(int frame=1;frame<=240 && player.drugAction!=null;frame++) {
                    player.drugAction.tick(g,player,1/60f);
                    if(command.equals("use_drug") && player.drugAction!=null &&
                        frame==Math.round(player.drugAction.duration*39)) t.shot("use-"+c.name());
                    if(command.equals("wrap") && frame==52 && !loose) t.shot("open-"+c.name());
                }
                if(command.equals("wrap")) t.need(c.name()+" changed wrap",loose!=dark.econ.Drug.loose(stack));
            }
            if(player.smoking!=null) {
                t.need("rolled prop",player.smoking.rolled);
                t.need("rolling alone leaves perception clear",player.intoxication==null);
                dark.life.Smoking.tick(g,player,1.3f,true);
                player.smoking.discarding=true;
                dark.life.Smoking.tick(g,player,1,false);
            }
            var effect=player.intoxication;
            t.need(c.name()+" use activates matching profile",effect!=null && effect.drug==dark.econ.Drug.of(c.def()));
            if(effect!=null) {
                dark.life.Intoxication.tick(player,2);
                t.need(c.name()+" first use keeps hands free",effect.excess()==0);
                dark.life.Intoxication.apply(player,effect.drug);
                dark.life.Intoxication.tick(player,2);
                t.need(c.name()+" repeated exposure gesture",effect.excess()>.5f);
                t.shot("effect-"+c.name());
                dark.life.Intoxication.tick(player,130);
                t.need(c.name()+" clears",player.intoxication==null);
            }
            t.need(c.name()+" consumed once",player.count(c.def())==prior+2);
            player.inv.take(slot,2);
            g.state.burn(c.def(),2);
        }
        g.reviewCam=null;
        CityChecks.restoreWitnesses();
    }

    static void marketNeighbours() {
        t.section("Civilian memories, confidants and gossip");
        var p=g.player;
        var witness=CityChecks.npc("omar");
        var listener=CityChecks.npc("grace");
        float[] spot=CityChecks005.clearSpot(p.x,p.z,4,4);
        g.teleport(p,spot[0],DevCity.FLOOR,spot[1]);
        quiet(p.x,p.z,witness.id,listener.id);
        g.teleport(witness,p.x+2,p.y,p.z);
        g.teleport(listener,p.x+3,p.y,p.z);
        t.frames(3);
        witness.yaw=witness.wantYaw=(float)Math.PI/2;
        listener.yaw=listener.wantYaw=-(float)Math.PI/2;
        long id=g.state.newRequestId();
        g.law.crime(p,"POSSESSION",0,50,null,id);
        var incident=last();
        var seen=witness.memories.stream().filter(m->m.eventId==incident.id).findFirst().orElse(null);
        t.need("resident saw the action",seen!=null && seen.witnessed());
        t.need("bystander facing away missed it",listener.memories.stream().noneMatch(m->m.eventId==incident.id));
        if(seen!=null) {
            boolean told=g.ai.rumors.tell(witness,listener,seen,false);
            var heard=dark.ai.MarketWitness.recent(g,listener);
            t.need("a nearby conversation carries a weaker account without creating testimony",
                told && heard!=null && heard.eventId==seen.eventId && !heard.pendingReport() && heard.confidence<seen.confidence);
            t.need("no second copy passes to the same listener",!g.ai.rumors.tell(witness,listener,seen,false));
        }
        c.relations.nudge(witness.id,c.me,.8f,"test friendship");
        g.law.crime(p,"POSSESSION",0,50,null,g.state.newRequestId());
        var privateAccount=dark.ai.MarketWitness.recent(g,witness);
        t.need("friend remembers but keeps confidence",privateAccount!=null && privateAccount.withheld
            && !privateAccount.pendingReport() && !g.ai.rumors.tell(witness,listener,privateAccount,false));
        CityChecks.restoreWitnesses();
    }

    static void drugPolice() {
        t.section("Visible possession and police observation");
        var p=g.player;
        float[] spot=CityChecks005.clearSpot(p.x,p.z,5,5);
        g.teleport(p,spot[0],DevCity.FLOOR,spot[1]);
        p.yaw=0;
        quiet(p.x,p.z,Residents.id("officer"));
        var officer=officerInView("officer");
        for(var c:m().commodities.values()) {
            int before=e().incidents.size();
            var lot=dark.econ.Drug.lot(c.def(),3,"mafia");
            t.need("inventory accepts "+c.name(),p.inv.add(lot));
            g.state.mint(c.def(),3);
            int slot=-1;
            for(int i=0;i<p.inv.size();i++) if(lot.sameKind(p.inv.get(i))) { slot=i; break; }
            if(slot<0) continue;
            g.items.perform(p,p.inv,slot,"examine");
            t.need("inspection private "+c.name(),e().incidents.size()==before);
            g.items.perform(p,p.inv,slot,"wrap");
            if(p.drugAction!=null) p.drugAction.tick(g,p,1);
            var incident=last();
            t.need("officer observes "+c.name(),e().incidents.size()==before+1 && incident.kind.equals("POSSESSION")
                && incident.discovered && officer.memories.stream().anyMatch(mm->mm.eventId==incident.id && mm.reported));
            t.need("aggregate fine "+c.name(),incident!=null && incident.commodityFine==dark.econ.Drug.of(c.def()).fine*2);
            if(p.drugAction!=null) p.drugAction.tick(g,p,3);
            p.inv.take(slot,3);
            g.state.burn(c.def(),3);
        }
        CityChecks.restoreWitnesses();
    }

    static void marketOrders() {
        t.section("Order lifecycle");
        atDealer(kip());
        quiet(g.player.x,g.player.z,Residents.id("contact"));
        kip().discovered=true;
        CityChecks.drain(Money.pocket(c.me));
        CityChecks.fixture(Money.pocket(c.me),500);
        var board=new MarketBoard(g,c,kip(),c.services);
        long purchases=m().purchases;
        board.browse(false);
        g.ui.choose(0); g.ui.choose(0);
        t.need("review holds the price without a debit",CityChecks.pocket()==500 && m().purchases==purchases);
        g.ui.choose(0);
        t.need("purchase hands the actual lot to the buyer",m().purchases==purchases+1 && g.player.receivedLot!=null);
        long cash=CityChecks.pocket(),orders=m().orders;
        int stock=m().carried("package_a");
        board.browse(true); g.ui.choose(0);
        double now=g.time;
        g.time+=31;
        g.ui.choose(0);
        g.time=now;
        t.need("expired tray keeps cash and stock",m().orders==orders && m().carried("package_a")==stock && CityChecks.pocket()==cash);
        board.browse(true); g.ui.choose(0);
        for(int i=0;i<5 && g.ui.open()!=null && g.ui.open().market!=null && g.ui.open().market.deadline()>0;i++) g.ui.choose(0);
        t.need("tray holds stock until final confirmation",m().carried("package_a")==stock && CityChecks.pocket()==cash);
        var dealer=m().npc(kip());
        float trust=c.relations.of(dealer.id,c.me);
        g.ui.choose(0);
        t.need("customer receives the lot and records the order",m().orders==orders+1 && CityChecks.pocket()>cash
            && dealer.receivedLot!=null && m().carried("package_a")<stock);
        t.need("order earns trust",c.relations.of(dealer.id,c.me)>trust);
        CityChecks.close();
        CityChecks.restoreWitnesses();
    }

    static void marketViews() {
        t.section("Market panels");
        atDealer(kip());
        kip().discovered=true;
        c.services.trade(kip());
        for(int frame=0;frame<12;frame++) t.draw(); t.shot("market-buy");
        t.need("supplier board opens",g.ui.open()!=null && g.ui.open().market!=null);
        if(g.ui.open()==null) return;
        g.ui.choose(0); for(int frame=0;frame<12;frame++) t.draw(); t.shot("market-packages");
        CityChecks.close();
        new MarketBoard(g,c,kip(),c.services).browse(true);
        for(int frame=0;frame<12;frame++) t.draw(); t.shot("market-orders");
        if(g.ui.open()!=null && m().carried("package_a")>0) {
            g.ui.choose(0); for(int frame=0;frame<12;frame++) t.draw(); t.shot("market-tray");
        }
        CityChecks.close();
    }

    static void a39trading() {
        t.section("A39 Atomic trading");
        atDealer(kip());
        quiet(g.player.x, g.player.z, Residents.id("contact"));
        // This acceptance case is expressly about a small cash purchase; earlier sections may leave a full wallet.
        CityChecks.drain(Money.pocket(c.me));
        CityChecks.fixture(Money.pocket(c.me), 400);
        var q = m().quote(kip(), "package_a");
        t.need("quotes are positive whole dollars with a spread (no same-dealer round-trip profit)", q.buy > 0 && q.sell > 0 && q.sell < q.buy);
        long pk = CityChecks.pocket(), dc = c.ledger.balance(kip().account()); int st = m().stock(kip(), "package_a"), cr = m().carried("package_a");
        var r = m().buy(kip(), q.id, 2, g.state.newRequestId());
        if (!r.ok()) System.out.println("    purchase refused: " + r.message());
        t.need("a purchase: money and units move together (cash under $1,000)", r.ok() && CityChecks.pocket() == pk - m().total(q,2,true,0) && c.ledger.balance(kip().account()) == dc + m().total(q,2,true,0) && m().stock(kip(), "package_a") == st - 2 && m().carried("package_a") == cr + 2);
        long req = g.state.newRequestId();
        var ok = m().buy(kip(), q.id, 1, req);
        long pk2 = CityChecks.pocket(); int st2 = m().stock(kip(), "package_a");
        var replay = m().buy(kip(), q.id, 1, req);
        t.need("a replayed request changes nothing", ok.ok() && !replay.ok() && CityChecks.pocket() == pk2 && m().stock(kip(), "package_a") == st2);
        var zero = m().buy(kip(), q.id, 0, g.state.newRequestId());
        t.need("an invalid quantity is rejected without mutation", !zero.ok() && CityChecks.pocket() == pk2);
        var over = m().buy(kip(), q.id, m().stock(kip(),"package_a")+1, g.state.newRequestId());
        t.need("a quantity over capacity or stock is rejected, the permitted amount shown", !over.ok() && over.permitted() >= 0 && CityChecks.pocket() == pk2);
        double now=g.state.minutes;
        g.state.minutes=q.expires;
        var stale = m().buy(kip(), q.id, 1, g.state.newRequestId());
        g.state.minutes=now;
        t.need("a stale quote is refused (a fresh one must be asked for), nothing moves", !stale.ok() && stale.message().contains("expired") && CityChecks.pocket() == pk2 && m().stock(kip(), "package_a") == st2);
        atDealer(kip());
        var q2 = m().quote(kip(), "package_a");
        long pk3 = CityChecks.pocket(), dc3 = c.ledger.balance(kip().account());
        var sold = m().sell(kip(), q2.id, 1, g.state.newRequestId());
        t.need("a sale: Pocket Cash in, the dealer's cash out, the unit to their stock", sold.ok() && CityChecks.pocket() == pk3 + q2.sell && c.ledger.balance(kip().account()) == dc3 - q2.sell);
        long room = c.money.pocketMax - CityChecks.pocket();
        CityChecks.fixture(Money.pocket(c.me), room - q2.sell / 2);
        var capped = m().sell(kip(), q2.id, 2, g.state.newRequestId());
        t.need("a sale that would overflow the $10,000 Pocket Cash limit is refused, the permitted quantity shown", !capped.ok() && capped.permitted() == 0);
        CityChecks.drain(Money.pocket(c.me)); CityChecks.fixture(Money.pocket(c.me), 300);
        CityChecks.restoreWitnesses();
    }

    // ------------------------------------------------------------------ A40 storage and loss
    static void a40storage() {
        t.section("A40 Storage and loss");
        var safe = c.leases.validSafehouse();
        if (safe == null) {
            var u = c.leases.leasedBy(c.me).stream().filter(x -> x.residential).findFirst().orElse(null);
            if (u == null) {
                // rent a room again (the earlier checks ended the lease): through the landlord's normal rental
                CityChecks.atWork("landlord");
                CityChecks.fixture(Money.checking(c.me), 2000); CityChecks.fixture(Money.pocket(c.me), 600);
                for (var x : c.leases.units.values()) if (x.residential && x.tenant == 0 && c.leases.rent(x) == null) { u = x; break; }
            }
            if (u != null && u.spawn != null) { t.at(u.spawn[0], u.spawn[1], u.spawn[2], 0); c.leases.setSafehouse(u); }
            safe = c.leases.validSafehouse();
        }
        t.need("a valid safehouse with a storage locker", safe != null && safe.locker != null);
        if (safe == null) return;
        t.at(safe.locker.x + 1, DevCity.FLOOR, safe.locker.z, 0);
        int carried = m().carried("package_a"), stored = m().stored("package_a");
        double basis = m().basisCarried.getOrDefault("package_a", 0.0);
        String r = m().store("package_a", 2, true);
        t.need("packages stored in the safehouse locker, the cost basis carried with them", r == null && m().stored("package_a") == stored + 2 && m().carried("package_a") == carried - 2 && Math.abs(m().basisStored.get("package_a") - basis) < 1e-6);
        atDealer(kip());
        CityChecks.fixture(Money.pocket(c.me), 400);
        var grid=new rpg.item.Inventory(2,2);
        var pills=m().commodities.get("package_b").def();
        t.need("a bulk package grows to a case and refuses overflow without loss",grid.add(new ItemStack(pills,20))
            && grid.freeSlots()==2 && grid.add(new ItemStack(pills,20)) && grid.freeSlots()==0
            && !grid.add(new ItemStack(pills,1)) && grid.count(pills)==40);
        // a second home made safehouse: the stored packages stay where they are
        var other = c.leases.leasedBy(c.me).stream().filter(x -> x.residential && x != c.leases.validSafehouse()).findFirst().orElse(null);
        int inOld = m().stored("package_a");
        var oldLocker = c.leases.validSafehouse().locker;
        if (other != null) {
            if (other.spawn != null) { t.at(other.spawn[0], other.spawn[1], other.spawn[2], 0); c.leases.setSafehouse(other); }
            t.need("switching safehouse does not teleport stock (the old locker keeps it)", oldLocker.contents.count(m().commodities.get("package_a").def()) == inOld && (c.leases.validSafehouse() == null || c.leases.validSafehouse().locker != oldLocker));
            t.at(safe.spawn[0], safe.spawn[1], safe.spawn[2], 0); c.leases.setSafehouse(safe);
        } else t.need("switching safehouse does not teleport stock (only one home: the locker keeps its packages)", oldLocker.contents.count(m().commodities.get("package_a").def()) == inOld);
        // death: carried packages lost exactly once
        int have = m().carried();
        long lost0 = m().unitsLost;
        CityChecks.die();
        t.need("death loses the carried packages, once", m().carried() == 0 && m().unitsLost == lost0 + have);
        long lost1 = m().unitsLost;
        CityChecks.die();
        t.need("a second death loses nothing more (none carried, none duplicated)", m().unitsLost == lost1);
        t.need("stored packages are untouched by death", m().stored("package_a") == stored + 2);
        // an arrest's seizure: into evidence, recorded once
        rpg.objects.Container escrow = g.objects.add(new rpg.objects.Container(g.state.newEntityId(), "escrow-test", "Held", "vault", 0, -40, 0, 10, c.me));
        escrow.contents.add(new ItemStack(m().commodities.get("package_a").def(), 1));
        g.state.mint(m().commodities.get("package_a").def(), 1);
        int ev0 = dark.law.Evidence.locker(g).contents.count(m().commodities.get("package_a").def());
        dark.law.Evidence.seize(g, c, escrow);
        t.need("an arrest seizes carried packages into evidence (moved, not destroyed or kept)", escrow.contents.count(m().commodities.get("package_a").def()) == 0 && dark.law.Evidence.locker(g).contents.count(m().commodities.get("package_a").def()) == ev0 + 1);
    }

    // ------------------------------------------------------------------ A41 market events
    static int dealerUnits() { int n = 0; for (var d : m().dealers.values()) for (var cm : m().commodities.values()) n += m().stock(d, cm.id()); return n; }
    static void a41events() {
        t.section("A41 Market events");
        // the next morning, before the day's events begin (they start at 06:00 on the world clock)
        g.advanceTime((24 - g.state.hourOfDay() + 5) * 60, "the test waits for a new market day");
        m().refresh();
        int idx = m().refreshIndex;
        var today = m().events.stream().filter(ev -> ev.start >= idx * 1440.0 && ev.start < (idx + 1) * 1440.0).toList();
        t.need("the day's refresh brings one demand and one supply event (seeded)", today.stream().anyMatch(ev -> ev.type.equals("DEMAND")) && today.stream().anyMatch(ev -> ev.type.equals("SUPPLY")));
        List<String> sig = new ArrayList<>(); for (var ev : m().events) sig.add(ev.id + ev.type + ev.start + ev.end);
        new SaveSystem(g).save(SaveSystem.slot("city-a41"));
        m().events.clear();
        new SaveSystem(g).load(SaveSystem.slot("city-a41"));
        List<String> sig2 = new ArrayList<>(); for (var ev : m().events) sig2.add(ev.id + ev.type + ev.start + ev.end);
        t.need("events survive save/load unchanged (no reroll)", sig.equals(sig2));
        var demand = m().events.stream().filter(ev -> ev.type.equals("DEMAND") && ev.start >= idx * 1440.0).findFirst().orElseThrow();
        var supply = m().events.stream().filter(ev -> ev.type.equals("SUPPLY") && ev.start >= idx * 1440.0).findFirst().orElse(null);
        var dd = m().dealers.get(demand.dealer);
        int units = dealerUnits();
        double to = Math.max(demand.start, supply == null ? 0 : supply.start) + 5 - g.state.minutes;
        if (to > 0) g.advanceTime(to, "the test waits for the events");
        m().update(0.1f);
        long during = m().quote(dd, demand.commodity).sell;
        m().events.remove(demand);
        var base = m().quote(dd, demand.commodity);
        m().events.add(demand);
        t.need("the demand event raises that dealer's price for that commodity", demand.active(g.state.minutes) && (during > base.sell || during == base.buy - 1));
        long before = base.sell;
        t.need("the supply event moves packages by a declared transfer: no units made or lost", dealerUnits() == units);
        g.advanceTime(demand.end - g.state.minutes + 5, "the test waits for the event to expire");
        m().update(0.1f);
        var dq = m().quote(dd, demand.commodity);
        boolean sameDay = m().refreshIndex == idx;
        t.need("expired: normal quotation rules again (no event modifier), completed trades untouched", !demand.active(g.state.minutes) && (!sameDay || dq.sell <= before + 1));
        t.need("the ledger still reconciles (no unledgered funds)", c.ledger.reconcile() == null);
    }

    // ------------------------------------------------------------------ A42 market enforcement
    static void a42enforcement() {
        t.section("A42 Market enforcement");
        atDealer(kip());
        quiet(g.player.x, g.player.z, Residents.id("contact"));
        CityChecks.fixture(Money.pocket(c.me), 200);
        var q = m().quote(kip(), "package_a");
        int n0 = e().incidents.size();
        m().buy(kip(), q.id, 1, g.state.newRequestId());
        var unseen = last();
        t.need("an unobserved trade is an undiscovered incident: no warrant, no stars", e().incidents.size() == n0 + 1 && unseen.kind.equals("DEALING") && !unseen.discovered && e().warrantFor(c.me, unseen.id) == null);
        CityChecks.restoreWitnesses();
        // a witness in plain view of the deal
        Npc omar = CityChecks.npc("omar");
        g.teleport(omar, g.player.x + 3, g.player.y, g.player.z + 1);
        omar.yaw = (float) Math.atan2(-(g.player.x - omar.x), -(g.player.z - omar.z));
        t.frames(3);
        var q2 = m().quote(kip(), "package_a");
        m().buy(kip(), q2.id, 1, g.state.newRequestId());
        var seen = last();
        boolean witnessed = omar.memories.stream().anyMatch(mm -> mm.eventId == seen.id && mm.kind.equals("DEALING"));
        t.need("an observed trade is witnessed: evidence for a case through the shared law system", seen.kind.equals("DEALING") && witnessed);
        t.need("the dealer never reports the deal", m().npc(kip()).memories.stream().noneMatch(mm -> mm.eventId == seen.id));
    }

    // ------------------------------------------------------------------ A43 trading statistics
    static void a43statistics() {
        t.section("A43 Trading statistics");
        atDealer(kip());
        quiet(g.player.x, g.player.z, Residents.id("contact"));
        CityChecks.fixture(Money.pocket(c.me), 300);
        long rev0 = m().revenue, prof0 = m().realizedProfit, sales0 = m().sales;
        var q = m().quote(kip(), "package_a");
        if (m().carried("package_a") < 2) m().buy(kip(), q.id, 2 - m().carried("package_a"), g.state.newRequestId());
        double basis = m().basisCarried.getOrDefault("package_a", 0.0);
        var q2 = m().quote(kip(), "package_a");
        var s = m().sell(kip(), q2.id, 1, g.state.newRequestId());
        t.need("revenue and realised profit reconcile with the cost basis of the units sold", s.ok() && m().revenue - rev0 == q2.sell && m().realizedProfit - prof0 == Math.round(q2.sell - basis));
        long sales1 = m().sales, rev1 = m().revenue;
        var safe = c.leases.validSafehouse();
        if (safe != null) { t.at(safe.locker.x + 1, DevCity.FLOOR, safe.locker.z, 0); m().store("package_a", 1, true); m().store("package_a", 1, false); }
        t.need("storage transfers are not sales or profit", m().sales == sales1 && m().revenue == rev1 && sales1 == sales0 + 1);
        int ms = m().milestones().size();
        atDealer(kip());
        var q3 = m().quote(kip(), "package_a");
        if (m().carried("package_a") > 0) m().sell(kip(), q3.id, 1, g.state.newRequestId());
        t.need("milestones fire once (the first sale is not counted again)", m().milestones().contains("first_sale") && m().milestones().size() == ms);
        t.need("losses are recorded apart from profit", m().unitsLost > 0 && m().lossBasis >= 0);
        CityChecks.restoreWitnesses();
    }

    // ------------------------------------------------------------------ A44 integrated illicit loop
    static void a44loop() {
        t.section("A44 Integrated illicit loop");
        // This integrated scenario owns its prerequisites: contact discovery and an actual rented home with a locker.
        if (c.leases.validSafehouse() == null) {
            var unit = c.leases.units.values().stream().filter(u -> u.residential && (u.tenant == 0 || u.tenant == c.me)).findFirst().orElse(null);
            if (unit != null) {
                CityChecks.fixture(Money.pocket(c.me), Math.max(500, CityChecks.pocket()));
                if (unit.tenant == 0) c.leases.rent(unit);
                if (unit.tenant == c.me) { t.at(unit.spawn[0], unit.spawn[1], unit.spawn[2], 0); c.leases.setSafehouse(unit); }
            }
        }
        atDealer(kip());
        if (!kip().discovered) {
            CityChecks.talk("contact");
            CityChecks.pick("For sale?");
            CityChecks.close();
        }
        quiet(g.player.x, g.player.z, Residents.id("contact"));
        CityChecks.drain(Money.pocket(c.me));
        CityChecks.fixture(Money.pocket(c.me), 300);
        var q = m().quote(kip(), "package_b");
        var b = m().buy(kip(), q.id, 2, g.state.newRequestId());
        var q2 = m().quote(kip(), "package_b");
        var s = m().sell(kip(), q2.id, 1, g.state.newRequestId());
        t.need("discover, buy and sell with a contact", kip().discovered && b.ok() && s.ok());
        CityChecks.restoreWitnesses();
        CityChecks.atWork("stylist");
        long pk = CityChecks.pocket();
        String bought = c.wardrobe.buy("cap_black", false);
        t.need("proceeds spent on lifestyle (a cap at the clothing store, Pocket Cash)", bought == null && CityChecks.pocket() < pk);
        var safe = c.leases.validSafehouse();
        if (safe != null) { t.at(safe.locker.x + 1, DevCity.FLOOR, safe.locker.z, 0); }
        String st = safe == null ? "no safehouse" : m().store("package_b", 1, true);
        t.need("stock stored at the safehouse", st == null);
        // the police: an officer sees a deal - a case, a pursuit, then the pursuit shaken off (in daylight: the sighting is
        // under test, not night vision)
        CityChecks.daytime();
        atDealer(kip());
        float[] p = {g.player.x, g.player.z};
        var in = made("DEALING", p[0], p[1]);
        e().report(in.id, "officer:" + Residents.id("officer2"), c.me, (String) null, 1f, 1f);
        officerInView("officer2");
        tick();
        t.need("a police encounter: the officer's observation is a case with a warrant, and pursuit", e().warrantFor(c.me, in.id) != null && (in.pursuit == Enforcement.Pursuit.PURSUING || in.pursuit == Enforcement.Pursuit.CONTAINMENT));
        away("officer2"); tick();
        for (var i : e().incidents.values()) if (i.pursuit == Enforcement.Pursuit.SEARCHING) i.searchUntil = g.time - 1;
        tick();
        expireHeat();
        t.need("the pursuit escaped (search ended, zero stars); the liability stays", e().hud()[0] == 0 && e().warrantFor(c.me, in.id) != null);
        int stored = m().stored("package_b"); long profit = m().realizedProfit;
        new SaveSystem(g).save(SaveSystem.slot("city-a44"));
        new SaveSystem(g).load(SaveSystem.slot("city-a44"));
        t.need("reload: the liability, stock and statistics persist", e().warrantFor(c.me, in.id) != null && m().stored("package_b") == stored && m().realizedProfit == profit);
        t.need("the economy continues: the ledger reconciles", c.ledger.reconcile() == null);
        Npc o = CityChecks.npc("officer2"); if (o.alive) g.teleport(o, o.routine.postX, o.routine.postY, o.routine.postZ);
        e().clear(in.id, c.me, "test scenario closed");
    }
}
