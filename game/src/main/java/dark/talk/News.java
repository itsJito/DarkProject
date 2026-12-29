package dark.talk;

import dark.City;
import dark.law.Enforcement;
import java.util.HashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;

/** What really went on in this town, for folks to run they mouth about. You slept through it, somebody on the corner didn't. */
final class News {
    private final Rpg g; private final City city;
    private Map<String, Object> now = Map.of(); private double at = -1;
    News(Rpg g, City city) { this.g = g; this.city = city; }

    /** Cops know what's in the folder. Everybody else knows what you can see from the street. */
    Object get(String k, Npc n) {
        if (at < 0 || g.time < at || g.time - at > 3) { at = g.time; now = read(); }
        if (k.startsWith("case") && !n.watch()) return null;
        if (k.startsWith("pays") || k.startsWith("refuses")) return envelope(k, n);
        if (k.equals("turf.ours")) { var x = city.turf.last(); return x != null && x.to() != null && g.state.minutes - x.minutes() <= 1440 && ours(n, x.to()); }
        if (k.startsWith("turf")) { var x = city.turf.last(); return x == null || x.to() == null || g.state.minutes - x.minutes() > 1440 ? null : k.equals("turf") ? x.name().toLowerCase() : k.equals("turf.crew") ? crew(x.to()) : x.from() == null ? null : crew(x.from()); }
        if (k.startsWith("holds")) return holds(k, n);
        if (k.startsWith("robbed") || k.startsWith("breakin") || k.startsWith("score") || k.equals("botched")) return loss(k, n);
        return now.get(k);
    }
    private boolean ours(Npc n, dark.role.Roles.Role r) { var m = city.roles.crew(n.id); return m != null && m.role == r; }
    /** The shop nearest you that's payin' somebody, or told somebody no. You buy your bread there, you know. */
    private Object envelope(String k, Npc n) {
        var want = k.startsWith("pays") ? dark.role.Rackets.State.PAYING : dark.role.Rackets.State.REFUSED; dark.role.Rackets.Racket best = null; double d = 1e9;
        for (var r : city.rackets.rackets) {
            var p = r.state != want ? null : dark.world.DevCity.placeOrNull(r.place); if (p == null || city.stores.get(r.place) == null) continue;
            double x = Math.hypot(p.cx() - n.x, p.cz() - n.z) - (ours(n, r.crew) ? 500 : 0); if (x < d) { d = x; best = r; }
        }
        return best == null ? null : k.endsWith(".ours") ? (Object) ours(n, best.crew) : k.endsWith(".crew") ? crew(best.crew) : city.stores.get(best.place).name;
    }
    /** Simon, your losses list is clean, thank you. The one who got robbed knows what's gone, the block knows once it's reported, and the crew that did it been knew. */
    private Object loss(String k, Npc n) {
        var l = city.life.belongings.losses; var m = city.roles.crew(n.id); String crew = m == null ? null : m.role.name();
        for (int i = l.size() - 1; i >= 0; i--) {
            var x = l.get(i); if (g.state.minutes - x.at > 2 * 1440) break;
            boolean took = !x.took.isEmpty(), ours = x.thief == n.id || crew != null && crew.equals(x.crew);
            switch (k) {
                case "robbed" -> { if (x.owner == n.id && x.known && took) return x.what.toLowerCase(); }
                case "robbed.told" -> { if (x.owner == n.id && x.known && took) return x.reported; }
                case "breakin" -> { if (x.owner != n.id && !ours && x.reported && took) return x.what.toLowerCase(); }
                case "breakin.who" -> { if (x.owner != n.id && !ours && x.reported && took) return city.knownName(n, x.owner); }
                case "score" -> { if (ours && took) return x.what.toLowerCase(); }
                case "score.worth" -> { if (ours && took) return "$" + x.value; }
                case "botched" -> { if (ours && !took) return true; }
                default -> { }
            }
        }
        return null;
    }
    private Map<String, Object> read() {
        Map<String, Object> m = new HashMap<>();
        if (city.raids.fresh()) { var r = city.raids.last; m.put("raid", r.packages > 0 ? "packages" : r.guns > 0 ? "guns" : "empty"); if (r.packages > 1) m.put("raid.packages", r.packages); if (r.guns > 1) m.put("raid.guns", r.guns); m.put("raid.dumped", r.dumped > 0); }
        if (city.compounds.fresh()) { m.put("hit", city.compounds.last.hit.taken > 0 ? "cleaned" : "held"); m.put("hit.crew", crew(city.compounds.last.operator)); }
        for (var s : city.stores.stores.values()) if (!s.machine()) for (var l : s.lines.values()) {
            if (l.qty == 0 && l.def() != null) { m.putIfAbsent("out", l.name().toLowerCase()); m.putIfAbsent("out.at", s.name); }
            if (l.price > l.base * 1.2 && l.def() != null) { m.putIfAbsent("dear", l.name().toLowerCase()); m.putIfAbsent("dear.price", "$" + l.price); }
        }
        for (var e : g.state.recent(160)) {
            if (e.gameMinutes() < g.state.minutes - 360) continue;
            String p = e.payload() == null ? "" : e.payload().toLowerCase();
            switch (e.type()) {
                case "Broken" -> m.put("broken", p); case "GlassBroken" -> m.put("glass", true); case "FireLit" -> m.put("fire", true); case "AnimalBorn" -> m.put("litter", true);
                case "FurnitureWrecked" -> m.put("wrecked", p); case "ItemTaken" -> { if (p.contains("carried off by")) m.put("stolen", true); } default -> { }
            }
        }
        cases(m); return m;
    }
    /** The freshest one still open, and only what's in the folder. */
    private void cases(Map<String, Object> m) {
        Enforcement.Incident best = null;
        for (var in : city.enforcement.incidents.values()) if (in.discovered && in.pursuit != Enforcement.Pursuit.RESOLVED && (best == null || in.minutes > best.minutes)) best = in;
        if (best == null) return;
        m.put("case", city.law.offence(best.kind).label().toLowerCase()); m.put("case.where", Enforcement.districtName(best.district));
        Enforcement.Link l = null; for (var x : best.links.values()) if (!x.cleared && (l == null || x.confidence() > l.confidence())) l = x;
        if (l == null) return;
        for (var e : l.desc.entrySet()) if (e.getKey().equals("slot:top") || !m.containsKey("case.desc") && e.getKey().startsWith("slot:")) { String s = garment(e.getValue()); if (s != null) m.put("case.desc", s); }
        if (l.desc.get("weapon") != null) m.put("case.weapon", l.desc.get("weapon"));
        m.put("case.named", l.stage.ordinal() >= Enforcement.Stage.CONFIRMED.ordinal()); m.put("case.lead", l.stage.ordinal() >= Enforcement.Stage.PERSON_OF_INTEREST.ordinal());
    }
    /** The nearest building with a crew in it, if it's close enough that you'd know about it. */
    private Object holds(String k, Npc n) {
        dark.role.Compounds.Site best = null; double d = 90;
        for (var s : city.compounds.sites) if (s.op != null && s.op.life != dark.role.Compounds.Life.WITHDRAWN) { double x = Math.hypot(s.cx() - n.x, s.cz() - n.z); if (x < d) { d = x; best = s; } }
        return best == null ? null : k.equals("holds") ? crew(best.op.operator) : best.plan.name().toLowerCase();
    }
    static String crew(dark.role.Roles.Role r) { return switch (r) { case MAFIA -> "the Family"; case DEMONIOS -> "Los Demonios"; case KINFOLK -> "the Kinfolk"; case YAKUZA -> "the Yakuza"; default -> "somebody"; }; }
    /** "hoodie_black" is a black hoodie once a witness says it. */
    static String garment(String sku) {
        if (sku == null || sku.isBlank()) return null;
        String[] p = sku.toLowerCase().split("_"); StringBuilder b = new StringBuilder();
        for (int i = 1; i < p.length; i++) b.append(p[i]).append(' ');
        String s = b + p[0]; return ("aeiou".indexOf(s.charAt(0)) >= 0 ? "an " : "a ") + s;
    }
}
