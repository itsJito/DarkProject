package dark.law;

import dark.City;
import dark.role.Roles;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * The law enforcement records (the groundwork of the police database a future screen will browse): one read-only view
 * over everything the police hold on a person - their wanted level, every case they are linked to and at what stage,
 * their warrants and what they owe, whether they are in custody, where and when they were last placed, and how they
 * were described. It holds nothing of its own: Enforcement keeps the cases, warrants and obligations, Apprehension the
 * live response to residents; this only reads them, so it can never drift from them.
 *
 * <p>Residents have wanted levels like the player: the response tier of the worst live case against them (a suspect or
 * worse), one more while they are actively resisting or running from the police. A player employed by a police
 * department sees them (over heads and in the KLASP prompt), and can look them up here.
 */
public final class Records {
    public record CaseLine(long incident, String offence, String stage, String pursuit, int tier, double minutes, String district, int sources, String victim) {}
    public record WarrantLine(long id, String status, String jurisdiction, double issued, int severity, List<Long> incidents) {}
    public record ObligationLine(long id, long incident, String kind, long amount, long paid, String status) {}
    public record PersonFile(long id, String name, String title, int stars, String status, boolean inCustody, double custodyUntil,
                             List<CaseLine> cases, List<WarrantLine> warrants, List<ObligationLine> obligations,
                             Map<String, String> description, String lastPlaced, String response) {}

    private final Rpg g;
    private final City city;
    public Records(Rpg g, City city) { this.g = g; this.city = city; }

    private Enforcement e() { return city.enforcement; }

    /** Whether the player may look at the records (and see residents' wanted levels): employed by a police department. */
    public boolean access() { return city.roles.has(city.me, Roles.Role.LAW_ENFORCEMENT); }

    /** A person's wanted level, 0-6 (the player's own is the HUD's, from the pursuit). */
    public int stars(long who) {
        if (who == city.me) return e().hud()[0];
        if (g.actor(who) instanceof Npc n && (!n.alive || g.law.inCustody(n))) return 0;
        int s = 0;
        for (var in : e().incidents.values()) {
            var l = in.links.get(who);
            if (l == null || l.cleared || in.pursuit == Enforcement.Pursuit.RESOLVED) continue;
            if (l.stage.ordinal() < Enforcement.Stage.SUSPECTED.ordinal()) continue;
            s = Math.max(s, Math.max(1, in.tier));
        }
        if (s > 0 && city.apprehension != null && city.apprehension.resisting(who)) s++;
        return Math.min(Enforcement.MAX_STARS, s);
    }
    /** The stars the player is shown over a resident: only with access, only when there are some. */
    public int starsShown(Npc n) { return access() && n.alive ? stars(n.id) : 0; }
    /** The star a resident's wanted level shows as (the HUD's icons): pursued, lost, or the police responding. */
    public String starIcon(long who) {
        var a = city.apprehension == null ? null : city.apprehension.cases.get(who);
        if (a == null) return "wanted_copsresponding";
        return switch (a.step) {
            case FLEE, FIGHT, CONTACT, SURRENDER -> "wanted_inpursuit";
            case LAPSED -> "wanted_visuallost";
            default -> "wanted_copsresponding";
        };
    }
    /** Enforceable warrants against a person. */
    public List<WarrantLine> warrants(long who) {
        List<WarrantLine> l = new ArrayList<>();
        for (var w : e().warrants.values()) if (w.suspect == who) l.add(new WarrantLine(w.id, w.status, w.jurisdiction, w.issued, w.severity, List.copyOf(w.incidents)));
        return l;
    }
    public boolean hasWarrant(long who) { for (var w : e().warrants.values()) if (w.suspect == who && w.enforceable()) return true; return false; }

    /** Everything on file for one person. */
    public PersonFile file(long who) {
        var a = g.actor(who);
        String name = who == city.me ? city.legalName() : g.nameOf(who);
        String title = a instanceof Npc n && n.title != null ? n.title : "";
        List<CaseLine> cases = new ArrayList<>();
        Map<String, String> desc = new LinkedHashMap<>();
        String placed = "";
        double placedAt = -1;
        for (var in : e().incidents.values()) {
            var l = in.links.get(who);
            if (l == null) continue;
            cases.add(new CaseLine(in.id, city.law.offence(in.kind).label(), l.cleared ? "CLEARED" : l.stage.name(), in.pursuit.name(), in.tier, in.minutes,
                    Enforcement.districtName(in.district), l.sources.size(), in.victim == 0 ? "" : g.nameOf(in.victim)));
            l.desc.forEach((k, v) -> { if (!k.startsWith("look:")) desc.put(k, v); });
            if (in.minutes > placedAt) { placedAt = in.minutes; placed = Enforcement.districtName(in.district) + String.format(" (%.0f, %.0f)", in.lastX != 0 ? in.lastX : in.x, in.lastZ != 0 ? in.lastZ : in.z); }
        }
        if (city.apprehension != null) { var t = city.apprehension.lastSeen(who); if (t != null) placed = t; }
        List<ObligationLine> obs = new ArrayList<>();
        for (var o : e().obligations.values()) if (o.suspect == who) obs.add(new ObligationLine(o.id, o.incident, o.kind, o.amount, o.paid, o.status));
        boolean held = a != null && g.law.inCustody(a);
        double until = a instanceof Npc n ? n.arrestedUntil : -1;
        int stars = stars(who);
        String status = a != null && !a.alive ? "DECEASED" : held ? "IN CUSTODY" : stars > 0 ? (hasWarrant(who) ? "WANTED (WARRANT)" : "WANTED") : cases.isEmpty() ? "NO RECORD" : "KNOWN TO POLICE";
        String response = city.apprehension == null ? "" : city.apprehension.state(who);
        return new PersonFile(who, name, title, stars, status, held, until, cases, warrants(who), obs, desc, placed, response);
    }

    /** Everyone wanted now, worst first. */
    public List<PersonFile> wanted() {
        Set<Long> who = new LinkedHashSet<>();
        for (var in : e().incidents.values()) for (var l : in.links.values()) if (!l.cleared && l.suspect != 0) who.add(l.suspect);
        for (var w : e().warrants.values()) if (w.enforceable()) who.add(w.suspect);
        List<PersonFile> l = new ArrayList<>();
        for (long id : who) { PersonFile f = file(id); if (f.stars() > 0 || hasWarrant(id)) l.add(f); }
        l.sort(Comparator.comparingInt(PersonFile::stars).reversed().thenComparing(PersonFile::name));
        return l;
    }
    /** A name search over everyone the city knows (residents and the player), records or not. */
    public List<PersonFile> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<PersonFile> l = new ArrayList<>();
        if (city.legalName().toLowerCase(Locale.ROOT).contains(q)) l.add(file(city.me));
        for (Npc n : g.npcs) if (!n.dummy && n.name.toLowerCase(Locale.ROOT).contains(q)) l.add(file(n.id));
        return l;
    }
    /** One line per person for a listing: name, stars, status. */
    public static String line(PersonFile f) {
        return String.format("%-22s %s %-18s %d case(s), %d warrant(s)", f.name(), "*".repeat(f.stars()) + " ".repeat(Math.max(0, 6 - f.stars())), f.status(), f.cases().size(), f.warrants().size());
    }
}
