package dark;

import astratto.util.Json;
import dark.world.DevCity;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import rpg.Ids;
import rpg.Rpg;
import rpg.SaveSystem;
import rpg.ai.Npc;

/** Alpha 0.0.2.0: a save is what changed, a load puts the town back together from it and the clock. CITY_ONLY=all020. */
final class CityChecks020 {
    private CityChecks020() {}
    private static final Path KEPT = Path.of("build", "rebuild.json"), FACTS = Path.of("build", "rebuild-facts.json");

    static void all() { rebuildHours(); rebuildFacts(); rebuildOldSave(); rebuildDamaged(); rebuildCell(); rebuildWrite();
        CityChecks004.fresh(); CityChecksQa.groupScenes();
        CityChecks004.fresh(); CityChecksQa.smokersLive();
        CityChecks004.fresh(); CityChecksChaos.gunlines();
        CityChecks004.fresh(); CityChecksQa.animalGaits();
        CityChecks004.fresh(); CityChecksQa.officerLights();
        CityChecks004.fresh(); CityChecksQa.temperaments();
        CityChecks004.fresh(); CityChecksQa.lockerGui();
        CityChecks004.fresh(); CityChecksQa.gunModelStress();
    }

    private static void hour(double h) {
        Rpg g = CityChecks.g;
        g.advanceTime(((h - g.state.hourOfDay()) % 24 + 24) % 24 * 60, "the check waits for the hour");
    }
    /** What the books say is missing or extra, worst case empty. */
    private static List<String> leaks() { return CityChecks.g.invariants.check(false).stream().filter(s -> s.startsWith("item")).sorted().toList(); }
    private static Map<String, Object> read(Path p) {
        try { return Json.parseObject(Files.readString(p, StandardCharsets.UTF_8)); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    private static Map<?, ?> record(Map<String, Object> root, long id) {
        for (Object o : Json.list(root, "people")) if (((Number) ((Map<?, ?>) o).get("id")).longValue() == id) return (Map<?, ?>) o;
        return null;
    }

    /** Everyone where the hour says, at four different hours, and the streets already full. */
    private static void town(String when) {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        double h = g.state.hourOfDay();
        int cast = 0, right = 0, stacked = 0, walled = 0;
        List<String> lost = new ArrayList<>();
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || c.hold(n) != null || n.duty != null || n.hunt != null) continue;
            if (!g.vox.navigation.validPoint(n.x, n.y, n.z, d -> true)) walled++;
            for (Npc o : g.npcs) if (o.id > n.id && o.alive && o.loaded && Math.abs(o.y - n.y) < 1 && Math.hypot(o.x - n.x, o.z - n.z) < 0.35) stacked++;
            if (c.population.visitors.containsKey(n.id) || c.military.enlisted(n.id) || n.routine == null) continue;
            cast++;
            float[] want = n.routine.bedtime(h) ? new float[]{n.homeX, n.homeZ} : n.routine.onShift(h) ? new float[]{n.routine.postX, n.routine.postZ} : null;
            // clocked on since the town was put back: they're on their way in, and that's right
            boolean setOff = n.routine.onShift(h) && !n.routine.onShift(h - 3 / 60.0);
            if (want == null || setOff || Math.hypot(n.x - want[0], n.z - want[1]) < 7) right++;
            else lost.add(String.format("%s %.1f m off", n.name, Math.hypot(n.x - want[0], n.z - want[1])));
        }
        int[] out = c.population.present();
        int street = out[0] + out[1] + out[2];
        t.need(when + ": the cast are in bed, at work or out, by the clock (" + right + "/" + cast + " " + lost + ")", cast > 20 && right == cast);
        t.need(when + ": the streets are filled for the hour on arrival (" + street + " of " + c.population.target() + ")", street >= c.population.target() * 0.95);
        t.need(when + ": nobody is inside anybody (" + stacked + ") and few stand off the floor plan (" + walled + ")", stacked == 0 && walled <= 5);
    }

    static void rebuildHours() {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        t.section("0.0.2.0: a load puts the town where the hour has it");
        Path file = Path.of("build", "rebuild-hours.json");
        for (double h : new double[]{3, 11, 20}) {
            hour(h); t.frames(30);
            var before = leaks();
            int alive = (int) g.npcs.stream().filter(n -> n.alive).count();
            t.need("saved", new SaveSystem(g).save(file));
            long start = System.nanoTime();
            t.need("loaded", new SaveSystem(g).load(file));
            System.out.printf("    (rebuild) %02.0f:00 load %.0f ms, save %d KB, %d people and %d things on record%n", h, (System.nanoTime() - start) / 1e6,
                    file.toFile().length() / 1024, Json.list(read(file), "people").size(), Json.list(read(file), "objects").size());
            town(String.format("%02.0f:00", h));
            t.need("same books, same heads (" + leaks() + ")", leaks().equals(before) && g.npcs.stream().filter(n -> n.alive).count() == alive);
            t.need("the player wakes at the hospital with no safehouse", c.leases.validSafehouse() != null || DevCity.place("hospital").inside(g.player.x, g.player.z));
            t.frames(120);
            long up = g.npcs.stream().filter(n -> n.alive && n.loaded && n.body != 0).count();
            t.need("and the town runs (" + up + " on their feet)", up > 60 && leaks().equals(before));
        }
    }

    static void rebuildFacts() {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        t.section("0.0.2.0: what changed is kept, what didn't isn't written");
        hour(11); t.frames(10);
        var before = leaks();
        Path file = Path.of("build", "rebuild-facts-live.json");
        // a passer-by shot dead, a resident with something new in their pocket, a grudge, and a door moved after the save
        Npc dead = g.npcs.stream().filter(n -> c.population.visitors.containsKey(n.id) && n.alive && n.loaded).findFirst().orElseThrow();
        Npc theo = CityChecks.npc("theo");
        g.give(theo, dark.item.CityItems.CHIPS, 3);
        int chips = theo.inv.count(dark.item.CityItems.CHIPS);
        theo.remember(new rpg.ai.Memory("ASSAULT", g.player.id, theo.id, DevCity.CITY, g.state.minutes, 1, "witnessed", g.state.newRequestId(), 1, "a check"), 24);
        g.combat.bleedOut(dead); t.frames(30);
        c.recovery.finish(dead); t.frames(30);
        var junk = dark.item.CityItems.CHIPS;
        for (int i = 0; i < 200; i++) { g.state.mint(junk, 1); g.objects.drop(new rpg.item.ItemStack(junk, 1), g.player.x + i % 20 * 0.2f, g.player.y + 0.05f, g.player.z + i / 20 * 0.2f); }
        t.frames(5);
        t.need("saved", new SaveSystem(g).save(file));
        var root = read(file);
        t.need("no routes, goals or street positions in the file", !Json.write(root).contains("\"routes\"") && Json.list(root, "people").stream().noneMatch(o -> ((Map<?, ?>) o).containsKey("goal")
                || ((Map<?, ?>) o).containsKey("x") && !((Map<?, ?>) o).containsKey("held") && !Boolean.FALSE.equals(((Map<?, ?>) o).get("alive"))));
        t.need("the dead and the changed are on record", record(root, dead.id) != null && record(root, theo.id) != null);
        long loose = Json.list(root, "objects").stream().filter(o -> "GroundItem".equals(((Map<?, ?>) o).get("kind"))).count();
        t.need("litter is capped (" + loose + " kept)", loose >= 100 && loose <= 200);
        var door = g.objects.everything().stream().filter(o -> o instanceof rpg.objects.Door d && Ids.fixture(d.id) && !d.locked && !d.open && d.save().equals(g.baseline.fixture(d.id))).map(o -> (rpg.objects.Door) o).findFirst().orElseThrow();
        door.locked = true; theo.memories.clear(); theo.inv.clear();
        t.need("loaded", new SaveSystem(g).load(file));
        t.need("the dead stay dead with a body to find", !dead.alive && g.objects.get(dead.corpse) instanceof rpg.objects.Corpse);
        t.need("what was in a pocket still is", theo.inv.count(dark.item.CityItems.CHIPS) == chips);
        t.need("what was done to them is still remembered", theo.memories.stream().anyMatch(m -> m.subject == g.player.id && m.detail.equals("a check")));
        t.need("a door nobody had touched is back as it was built", !door.locked);
        t.need("the books balance with the litter swept (" + leaks() + ")", leaks().equals(before));
        t.frames(60);
        t.need("and a minute on", leaks().equals(before));
    }

    /** A save out of 0.0.1.9, when everybody was written out in full. */
    static void rebuildOldSave() {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        t.section("0.0.2.0: a 0.0.1.9 save still loads");
        Path old = Path.of("build", "alpha-0019.json");
        try (var in = new java.util.zip.GZIPInputStream(Files.newInputStream(Path.of("src/test/resources/saves/alpha-0019.json.gz")))) { Files.copy(in, old, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        var root = read(old);
        t.need("loaded", new SaveSystem(g).load(old));
        int dead = (int) Json.list(root, "npcs").stream().filter(o -> Boolean.FALSE.equals(((Map<?, ?>) o).get("alive"))).count();
        t.need("the same dead (" + dead + ")", g.npcs.stream().filter(n -> !n.alive).count() == dead);
        t.need("the same money and cases", c.ledger.reconcile() == null && c.law.cases.size() == ((List<?>) ((Map<?, ?>) ((Map<?, ?>) root.get("city")).get("law")).get("cases")).size());
        t.need("every item accounted for (" + leaks() + ")", leaks().isEmpty());
        town("old save");
        long was = old.toFile().length();
        t.need("saved again", new SaveSystem(g).save(old));
        t.need(String.format("in the new shape, smaller (%d KB to %d KB)", was / 1024, old.toFile().length() / 1024), old.toFile().length() < was * 0.6 && Json.integer(read(old), "schema", 0) == SaveSystem.SCHEMA);
    }

    static void rebuildDamaged() {
        var t = CityChecks.t; var g = CityChecks.g;
        t.section("0.0.2.0: a damaged save falls back to the one before it");
        Path file = Path.of("build", "rebuild-damaged.json");
        var saves = new SaveSystem(g);
        t.need("saved twice", saves.save(file) && saves.save(file));
        try { Files.writeString(file, Files.readString(file).substring(0, 5000)); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        t.need("the one before it loads", saves.load(file));
    }

    static void rebuildCell() {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        t.section("0.0.2.0: a prisoner wakes in their cell");
        g.law.crime(g.player, "ASSAULT", dark.ai.Residents.id("theo"), 0, null, g.state.newRequestId());
        c.law.openCase(c.me).custody = 3;
        g.law.arrest(g.player, DevCity.CITY, CityChecks.npc("sergeant"));
        t.frames(10);
        Path file = Path.of("build", "rebuild-cell.json");
        double left = c.law.sentenceLeft;
        t.need("held, and saved", c.law.state == dark.law.CityLaw.State.INCARCERATED && new SaveSystem(g).save(file));
        t.need("loaded", new SaveSystem(g).load(file));
        t.need("in the block with the time still owed", dark.law.Custody.inside(c.law, g.player.x, g.player.z) && Math.abs(c.law.sentenceLeft - left) < 0.01 && g.law.inCustody(g.player));
        c.law.update((float) c.law.sentenceLeft + 1); t.frames(5);
        t.need("and released after", c.law.state == dark.law.CityLaw.State.FREE);
    }

    /** Half of a pair: writes a lived-in save for {@link #rebuildRead} to open in another process, where nothing lingers. */
    static void rebuildWrite() {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        t.section("0.0.2.0: a save for another session");
        hour(14); t.frames(60);
        g.give(CityChecks.npc("theo"), dark.item.CityItems.CHIPS, 2);
        c.flags.raise("check.rebuild", g.state.minutes);
        t.need("saved", new SaveSystem(g).save(KEPT));
        Map<String, Object> facts = new java.util.LinkedHashMap<>();
        facts.put("leaks", new ArrayList<>(leaks())); facts.put("minutes", g.state.minutes);
        facts.put("alive", (long) g.npcs.stream().filter(n -> n.alive).count());
        facts.put("dead", new ArrayList<>(g.npcs.stream().filter(n -> !n.alive).map(n -> n.id).toList()));
        facts.put("chips", (long) CityChecks.npc("theo").inv.count(dark.item.CityItems.CHIPS));
        facts.put("pocket", CityChecks.pocket()); facts.put("checking", CityChecks.checking());
        try { Files.writeString(FACTS, Json.write(facts)); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    static void rebuildRead() {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        t.section("0.0.2.0: that save in a fresh session");
        var f = read(FACTS);
        t.need("loaded", new SaveSystem(g).load(KEPT));
        t.need("the clock, the money and the flag came across", Math.abs(g.state.minutes - Json.num(f, "minutes", 0)) < 0.01 && CityChecks.pocket() == Json.lng(f, "pocket", -1)
                && CityChecks.checking() == Json.lng(f, "checking", -1) && c.flags.has("check.rebuild") && c.ledger.reconcile() == null);
        var dead = new HashSet<Long>(); for (Object o : Json.list(f, "dead")) dead.add(((Number) o).longValue());
        long alive = g.npcs.stream().filter(n -> n.alive).count();
        t.need("the same people are alive (" + alive + ") and the same are dead (" + dead.size() + ")", alive == Json.lng(f, "alive", -1) && g.npcs.stream().filter(n -> !n.alive).allMatch(n -> dead.contains(n.id)));
        t.need("what changed hands stayed changed", CityChecks.npc("theo").inv.count(dark.item.CityItems.CHIPS) == Json.lng(f, "chips", -1));
        t.need("every item is accounted for, as it was when saved (" + leaks() + ")", leaks().equals(Json.list(f, "leaks").stream().map(String::valueOf).toList()));
        town("fresh session");
        t.frames(300);
        t.need("and five seconds in, still (" + leaks() + ")", leaks().equals(Json.list(f, "leaks").stream().map(String::valueOf).toList()));
    }

    /** Everybody awake, watched through the hours the town changes over. Findings go to build/logs/town-watch.tsv. */
    static List<TownWatch> watchTown() {
        var t = CityChecks.t; var g = CityChecks.g;
        CityChecks004.fresh();
        float[] at = DevCity.place("plaza").point("gather");
        t.at(at[0], DevCity.FLOOR, at[2], 0);
        List<TownWatch> all = new ArrayList<>();
        for (double h : new double[]{6.4, 8.9, 12.5, 18.9, 22.9}) {
            hour(h); t.frames(120);
            var w = new TownWatch(g, String.format("%04.1f", h));
            for (int i = 0; i < 600; i++) { t.frames(6); w.sample(); }
            all.add(w);
            System.out.println("    (town) " + w.summary());
        }
        TownWatch.write(Path.of("build", "logs", "town-watch.tsv"), all);
        return all;
    }
    static void townWatch() {
        CityChecks.t.section("0.0.2.0: a minute of town life at five hours of the day");
        watchTown();
    }

    static void listedBugs() { seaBodies(); jailClothes(); stolenClothes(); }

    /** The dead float, wherever they went in: out at sea, or off the beach and carried out. */
    static void seaBodies() {
        var t = CityChecks.t; var g = CityChecks.g;
        t.section("0.0.2.0: the dead float in the sea");
        CityChecks004.fresh(); CityChecks.daytime();
        float z = g.vox.sizeZ() * .5f;
        t.at(2.5f, DevCity.FLOOR, z, 1.57f); t.frames(15);
        var cast = List.of("grace", "omar", "theo", "officer");
        for (int i = 0; i < cast.size(); i++) {
            Npc n = CityChecks.npc(cast.get(i));
            float x = -8 - i * 5, at = z + i * 3;
            boolean ashore = i == 1;   // dies on dry land, then goes in
            g.teleport(n, ashore ? 4 : x, ashore ? DevCity.FLOOR : g.fluids.seaSurface(x, at) + .7f, at);
            n.posePts = null;
            g.combat.bleedOut(n, 0);
            if (ashore) {
                t.frames(90);
                var lying = g.lastBodies.ragdoll(n.ragdoll);
                float[] pose = lying.p.clone();
                for (int k = 0; k < pose.length; k += 3) { pose[k] += x - lying.comX; pose[k + 1] += 1; }
                g.game.commands().ragdollPose(n.ragdoll, 0, 0, 0, pose);
            }
        }
        t.frames(300);
        int[] up = new int[cast.size()]; float[] off = new float[cast.size()];
        for (int f = 0; f < 30; f++) {
            t.frames(6);
            for (int i = 0; i < up.length; i++) {
                var rd = g.lastBodies.ragdoll(CityChecks.npc(cast.get(i)).ragdoll);
                if (rd == null) { off[i] = Float.NaN; continue; }
                off[i] = rd.comY - g.fluids.seaSurface(rd.comX, rd.comZ);
                if (g.fluids.ocean((int) Math.floor(rd.comX), (int) Math.floor(rd.comZ)) && Math.abs(off[i]) < .35f) up[i]++;
            }
        }
        g.reviewCam = new float[]{-4, DevCity.FLOOR + 3, z - 6, -14, DevCity.FLOOR - .4f, z + 4};
        try { t.shot("sea-bodies"); } finally { g.reviewCam = null; }
        for (int i = 0; i < up.length; i++)
            t.need(String.format("%s rides at the surface (%d/30 samples, %.2f m off it, lift %.2f)", cast.get(i), up[i], off[i], rpg.ai.AiSystem.buoyancy(CityChecks.npc(cast.get(i)))), up[i] >= 27);
    }

    private static boolean inmate(Npc n) {
        var on = CityChecks.c.wardrobe.people.getOrDefault(n.id, Map.of()).values();
        return n.look.top == 21 && !on.isEmpty() && on.stream().allMatch(gm -> gm.sku.startsWith("inmate_"));
    }
    private static List<String> wearing(Npc n) { return CityChecks.c.wardrobe.people.getOrDefault(n.id, Map.of()).values().stream().map(gm -> gm.sku).sorted().toList(); }

    /** A resident nicked the ordinary way is in jail clothes, still is after a load, and gets their own back. */
    static void jailClothes() {
        var t = CityChecks.t; var g = CityChecks.g;
        t.section("0.0.2.0: residents in jail clothes");
        CityChecks004.fresh(); CityChecks.daytime();
        Npc n = CityChecks.npc("inez"), by = CityChecks.npc("sergeant");
        var own = wearing(n);
        g.teleport(by, n.x + 1.5f, n.y, n.z);
        g.law.arrest(n, DevCity.CITY, by);
        n.arrestedUntil = g.state.minutes + 600;
        t.frames(30);
        t.need("in jail clothes once arrested " + wearing(n), inmate(n));
        Path file = Path.of("build", "rebuild-inmate.json");
        t.need("saved and loaded", new SaveSystem(g).save(file) && new SaveSystem(g).load(file));
        Npc back = CityChecks.npc("inez");
        t.frames(30);
        t.need("still held, still in jail clothes " + wearing(back), g.law.inCustody(back) && inmate(back));
        back.arrestedUntil = g.state.minutes;
        t.frames(30);
        t.need("own clothes back on release " + wearing(back), !g.law.inCustody(back) && !own.isEmpty() && wearing(back).equals(own));
    }

    /** Clothes off somebody's body, or lifted from a shop, stay with the police. What the player owns comes back. */
    static void stolenClothes() {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        t.section("0.0.2.0: stolen clothes are taken at booking");
        CityChecks004.fresh();
        var w = c.wardrobe;
        t.need("wearing a dead man's clothes", w.takeOutfit(CityChecks.npc("omar")) && w.wearingTaken());
        g.law.crime(g.player, "ASSAULT", dark.ai.Residents.id("theo"), 0, null, g.state.newRequestId());
        c.law.openCase(c.me).custody = 3;
        g.law.arrest(g.player, DevCity.CITY, CityChecks.npc("sergeant"));
        t.frames(10);
        t.need("booked into jail clothes", c.law.state == dark.law.CityLaw.State.INCARCERATED && w.worn("top") != null && w.worn("top").provenance.equals("issued:INMATE"));
        t.need("nothing stolen left on them or in the collection", !w.wearingTaken() && w.garments.stream().noneMatch(gm -> gm.provenance.startsWith("taken:")));
        c.law.update((float) c.law.sentenceLeft + 1); t.frames(5);
        t.need("released without the stolen clothes or the jail ones", c.law.state == dark.law.CityLaw.State.FREE && !w.wearingTaken()
                && w.garments.stream().noneMatch(gm -> gm.provenance.equals("issued:INMATE") || gm.provenance.startsWith("taken:")));
    }

    /** Nobody turns up behind a locked door, and everybody with a home can walk to it from where they turn up. */
    static void homeward() {
        var t = CityChecks.t; var g = CityChecks.g; var c = CityChecks.c;
        t.section("0.0.2.0: the walk home");
        CityChecks004.fresh(); hour(14);
        List<String> shut = new ArrayList<>();
        int walked = 0;
        var zones = c.population.zones();
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.routine == null || n.routine.home == null || c.hold(n) != null) continue;
            var z = zones.get(walked++ % zones.size());
            if (g.vox.navigation.route(z.x(), z.y(), z.z(), n.homeX, n.homeY, n.homeZ, d -> !d.locked || d.keeps(n.id), false, n.id, null, g.time) == null) shut.add(n.name + " from " + z.id() + " to " + n.routine.home);
        }
        t.need("a way home for everybody who has one (" + walked + " walked, no way: " + shut + ")", walked > 40 && shut.isEmpty());
    }

    /** The limits the watch has to stay inside, with room for one bad minute. Before they were fixed: 85 people at once, 46 echoes. */
    static void townRhythm() {
        var t = CityChecks.t; var g = CityChecks.g;
        t.section("0.0.2.0: people keep their own time");
        int street = java.util.Arrays.stream(CityChecks.c.population.present()).sum();
        t.need("a new town has people in it from the start (" + street + " of " + CityChecks.c.population.target() + ")", street >= CityChecks.c.population.target() * 0.9);
        var all = watchTown();
        int rush = all.stream().mapToInt(TownWatch::rush).max().orElse(99);
        int echoes = all.stream().mapToInt(w -> w.seen.get("parrot").size()).sum(), statues = all.stream().mapToInt(w -> w.seen.get("statue").size()).sum();
        int lost = all.stream().mapToInt(w -> w.seen.get("lost").size() + w.seen.get("treadmill").size() + w.seen.get("inside somebody").size()).sum();
        t.need("the town doesn't move as one (at most " + rush + " change activity in 3 s)", rush <= 20);
        t.need("nobody parrots the person next to them (" + echoes + ")", echoes <= 6);
        t.need("few stand about with nothing to do (" + statues + ")", statues <= 8);
        t.need("nobody is lost, walking on the spot or stood in somebody (" + lost + ")", lost == 0);
        t.need("people eat, and some sit down to it", all.stream().anyMatch(w -> w.pastimes.containsKey("eating sat down")));
        hour(23.9); t.frames(60);
        g.advanceTime(9 * 60, "sleeping"); t.frames(30);
        town("after a night's sleep");
    }
}
