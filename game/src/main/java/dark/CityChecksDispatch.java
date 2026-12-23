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
}
