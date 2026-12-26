package dark;

import static dark.CityChecks.*;

import dark.law.Dispatch;
import java.util.*;
import rpg.actor.Appearance;

/** Attention all units. CITY_ONLY=dispatcher */
final class CityChecksDispatch {
    private CityChecksDispatch() {}
    private static final String[] KINDS = {"THEFT", "ASSAULT", "MURDER", "VANDALISM", "TRESPASS", "LOCKPICKING", "ESCAPE", "DISORDERLY", "DEALING", "BRANDISHING", "ARMED_ASSAULT", "GUNFIRE", "EXPLOSION", "SERIOUS_VIOLENCE", "ROBBERY"};

    static void dispatcher() {
        t.section("Dispatch: what the radio says about you");
        g.ui.console.core.set("ai_disabled", "1");
        var w = c.wardrobe; var d = c.dispatch; var e = c.enforcement;
        int bad = 0; for (var id : w.catalog.keySet()) { var l = w.looks.get(id); if (l == null || l.type().isEmpty() || l.seen().isEmpty() || l.color().isEmpty()) bad++; }
        t.need("every garment in the catalog can be described (" + w.catalog.size() + ")", bad == 0 && w.looks.size() == w.catalog.size());
        bad = 0; for (var s : w.shop.values()) if (w.lookOf(s.sku) == null) bad++; for (var s : w.issuedDefs.values()) if (w.lookOf(s.sku) == null) { bad++; System.out.println("    no look: " + s.sku); }
        t.need("so can everything on the shelves and every uniform", bad == 0);

        // nobody saw it: nothing on the air
        float[] at = CityChecks005.clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 3, 4);
        g.teleport(g.player, at[0], dark.world.DevCity.FLOOR, at[1]); t.frames(60);
        dress("hoodie", "top"); dress("jeans", "legs"); w.remove("mask"); w.remove("hat"); t.frames(2);
        int before = d.log.size(); long id = e.newIncidentId("CHECK", 0);
        var in = e.incident(id, "THEFT", g.player, g.player.x, g.player.z);
        run(4);
        t.need("a crime nobody reported isn't read out", d.now == null && d.log.size() == before);
        e.reportWith(id, "witness:" + CityChecks005.res("officer2").id, 0, Map.of(), .5f, 1f); run(4);
        t.need("nor is one that nobody pinned on you", d.now == null && d.log.size() == before);
        var other = e.incident(e.newIncidentId("CHECK", 0), "ASSAULT", CityChecks005.res("officer2"), g.player.x, g.player.z);
        e.reportWith(other.id, "witness:" + CityChecks005.res("officer").id, CityChecks005.res("officer2").id, Map.of(), .9f, 1f); run(4);
        t.need("nor is somebody else's", d.now == null && d.log.size() == before);

        // now somebody talks
        e.reportWith(id, "witness:" + CityChecks005.res("officer").id, c.me, Map.of(), .9f, 1f); run(1.9);
        t.need("reported, and it's you: dispatch comes on", d.now != null && d.now.kind == Dispatch.Kind.REPORT);
        String said = d.now == null ? "" : d.now.text; System.out.println("[Dispatch] " + said);
        var top = w.lookOf(w.worn("top").sku); var legs = w.lookOf(w.worn("legs").sku);
        t.need("it has what you were wearing", said.contains(top.color()) && said.contains(legs.color()));
        t.need("it doesn't say armed when nobody saw a weapon", !said.toLowerCase().contains("armed") && !said.contains("weapon"));
        t.need("it types, it isn't dumped", d.now != null && d.now.read(g.time) < said.length());
        g.ui.settings.values.reducedMotion = false;
        view(at); t.shot("dispatch-1-typing"); run(d.now == null ? 0 : Math.max(0, d.now.card.closing() - (g.time - d.now.start) - 1.2)); t.shot("dispatch-2-done");
        run(6); t.need("then it gets out of the way", d.now == null);

        // new clothes, same crook
        dress("tee", "top"); dress("balaclava", "mask"); t.frames(3);
        long id2 = e.newIncidentId("CHECK", 0); var rob = e.incident(id2, "ROBBERY", g.player, g.player.x, g.player.z);
        e.reportWith(id2, "camera:till", c.me, Map.of("weapon", "CROSSBOW"), .95f, 1f); run(1.9);
        said = d.now == null ? "" : d.now.text; System.out.println("[Dispatch] " + said);
        t.need("a gun in the report gets a mention", said.contains("firearm"));
        t.need("a mask is described and the hair under it isn't", d.now != null && d.now.figure.containsKey("mask") && !d.now.figure.containsKey("hair"));
        CityChecksEvents.hour(23); run(d.now == null ? 0 : Math.max(0, d.now.card.closing() - (g.time - d.now.start) - 1.2)); view(at); t.shot("dispatch-3-masked-night");
        run(8);

        // a haircut and new shoes later, the file still says what it said
        int hair = g.player.look.hair; g.player.look.hair = hair == 0 ? 3 : 0;
        String was = in.links.get(c.me).desc.get("look:hair");
        e.reportWith(id, "witness:" + CityChecks005.res("officer2").id, c.me, Map.of(), .9f, 1f);
        t.need("a haircut afterwards doesn't change what they saw", was != null && was.equals(in.links.get(c.me).desc.get("look:hair")));
        g.player.look.hair = hair;

        // save, load: they still know what you looked like, and not what you look like now
        var kept = new TreeMap<>(in.links.get(c.me).desc);
        new rpg.SaveSystem(g).save(rpg.SaveSystem.slot("city-dispatch")); new rpg.SaveSystem(g).load(rpg.SaveSystem.slot("city-dispatch")); t.frames(5); e = c.enforcement; d = c.dispatch; w = c.wardrobe;
        in = e.incidents.get(id); var after = in == null || in.links.get(c.me) == null ? null : new TreeMap<>(in.links.get(c.me).desc);
        t.need("the description survives a save", kept.equals(after)); if (!kept.equals(after)) System.out.println("    before " + kept + "\n    after  " + after);
        if (in == null) return;

        // every kind of crime, over and over: grammar, holes, repeats
        Set<String> all = new HashSet<>(); int calls = 0, wrong = 0, longest = 0; List<String> show = new ArrayList<>();
        var skus = new ArrayList<>(w.shop.values()); Random r = new Random(7);
        for (String k : KINDS) for (int i = 0; i < 20; i++) {
            var x = e.incident(e.newIncidentId("CHECK", 0), k, g.player, g.player.x, g.player.z);
            e.reportWith(x.id, (i % 3 == 0 ? "camera:" : "witness:") + i, c.me, Map.of(), i % 4 == 0 ? .3f : .9f, 1f);
            var l = x.links.get(c.me); l.desc.keySet().removeIf(q -> q.startsWith("slot:") || q.equals("weapon"));
            var a = new Appearance(); a.skin = r.nextInt(12); a.hair = r.nextInt(Appearance.HAIRSTYLE_NAMES.length); a.hairColor = r.nextInt(Appearance.HAIR_COLORS); a.beard = r.nextInt(Appearance.BEARDS); a.female = i % 2 == 0; if (a.female) a.beard = 0;
            Dispatch.looks(a, l.desc.containsKey("slot:mask"), "", l.desc);
            for (String slot : new String[]{"top", "legs", "outer", "hat", "eyes", "mask"}) { if (r.nextInt(100) >= (slot.equals("top") || slot.equals("legs") ? 90 : 25)) continue; var fit = skus.stream().filter(q -> q.slot.equals(slot)).toList(); if (!fit.isEmpty()) l.desc.put("slot:" + slot, fit.get(r.nextInt(fit.size())).sku); }
            if (i % 5 == 0) l.desc.put("weapon", new String[]{"CROSSBOW", "DAGGER", "MACE", "AXE"}[i / 5 % 4]);
            for (var kind : new Dispatch.Kind[]{Dispatch.Kind.REPORT, Dispatch.Kind.UPDATE, Dispatch.Kind.CONTACT, Dispatch.Kind.LOST, Dispatch.Kind.RAISE}) {
                String s = d.rehearse(kind, x).text; calls++; all.add(s); longest = Math.max(longest, s.length());
                if (s.matches("(?s).*([{}]| ,|\\.\\.|  |,,|, \\.| \\.|\\ba a |\\ba an |\\bthe the |\\ba (?!one)[aeio]).*")) { if (wrong++ < 8) System.out.println("    reads badly: " + s); }
                if (kind == Dispatch.Kind.REPORT && i < 2 || i == 3 && show.size() < 45) show.add(kind + " " + k + ": " + s);
            }
            e.incidents.remove(x.id);
        }
        for (String s : show) System.out.println("[Dispatch] " + s);
        System.out.println("[Dispatch] " + calls + " calls, " + all.size() + " different, longest " + longest);
        t.need("no two calls the same in " + calls, all.size() > calls * .98);
        t.need("every one of them reads properly (" + wrong + " don't)", wrong == 0);
        t.need("none goes on for ever (" + longest + ")", longest < 420);
        for (var x : List.of(in, rob, other)) e.incidents.remove(x.id);
        w.remove("mask"); g.reviewCam = null; CityChecksEvents.hour(13); g.ui.console.core.set("ai_disabled", "0");
    }
    private static void run(double s) { double end = g.time + s; while (g.time < end) t.frames(2); }
    private static void view(float[] at) { g.reviewCam = null; t.frames(3); }
    /** The first thing on the shelf that somebody would call that. */
    private static void dress(String type, String slot) {
        for (var s : c.wardrobe.shop.values()) { var l = c.wardrobe.lookOf(s.sku); if (s.slot.equals(slot) && l != null && l.type().contains(type)) { c.wardrobe.wear(c.wardrobe.add(s.sku, s.name, s.slot, s.index, s.color, "scenario")); return; } }
        t.need("something to wear: " + type, false);
    }

    /** Your crimes only, quick, and dead air once you're dead or booked. CITY_ONLY=dispatchHush */
    static void dispatchHush() {
        t.section("Dispatch: minds its business");
        g.ui.console.core.set("ai_disabled", "1"); CityChecks004.fresh(); CityChecksEvents.hour(13);
        var d = c.dispatch; var e = c.enforcement; float[] at = CityChecks005.clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 3, 4);
        g.teleport(g.player, at[0], dark.world.DevCity.FLOOR, at[1]); dress("hoodie", "top"); dress("jeans", "legs"); run(1);
        int before = d.log.size(); var other = CityChecks005.res("officer2");
        // somebody else's crime, and a witness who swears it was you
        var in = e.incident(e.newIncidentId("CHECK", 0), "ASSAULT", other, at[0], at[1]);
        e.reportWith(in.id, "witness:" + CityChecks005.res("officer").id, c.me, Map.of(), .9f, 1f); run(4);
        t.need("somebody else did it: not a word, even with your name on it", d.now == null && d.log.size() == before); e.incidents.remove(in.id);
        // how long one takes, for real
        long id = crime("ROBBERY"); double t0 = g.time; while (d.now == null && g.time - t0 < 5) t.frames(1); double on = g.time;
        t.need("it comes on within a second (" + r(on - t0) + " s)", d.now != null && on - t0 < 1);
        int len = d.now == null ? 0 : d.now.text.length(); while (d.now != null && d.now.read(g.time) < len && g.time - on < 20) t.frames(1); double typed = g.time - on;
        if (d.now != null) { for (int i = 0; i < 30; i++) t.draw(); t.shot("hush-1-card"); }
        while (d.now != null && g.time - on < 30) t.frames(1); double all = g.time - on;
        System.out.println("[Dispatch] " + len + " letters: typed in " + r(typed) + " s, gone after " + r(all) + " s");
        t.need("typed in under four seconds, gone in under nine", typed < 4 && all < 9);
        // dead, mid-sentence
        crime("MURDER"); run(1.5); t.need("the radio's on you", d.now != null); int said = d.log.size();
        g.combat.bleedOut(g.player, 0); t.frames(3); t.need("dead: the card's gone that second", !g.player.alive && d.now == null); g.ui.draw(t.ui, t.win.width, t.win.height, false, 1 / 60f);
        for (int i = 0; i < 60 * 25 && (g.death.active || !g.player.alive); i++) { if (g.death.choosing()) g.death.proceed(); t.frames(1); }
        t.need("back on your feet", g.player.alive); e.reportWith(id, "camera:late", c.me, Map.of("weapon", "CROSSBOW"), .95f, 1f); run(12);
        t.need("nothing about it at the hospital door (" + d.log.subList(Math.min(said, d.log.size()), d.log.size()) + ")", d.now == null && d.log.size() == said); t.shot("hush-2-hospital");
        // booked, mid-sentence
        CityChecks004.fresh(); g.teleport(g.player, at[0], dark.world.DevCity.FLOOR, at[1]); run(1); crime("ASSAULT"); run(1.5); t.need("a new crime still gets read out", d.now != null); said = d.log.size();
        c.law.devCustody(false, 3); t.frames(5); t.need("booked: the card's gone", d.now == null); run(8); t.shot("hush-3-cell"); c.law.release(); run(12);
        t.need("and nothing when they let you out (" + d.log.subList(Math.min(said, d.log.size()), d.log.size()) + ")", d.now == null && d.log.size() == said);
        crime("THEFT"); run(1.5); t.need("a fresh one after that does", d.now != null);
        CityChecks004.fresh(); g.ui.console.core.set("ai_disabled", "0");
    }
    private static long n = 0;
    private static long crime(String kind) { long id = c.enforcement.newIncidentId("CHECK", 0); c.enforcement.incident(id, kind, g.player, g.player.x, g.player.z); c.enforcement.reportWith(id, "camera:till" + n++, c.me, Map.of(), .95f, 1f); return id; }
    private static String r(double v) { return String.format(Locale.ROOT, "%.1f", v); }
}
