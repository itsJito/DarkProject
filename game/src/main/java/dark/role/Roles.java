package dark.role;

import dark.City;
import dark.Data;
import dark.ai.Residents;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * Memberships and employment agreements. A resident has a stable identity, zero or more faction memberships
 * and zero or more employment agreements - independent records; an unaffiliated resident is simply a Citizen, with no
 * record. DevCity has three organisations the player can join - Law Enforcement, the Union and the Italian Mafia - and two
 * street gangs, Los Demonios and Kinfolk Nation, with members of their own; each is a
 * five-tier ladder; independent crime and employment need no enrolment. Several memberships may be held at once when the
 * data-driven compatibility matrix allows it, checked at acceptance against every active or suspended membership (police
 * with neither group; the Union and the Mafia together, but never executive - tier 4 or 5 - in both); an employment
 * contract is checked separately against its restrictions. Each membership keeps its own rank, duties, obligations and
 * issued equipment, and each resident-faction pair one approval value (-100 to +100) that outlives leaving. Entry runs the
 * opportunity lifecycle (discovered, eligible, offered, accepted, active; declined), membership runs active, suspended,
 * resigned or dismissed. Promotion needs the cumulative duties and approval of the 2.2.8 gates, the tier's authored
 * milestone, an open position and someone with the authority; the top tier comes only from a recorded succession (the
 * incumbent stands down into the vacated deputy post). Active Union members earn 5% more gross pay on eligible
 * legitimate work, funded by the employer (2.2.5).
 */
public final class Roles {
    /** The kinds of record: the employment agreements and the three organisations. CIVILIAN means "no record" (a Citizen). */
    public enum Role { CIVILIAN, SERVICE_WORKER, MERCHANT, MEDICAL_RESPONDER, LAW_ENFORCEMENT, INDEPENDENT_CRIMINAL, UNION, MAFIA, DEMONIOS, KINFOLK, YAKUZA;
        /**
         * A saved name, including the names older builds wrote. Organisations DevCity no longer has (the street
         * gang) are retired: null, so their memberships are dropped on load without granting a replacement rank
         * (S02).
         */
        public static Role parse(String name) {
            if (name == null) return null;
            String n = switch (name) {
                case "STREET_GANG", "GANG", "CREW", "CRIMINALS" -> "";
                case "FAMILY" -> "MAFIA";
                case "LABOR", "LABOUR", "TRADE_UNION" -> "UNION";
                case "POLICE", "OFFICER" -> "LAW_ENFORCEMENT";
                case "CLERK", "STORE", "SHOP" -> "SERVICE_WORKER";
                case "MEDIC", "CLINIC" -> "MEDICAL_RESPONDER";
                case "ALLEY", "CONTACT", "SMUGGLER" -> "INDEPENDENT_CRIMINAL";
                default -> name;
            };
            for (Role r : values()) if (r.name().equals(n)) return r;
            return null;
        }
        public boolean faction() { return this == LAW_ENFORCEMENT || this == UNION || syndicate(); }
        /** The two street gangs. */
        public boolean gang() { return this == DEMONIOS || this == KINFOLK; }
        /** Organised crime: a crew that backs its own and never talks to the police. */
        public boolean syndicate() { return this == MAFIA || this == YAKUZA || gang(); }
        /** Who's got it in for who, before anybody's done anything: 1 friendly, 0 couldn't care less, -1 don't trust them, -2 would love a reason. */
        public int feels(Role o) {
            if (o == null || !syndicate() || !o.syndicate()) return 0;
            if (this == o) return 2;
            var p = java.util.EnumSet.of(this, o);
            if (p.contains(YAKUZA) && p.contains(MAFIA)) return 1;
            if (p.contains(DEMONIOS)) return p.contains(MAFIA) ? -1 : -2;
            return 0;
        }
        /** Whether the player can sign up. */
        public boolean joinable() { return faction(); }
        /** Paid employment whose wages are eligible for the Union's adjustment (legitimate work; never illicit contracts or the Family's assignments). */
        public boolean legitimateWork() { return this == CIVILIAN || this == SERVICE_WORKER || this == MERCHANT || this == MEDICAL_RESPONDER || this == LAW_ENFORCEMENT || this == UNION; }
        public String title() {
            return switch (this) {
                case CIVILIAN -> "Citizen"; case SERVICE_WORKER -> "Service work"; case MERCHANT -> "Business management"; case MEDICAL_RESPONDER -> "Medical response";
                case LAW_ENFORCEMENT -> "Law Enforcement"; case INDEPENDENT_CRIMINAL -> "Illicit contracts"; case UNION -> "Union"; case MAFIA -> "Italian Mafia";
                case DEMONIOS -> "Los Demonios"; case KINFOLK -> "Kinfolk Nation"; case YAKUZA -> "Yakuza";
            };
        }
    }
    public enum Stage { DISCOVERED, ELIGIBLE, OFFERED, ACCEPTED, ACTIVE, SUSPENDED, RESIGNED, DISMISSED, DECLINED }
    /** 3.8: cumulative duties and minimum approval to reach tier 2..5 (index = destination rank, 0-based). */
    public static final int[] DUTIES = {0, 3, 6, 10, 15}, APPROVAL = {0, 10, 25, 45, 65};
    /** 3.6: simultaneous direct orders by tier. */
    public static final int[] ORDER_CAP = {0, 0, 2, 4, 6};
    public static final int DUTY_APPROVAL = 3, MILESTONE_APPROVAL = 8, ENTRY_APPROVAL = 5;
    /** The first executive tier (0-based: tier 4, the deputy). Two organisations in the no-joint-executive list cannot both be held at or above it. */
    public static final int EXECUTIVE = 3;
    /** The Union wage agreement (2.2.5): active members earn exactly this share more gross pay on eligible work. */
    public static final double UNION_SHARE = 0.05;

    /** One membership or employment agreement. */
    public static final class Membership {
        public final Role role; public int rank; public String org = "";
        public int duties, dutiesAtRank, milestone; public double since; public boolean suspended;
        Membership(Role role) { this.role = role; }
    }
    /** A resident: their records, and one approval per faction (kept after leaving). */
    public static final class Member {
        public final long who;
        public final List<Membership> records = new ArrayList<>();
        public final Map<Role, Integer> approval = new LinkedHashMap<>();
        Member(long who) { this.who = who; }
        public Membership get(Role r) { for (Membership m : records) if (m.role == r) return m; return null; }
        /** The record shown first: the highest-ranked faction membership, else the first job; null for a Citizen. */
        public Membership primary() {
            Membership best = null;
            for (Membership m : records) if (m.role.faction() && (best == null || m.rank > best.rank)) best = m;
            return best != null ? best : records.isEmpty() ? null : records.get(0);
        }
        public Role role() { Membership p = primary(); return p == null ? Role.CIVILIAN : p.role; }
        public int duties() { int n = 0; for (Membership m : records) n += m.duties; return n; }
    }
    public static final class Org {
        public final String id; public String name; public final Role template; public String treasury;
        public long leader; public final Set<Long> members = new LinkedHashSet<>();
        public String territory, affiliation; public long helper; public int[] slots = {99, 99, 2, 1, 1};
        Org(String id, String name, Role template, String treasury) { this.id = id; this.name = name; this.template = template; this.treasury = treasury; }
    }
    public record Offer(String id, Role role, String giver, String org, String pay, String obligations, List<String> discover, String entry, String rule) {}

    private final Rpg g;
    private final City city;
    public final Map<Long, Member> members = new LinkedHashMap<>();
    public final Map<String, Org> orgs = new LinkedHashMap<>();
    public final Map<String, Offer> offers = new LinkedHashMap<>();
    /** The player's (and anyone's) stage per offer: "who:offer" -> stage. */
    public final Map<String, Stage> stages = new LinkedHashMap<>();
    private final Map<Role, String[]> ranks = new LinkedHashMap<>();
    private final Map<Role, List<Set<String>>> perms = new LinkedHashMap<>();
    /** Symmetric prohibited pairs (2.2.3), from the fixture. */
    private final Set<String> prohibited = new LinkedHashSet<>();
    /** Symmetric pairs that may be held together, but never both at an executive tier (2.2.3). */
    private final Set<String> jointExecutive = new LinkedHashSet<>();
    public final List<String> history = new ArrayList<>();
    /** When each resident's Union membership last changed status (joined, suspended, reinstated, left): game minutes. A shift is split there (2.2.5). */
    public final Map<Long, Double> unionChangedAt = new LinkedHashMap<>();

    public Roles(Rpg g, City city) {
        this.g = g; this.city = city;
        Map<String, Object> rs = Data.obj("roles");
        for (Role r : Role.values()) {
            @SuppressWarnings("unchecked") Map<String, Object> d = (Map<String, Object>) rs.getOrDefault(r.name(), Map.of());
            List<Object> rk = Data.raw(d, "ranks");
            ranks.put(r, rk.isEmpty() ? new String[]{r.title()} : rk.stream().map(String::valueOf).toArray(String[]::new));
            List<Set<String>> ps = new ArrayList<>();
            for (Object o : Data.raw(d, "perms")) { Set<String> set = new LinkedHashSet<>(); for (Object p : (List<?>) o) set.add(String.valueOf(p)); ps.add(set); }
            perms.put(r, ps);
        }
        for (Object o : Data.raw(Data.root(), "incompatible")) { List<?> pair = (List<?>) o; prohibited.add(pair.get(0) + "|" + pair.get(1)); prohibited.add(pair.get(1) + "|" + pair.get(0)); }
        for (Object o : Data.raw(Data.root(), "noJointExecutive")) { List<?> pair = (List<?>) o; jointExecutive.add(pair.get(0) + "|" + pair.get(1)); jointExecutive.add(pair.get(1) + "|" + pair.get(0)); }
        for (Map<String, Object> o : Data.list(Data.root(), "offers")) {
            List<String> disc = new ArrayList<>(); for (Object x : Data.raw(o, "discover")) disc.add(String.valueOf(x));
            Offer of = new Offer(Data.str(o, "id", "?"), Role.valueOf(Data.str(o, "role", "CIVILIAN")), Data.str(o, "giver", ""), Data.str(o, "org", ""),
                    Data.str(o, "pay", ""), Data.str(o, "obligations", ""), disc, Data.str(o, "entry", ""), Data.str(o, "rule", "none"));
            offers.put(of.id, of);
        }
    }

    /** The organisations and every resident's records from the fixture (NPCs hold records by the same rules). */
    public void init() {
        if (!orgs.isEmpty()) return;
        for (Map<String, Object> o : Data.list(Data.root(), "orgs")) { Org org = orgFrom(o); orgs.put(org.id, org); }
        orgs.putIfAbsent("storefront", new Org("storefront", "Storefront business", Role.MERCHANT, "biz:storefront"));
        city.ledger.open("biz:storefront", "Storefront business", 0);
        seatFixture(r -> true, id -> true);
        member(city.me);
    }
    private Org orgFrom(Map<String, Object> o) {
        Org org = new Org(Data.str(o, "id", "?"), Data.str(o, "name", "?"), Role.valueOf(Data.str(o, "template", "CIVILIAN")), Data.str(o, "treasury", ""));
        Long lead = Residents.IDS.get(Data.str(o, "leader", ""));
        if (lead != null) { org.leader = lead; org.members.add(lead); }
        for (Object m : Data.raw(o, "members")) { Long id = Residents.IDS.get(String.valueOf(m)); if (id != null) org.members.add(id); }
        org.territory = Data.str(o, "territory", null); org.affiliation = Data.str(o, "affiliation", null);
        List<Object> sl = Data.raw(o, "slots");
        if (!sl.isEmpty()) { org.slots = new int[sl.size()]; for (int i = 0; i < sl.size(); i++) org.slots[i] = ((Number) sl.get(i)).intValue(); }
        return org;
    }
    /** Seats the fixture's records (each resident's role and the memberships held alongside it) that pass both filters. */
    private void seatFixture(java.util.function.Predicate<Role> roles, java.util.function.LongPredicate who) {
        for (Map<String, Object> p : Data.list(Data.root(), "residents")) {
            Long id = Residents.IDS.get(Data.str(p, "key", ""));
            if (id == null || !who.test(id)) continue;
            Role r = Role.valueOf(Data.str(p, "role", "CIVILIAN"));
            if (r != Role.CIVILIAN && roles.test(r) && record(id, r) == null) seat(id, enrol(id, r, (int) Data.lng(p, "rank", 0), ""), r);
            // further records held alongside the first (a store clerk who is also a Union member)
            for (Map<String, Object> extra : Data.list(p, "memberships")) {
                Role er = Role.parse(Data.str(extra, "role", ""));
                if (er == null || er == Role.CIVILIAN || !roles.test(er) || record(id, er) != null) continue;
                seat(id, enrol(id, er, (int) Data.lng(extra, "rank", 0), ""), er);
            }
        }
    }
    /** A fixture record's organisation, progress and standing, as if earned. */
    private void seat(long id, Membership m, Role r) {
        armMember(id, r);
        for (Org o : orgs.values()) if (o.template == r && o.members.contains(id)) m.org = o.id;
        m.duties = DUTIES[Math.min(4, m.rank)]; m.milestone = m.rank + 1;
        if (r.faction()) member(id).approval.put(r, 70);
    }
    /** (gamefixes) every resident member of the Mafia carries a pistol - at the start and on joining. */
    void armMember(long who, Role r) {
        if (who == city.me || !r.syndicate() || !(g.actor(who) instanceof rpg.ai.Npc n) || !n.alive) return;
        if (r == Role.MAFIA) dark.ai.PoliceArms.arm(g, n);
        else if (r == Role.YAKUZA) { Membership m = record(who, r); dark.ai.YakuzaStyle.arm(g, n, m == null ? 0 : m.rank); }
        else { Membership m = record(who, r); dark.ai.GangStyle.arm(g, n, r, m == null ? 0 : m.rank); }
    }
    public Membership enrol(long who, Role r, int rank, String org) {
        Member mm = member(who);
        Membership m = mm.get(r);
        if (m == null) { m = new Membership(r); mm.records.add(m); }
        m.rank = rank; m.org = org; m.since = g.state.minutes; m.suspended = false;
        armMember(who, r);
        return m;
    }

    /**
     * Enrols someone at the bottom rank of a faction's first organisation (a console spawn): compatibility checked, the
     * organisation's roster updated, a Family member armed. False when they cannot join it.
     */
    public boolean join(rpg.ai.Npc n, Role r) {
        if (record(n.id, r) != null) return true;
        if (!r.faction() || incompatible(n.id, r) != null) return false;
        for (Org o : orgs.values()) if (o.template == r) { enrol(n.id, r, 0, o.id); o.members.add(n.id); return true; }
        return false;
    }
    /** An employer takes a resident on (an employment agreement, not a faction membership). */
    public void hire(long who, Role r, String org) { if (!r.faction()) enrol(who, r, 0, org); }
    public Member member(long who) { return members.computeIfAbsent(who, Member::new); }
    /** Whether two residents stand together as members of the same criminal organization (read only: no record made). */
    public boolean sameFamily(long a, long b) {
        Membership mx = crew(a), my = crew(b);
        return mx != null && my != null && mx.role == my.role && !mx.suspended && !my.suspended && mx.org.equals(my.org);
    }
    /** Their record in a crime organisation - the Family or either gang - or null (read only: no record made). */
    public Membership crew(long who) {
        Member x = members.get(who);
        if (x != null) for (Membership m : x.records) if (m.role.syndicate()) return m;
        return null;
    }
    /** Runs with a crew, so the police get nothing out of them. Not a call, not a nod, not a statement. */
    public boolean tight(long who) { return crew(who) != null; }
    /** The resident's record of this kind, or null. */
    public Membership record(long who, Role r) { return member(who).get(r); }
    /** The record shown first (CIVILIAN for a Citizen). */
    public Role role(long who) { return member(who).role(); }
    /** The resident's faction memberships as shown on the attaché screen (organization, rank). */
    public List<String> memberships(long who) {
        List<String> l = new ArrayList<>();
        for (Membership m : member(who).records) if (m.role.faction()) l.add(m.role.title() + " - " + rankName(who, m.role) + (m.suspended ? " (suspended)" : "") + "  /  approval " + approval(who, m.role));
        return l;
    }
    /** The resident's employment agreements, or "None". */
    public String employment(long who) {
        List<String> l = new ArrayList<>();
        for (Membership m : member(who).records) if (!m.role.faction()) { Org o = orgs.get(m.org); l.add(rankName(who, m.role) + (o == null ? "" : ", " + o.name)); }
        return l.isEmpty() ? "None" : String.join("; ", l);
    }
    public boolean has(long who, Role r) {
        if (r == Role.CIVILIAN) return member(who).records.isEmpty();
        Membership m = record(who, r); return m != null && !m.suspended;
    }
    public String rankName(long who) { Membership p = member(who).primary(); return p == null ? "Citizen" : rankName(who, p.role); }
    public String rankName(long who, Role r) { Membership m = record(who, r); if (m == null) return "Citizen"; String[] rk = ranks.get(r); return rk[Math.min(rk.length - 1, m.rank)]; }
    public String[] ranks(Role r) { return ranks.get(r); }
    /** Whether one of the resident's records permits an action now (a suspended record grants nothing). */
    public boolean can(long who, String perm) { for (Membership m : member(who).records) if (can(m, perm)) return true; return false; }
    public boolean can(long who, Role r, String perm) { Membership m = record(who, r); return m != null && can(m, perm); }
    boolean can(Membership m, String perm) {
        if (m.suspended) return false;
        List<Set<String>> ps = perms.get(m.role);
        return ps != null && !ps.isEmpty() && ps.get(Math.min(ps.size() - 1, m.rank)).contains(perm);
    }
    /** The organisation of the resident's primary faction membership (commands are issued through it). */
    public Org org(long who) { Membership best = null; for (Membership m : member(who).records) if (m.role.faction() && orgs.containsKey(m.org) && (best == null || m.rank > best.rank)) best = m; return best == null ? null : orgs.get(best.org); }
    public Org org(long who, Role r) { Membership m = record(who, r); return m == null ? null : orgs.get(m.org); }
    /** The organisation through which the resident can command, if any (the highest such membership). */
    Membership commanding(long who) { Membership best = null; for (Membership m : member(who).records) if (can(m, "command") && (best == null || m.rank > best.rank)) best = m; return best; }

    // ------------------------------------------------------------------ approval (3.7)
    public int approval(long who, Role r) { return member(who).approval.getOrDefault(r, 0); }
    /** A reason-coded change to one resident-faction approval, clamped to -100..100. */
    public void approve(long who, Role r, int delta, String why) {
        if (!r.faction() || delta == 0) return;
        int v = Math.max(-100, Math.min(100, approval(who, r) + delta));
        member(who).approval.put(r, v);
        g.state.commit("ApprovalChanged", who, 0, DevCity.CITY, delta, r + ": " + why);
    }

    // ------------------------------------------------------------------ the opportunity lifecycle
    String key(long who, String offer) { return who + ":" + offer; }
    public Stage stage(long who, String offer) { return stages.get(key(who, offer)); }
    public boolean offerAccepted(long who, String offer) { Stage s = stage(who, offer); return s == Stage.ACCEPTED || s == Stage.ACTIVE; }
    /** An opportunity learned of (from a notice, a conversation, a referral): it goes in the journal as known. */
    public void discover(long who, String offerId, String how) {
        Offer o = offers.get(offerId);
        if (o == null || stage(who, offerId) != null && stage(who, offerId) != Stage.DECLINED && stage(who, offerId) != Stage.RESIGNED) return;
        stages.put(key(who, offerId), Stage.DISCOVERED);
        // it's in the journal; a text only comes from a giver who actually has the player's number (they've met), and
        // only once word's had time to travel. The Family never puts work in writing.
        if (who == city.me && !o.role.syndicate() && knowsPlayer(o))
            sendWord("opp:" + offerId, o, "Heard you might be after work as " + article(ranks.get(o.role)[0]) + ". " + cap(o.obligations) + ". Come and see me.", 30, 90, false);
        g.state.commit("OpportunityDiscovered", who, 0, DevCity.CITY, 0, offerId + " via " + how);
    }
    // ------------------------------------------------------------------ word reaching the player
    /** News for the player that has to travel to them: when it's due, from whom, and whether only in person (the Family). */
    record Word(String key, long from, String name, String line, double due, boolean inPerson, boolean ring) { }
    final List<Word> word = new ArrayList<>();
    /** News still on its way to the player. */
    public int pendingWord() { return word.size(); }
    private void sendWord(String key, Offer o, String line, int minMin, int maxMin, boolean ring) {
        sendWord(key, Residents.IDS.get(o.giver), giverName(o), o.role.syndicate(), line, minMin, maxMin, ring);
    }
    private void sendWord(String key, Long from, String name, boolean inPerson, String line, int minMin, int maxMin, boolean ring) {
        for (Word w : word) if (w.key.equals(key)) return;
        double delay = minMin + Math.floorMod(key.hashCode(), Math.max(1, maxMin - minMin + 1));
        word.add(new Word(key, from == null ? 0 : from, name, line, g.state.minutes + delay, inPerson, ring));
    }
    /** Whether a giver could have the player's number: they've been introduced or have any history together. */
    private boolean knowsPlayer(Offer o) {
        Long id = Residents.IDS.get(o.giver);
        return id != null && g.actor(id) instanceof Npc n && (city.klasp.social.introduced(n) || city.relations.kind(n.id) != dark.social.Relations.Kind.STRANGER);
    }
    /**
     * Delivers what's due. Face to face beats a phone whenever the sender can see the player. The Family only ever
     * passes it on in person - one of theirs with eyes on the player, no badge in sight, nobody shooting - so it can
     * wait days if the player keeps away from them. Everyone else texts (and rings, for an offer) once it's due.
     */
    public void updateWord() {
        if (word.isEmpty() || !g.player.alive || g.law.inCustody(g.player) || g.time - g.player.cs.lastHurt < 20) return;
        for (var it = word.iterator(); it.hasNext(); ) {
            Word w = it.next();
            if (g.state.minutes < w.due) continue;
            Npc there = g.actor(w.from) instanceof Npc s && s.alive && s.loaded && s.speech == null && s.distTo(g.player) < 8 && faceToFace(s) ? s : null;
            if (w.inPerson) {
                if (city.enforcement.stars() > 0) continue;
                if (there == null) there = messenger();
                if (there == null) continue;
                g.ai.say(there, w.line);
                g.state.commit("WordInPerson", there.id, city.me, DevCity.CITY, 0, w.key);
            } else if (there != null) {
                g.ai.say(there, w.line);
                g.state.commit("WordInPerson", there.id, city.me, DevCity.CITY, 0, w.key);
            } else {
                city.phone.message(w.key, w.name, w.line);
                if (w.ring && w.from != 0 && city.phone.call == null) city.phone.ring(w.from, w.name, () -> city.services.phonePage(w.name, w.line));
            }
            it.remove();
        }
    }
    /** Near enough to talk with nothing between them (they turn to the player to say it; the eyes-front cone doesn't matter). */
    private boolean faceToFace(Npc n) { return g.vox.sight(n.x, n.eyeY(), n.z, g.player.x, g.player.eyeY(), g.player.z); }
    /** One of the Family close enough to have a quiet word: sees the player, isn't busy fighting, no officer about. */
    private Npc messenger() {
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.fightTarget != 0 || n.speech != null || n.distTo(g.player) > 10 || record(n.id, Role.MAFIA) == null || !faceToFace(n)) continue;
            boolean badge = false;
            for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && o.distTo(n) < 30) { badge = true; break; }
            if (!badge) return n;
        }
        return null;
    }
    private static String cap(String s) { return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
    public String giverName(Offer o) { Long id = Residents.IDS.get(o.giver); return id == null ? o.giver : g.nameOf(id); }
    public List<Offer> known(long who) { List<Offer> l = new ArrayList<>(); for (Offer o : offers.values()) if (stage(who, o.id) != null) l.add(o); return l; }

    /** The memberships or agreements that rule this one out (2.2.3 matrix for factions, 2.2.5 restrictions for jobs), or null. */
    public String incompatible(long who, Role r) { return incompatible(who, r, 0); }
    /** The same, for holding r at the given tier (0-based): an executive post in both of a no-joint-executive pair is ruled out too. */
    public String incompatible(long who, Role r, int rank) {
        List<String> clash = new ArrayList<>();
        for (Membership m : member(who).records) {
            if (m.role == r) continue;
            if (prohibited.contains(m.role + "|" + r)) clash.add(m.role.title() + (m.suspended ? " (suspended)" : ""));
            else if (rank >= EXECUTIVE && m.rank >= EXECUTIVE && jointExecutive.contains(m.role + "|" + r))
                clash.add("your executive post in " + m.role.title() + " (" + rankName(who, m.role) + (m.suspended ? ", suspended" : "") + ")");
        }
        return clash.isEmpty() ? null : String.join(", ", clash);
    }
    /** Whether the resident holds an active, legitimate employment agreement (the Union's entry needs an eligible job). */
    public boolean employed(long who) {
        for (Membership m : member(who).records) if (!m.suspended && !m.role.faction() && m.role != Role.INDEPENDENT_CRIMINAL && m.role.legitimateWork()) return true;
        return false;
    }

    // ------------------------------------------------------------------ the Union wage agreement (2.2.5)
    /** Whether the resident's work earns the Union's adjustment now: an active (not suspended) Union membership. */
    public boolean unionWage(long who) { Membership m = record(who, Role.UNION); return m != null && !m.suspended; }
    /** The gross pay for a base wage on eligible work: 5% more for an active member, once, whatever their rank. */
    public long unionGross(long who, long base) { return unionWage(who) ? base + Math.round(base * UNION_SHARE) : base; }
    /**
     * The gross pay for work begun at a game minute with the member's eligibility then: split where the membership
     * changed status during it, each segment keeping its own eligibility (2.2.5). Rounded to the dollar once.
     */
    public long unionGross(long who, long base, double startedAt, boolean eligibleAtStart) {
        boolean now = unionWage(who);
        if (now == eligibleAtStart) return now ? base + Math.round(base * UNION_SHARE) : base;
        double change = unionChangedAt.getOrDefault(who, startedAt), span = Math.max(1e-6, g.state.minutes - startedAt);
        double before = Math.max(0, Math.min(1, (change - startedAt) / span));
        double eligibleShare = eligibleAtStart ? before : 1 - before;
        return base + Math.round(base * UNION_SHARE * eligibleShare);
    }
    /** Null when the resident may take the offer, else why not (shown, never hidden). */
    public String eligibility(long who, Offer o) {
        if (record(who, o.role) != null) return "You already hold this " + (o.role.faction() ? "membership." : "job.");
        String clash = incompatible(who, o.role);
        if (clash != null) return o.role.title() + " can't be held alongside " + clash + ". Leave that first.";
        if (o.role.faction() && approval(who, o.role) < 0) return o.role.title() + " doesn't think well of you (approval " + approval(who, o.role) + ").";
        String rule = o.rule;
        if (rule.startsWith("checking:") && city.money.checkingOf(who) < Long.parseLong(rule.substring(9))) return "Needs $" + rule.substring(9) + " in Checking to fund the plan.";
        if (rule.equals("employed") && !employed(who)) return "The Union represents working people. Take a legitimate job first (the store, the hospital or a business of your own).";
        if (rule.equals("clean") && city.law.hasRecord(who)) return "The department won't take someone with an open case or a recent conviction. Clear the case or let the conviction age (3 days).";
        if (rule.equals("clean") && city.profile.tierIndex() >= 2) return "Your conduct is known to be " + city.profile.tier().toLowerCase() + ". Improve your Social Profile first.";
        if (rule.startsWith("profile:")) {
            int need = city.profile.tierIndexOf(rule.substring(8));
            if (o.role.syndicate() ? city.profile.tierIndex() < need : city.profile.tierIndex() >= need)
                return o.role.syndicate() ? "They want someone with a little more edge (Social Profile: " + rule.substring(8) + " or worse)." : "Your conduct (" + city.profile.tier() + ") rules it out.";
        }
        if (g.law.inCustody(g.player) && who == city.me) return "Not from a cell.";
        return null;
    }
    /** The entry task done: the offer is made, naming organisation, tier, pay, obligations and conflicts. */
    public void entryDone(long who, String offerId) {
        stages.put(key(who, offerId), Stage.OFFERED);
        Offer o = offers.get(offerId);
        approve(who, o.role, ENTRY_APPROVAL, "entry task");
        if (who == city.me) {
            // word gets back to the giver first, then they get in touch: the Family through one of its people in person,
            // anyone else by a call some while later (or face to face if the player's standing right there)
            if (o.role == Role.MAFIA) sendWord("offer:" + offerId, o, "The boss heard how you handled that. Come by the club - and we don't talk about it on the phone.", 20, 60, false);
            else if (o.role.syndicate()) sendWord("offer:" + offerId, o, giverName(o) + " heard you came through. Go see them, face to face.", 20, 60, false);
            else sendWord("offer:" + offerId, o, "You did well. The " + o.role.title() + " position is yours if you want it. Come and see me to accept or decline.", 45, 150, true);
        }
    }
    public String conflicts(long who, Offer o) {
        String clash = incompatible(who, o.role);
        if (clash != null) return "incompatible with your " + clash;
        List<String> held = new ArrayList<>(); for (Membership m : member(who).records) held.add(m.role.title());
        return held.isEmpty() ? "none" : "none (you keep " + String.join(", ", held) + ")";
    }
    /** Accepts an offer through its giver: eligibility and compatibility checked again, then enrolment, all at once. */
    public String accept(long who, String offerId) {
        Offer o = offers.get(offerId);
        if (o == null) return "No such offer.";
        if (stage(who, offerId) != Stage.OFFERED) return "That isn't on offer to you (yet).";
        String why = eligibility(who, o);
        if (why != null) return why;
        Membership m = enrol(who, o.role, 0, o.org == null ? "" : o.org);
        m.duties = 0; m.dutiesAtRank = 0; m.milestone = 1;
        if (o.role.faction()) member(who).approval.merge(o.role, 0, Math::max);
        Org org = orgs.get(m.org);
        if (org != null) org.members.add(who);
        stages.put(key(who, offerId), Stage.ACTIVE);
        if (o.role == Role.UNION) unionChangedAt.put(who, g.state.minutes);
        city.loadout.issue(who, o.role);
        if (o.role == Role.LAW_ENFORCEMENT && g.actor(who) != null) g.give(g.actor(who), dark.item.CityItems.DONUT, 2);
        if (who == city.me) city.wardrobe.issue(o.role.name());
        city.wardrobe.apply();
        history.add(g.state.clockText() + " joined " + o.role.title());
        g.state.commit("RoleAccepted", who, 0, DevCity.CITY, 0, o.role + " via " + offerId);
        if (who == city.me) city.notices.post("Joined: " + o.role.title() + ", " + ranks.get(o.role)[0]);
        return null;
    }
    static String article(String s) { return ("AEIOU".indexOf(Character.toUpperCase(s.charAt(0))) >= 0 ? "an " : "a ") + s; }
    public void decline(long who, String offerId) {
        stages.put(key(who, offerId), Stage.DECLINED);
        g.state.commit("RoleDeclined", who, 0, DevCity.CITY, 0, offerId);
    }
    /** Leaves one membership or job: issued equipment and privileges returned; property, history and approval kept. */
    public String resign(long who, Role r) {
        if (record(who, r) == null) return "You don't hold that.";
        leave(who, r, "resigned", Stage.RESIGNED);
        if (who == city.me) city.notices.post("Left: " + r.title());
        return null;
    }
    void leave(long who, Role r, String why, Stage end) {
        Member mm = member(who);
        Membership m = mm.get(r);
        if (m == null) return;
        Org org = orgs.get(m.org);
        if (org != null) { org.members.remove(who); if (org.helper != 0 && who == city.me) releaseHelper(org); if (org.leader == who) succession(org, why); }
        for (var e : stages.entrySet()) { Offer o = offers.get(e.getKey().substring(e.getKey().indexOf(':') + 1)); if (e.getKey().startsWith(who + ":") && o != null && o.role == r && e.getValue() == Stage.ACTIVE) e.setValue(end); }
        city.loadout.recall(who, r);
        if (who == city.me) city.wardrobe.recall(r.name());
        city.tasks.cancelFor(who, r);
        mm.records.remove(m);
        if (r == Role.UNION) unionChangedAt.put(who, g.state.minutes);
        history.add(g.state.clockText() + " left " + r.title() + " (" + why + ")");
        g.state.commit("RoleLeft", who, 0, DevCity.CITY, 0, r + ": " + why);
    }
    /** Dismissal by the organisation (misconduct): as a resignation, recorded as dismissed, with an approval hit. */
    public void dismiss(long who, Role r, String why) {
        if (record(who, r) == null) return;
        approve(who, r, -20, "dismissed: " + why);
        leave(who, r, "dismissed: " + why, Stage.DISMISSED);
        if (who == city.me) city.notices.critical("Dismissed: " + r.title() + ", " + why);
    }
    /** Every record suspended (custody) or reinstated (release). */
    public void suspend(long who, boolean on, String why) { for (Membership m : new ArrayList<>(member(who).records)) suspend(who, m.role, on, why); }
    public void suspend(long who, Role r, boolean on, String why) {
        Membership m = record(who, r);
        if (m == null || m.suspended == on) return;
        m.suspended = on;
        if (r == Role.UNION) unionChangedAt.put(who, g.state.minutes);
        g.state.commit(on ? "RoleSuspended" : "RoleReinstated", who, 0, DevCity.CITY, 0, r + ": " + why);
        if (who == city.me) city.notices.post(on ? "Suspended: " + r.title() + ", " + why : "Reinstated: " + r.title());
    }

    // ------------------------------------------------------------------ duties and promotion
    /** A paid duty of one membership completed: counted toward promotion, approval +3. */
    public void dutyDone(long who, Role r) {
        Membership m = record(who, r);
        if (m == null) return;
        m.duties++; m.dutiesAtRank++;
        approve(who, r, DUTY_APPROVAL, "duty completed");
        if (who == city.me && promotionReady(who, r) == null) {
            Long sup = superiorId(who, r);
            if (r == Role.MAFIA) sendWord("promo:" + r + ":" + m.rank, sup, superiorName(who, r), true, "The boss wants a sit-down. The club. Don't keep anybody waiting.", 30, 120, false);
            else if (r.syndicate()) sendWord("promo:" + r + ":" + m.rank, sup, superiorName(who, r), true, superiorName(who, r) + " wants to talk about where you stand. In person.", 30, 120, false);
            else sendWord("promo:" + r + ":" + m.rank, sup, superiorName(who, r), false, "You've earned a shot at promotion. Come and see me.", 60, 180, false);
        }
    }
    /** The tier's authored promotion mission completed (milestone n leads to tier n). */
    public void milestoneDone(long who, Role r, int n) {
        Membership m = record(who, r);
        if (m == null || m.milestone >= n) return;
        m.milestone = n;
        approve(who, r, MILESTONE_APPROVAL, "promotion mission");
        if (who == city.me) city.notices.post(promotionReady(who, r) == null ? "Promotion ready: see " + superiorName(who, r) : "Mission done: " + promotionReady(who, r));
    }
    /** The milestone task a member may take now (the next tier's), or null. */
    public String milestoneFor(long who, Role r) { Membership m = record(who, r); return m == null || m.rank >= 4 || m.milestone > m.rank + 1 ? null : r.name().toLowerCase() + "_milestone" + (m.rank + 2); }
    /** Null when a promotion may be granted now; else what is missing (3.8: duties, approval, milestone, vacancy). */
    public String promotionReady(long who, Role r) {
        Membership m = record(who, r);
        if (m == null) return "You hold no rank there.";
        String[] rk = ranks.get(r);
        if (m.rank >= rk.length - 1) return "You are already " + rk[rk.length - 1] + ".";
        if (m.suspended) return "Your membership is suspended.";
        int to = m.rank + 1;
        if (!r.faction()) { int need = m.rank == 0 ? 5 : 10; return m.dutiesAtRank < need ? "Complete " + (need - m.dutiesAtRank) + " more duties at your rank." : null; }
        List<String> miss = new ArrayList<>();
        if (m.duties < DUTIES[to]) miss.add((DUTIES[to] - m.duties) + " more duties (" + m.duties + "/" + DUTIES[to] + ")");
        if (approval(who, r) < APPROVAL[to]) miss.add("approval " + APPROVAL[to] + " (now " + approval(who, r) + ")");
        if (m.milestone < to + 1) { var t = city.tasks.defs.get(r.name().toLowerCase() + "_milestone" + (to + 1)); miss.add("the promotion mission" + (t == null ? "" : " \"" + t.title() + "\"")); }
        if (!miss.isEmpty()) return "Needed: " + String.join(", ", miss) + ".";
        String clash = incompatible(who, r, to);
        if (clash != null) return rk[to] + " can't be held alongside " + clash + ". Step down there first.";
        Org org = orgs.get(m.org);
        if (org != null && to < org.slots.length && to < rk.length - 1) {
            int at = 0; for (long id : org.members) { Membership x = record(id, r); if (x != null && x.rank == to) at++; }
            if (at >= org.slots[to]) return "There is no open " + rk[to] + " position.";
        }
        return null;
    }
    /** Back-compatible: the primary record's readiness. */
    public String promotionReady(long who) { Membership p = member(who).primary(); return p == null ? "Citizens have no rank." : promotionReady(who, p.role); }
    /**
     * A promotion granted by someone with the authority (never self-granted; money alone never buys it). The top tier is a
     * recorded succession: the incumbent stands down into the deputy post the resident vacates - nobody is deleted.
     */
    public String promote(long who, long by, Role r) {
        if (who == by) return "Nobody can promote themselves.";
        Membership m = record(who, r), sup = record(by, r);
        if (m == null) return "You hold no rank there.";
        Org org = orgs.get(m.org);
        boolean authority = sup != null && !sup.suspended && (org != null && org.leader == by || sup.rank > m.rank + 1 || sup.rank >= 3 && sup.rank > m.rank);
        if (!authority && !(r == Role.INDEPENDENT_CRIMINAL && Residents.IDS.getOrDefault("contact", -1L) == by)) return g.nameOf(by) + " has no authority to promote you.";
        String why = promotionReady(who, r);
        if (why != null) return why;
        int top = ranks.get(r).length - 1;
        m.rank++; m.dutiesAtRank = 0;
        if (org != null && m.rank == top) {
            long was = org.leader;
            Membership inc = was == 0 ? null : record(was, r);
            if (inc != null && was != who) inc.rank = top - 1;
            org.leader = who;
            history.add(g.state.clockText() + " " + org.name + ": " + g.nameOf(was) + " stood down; leadership passed to " + g.nameOf(who)); if (was != who) city.adversaries.newBoss(org, was, who);
            g.state.commit("Succession", was, who, DevCity.CITY, 0, org.name + ": appointed");
        }
        history.add(g.state.clockText() + " promoted to " + rankName(who, r) + " (" + r.title() + ")");
        g.state.commit("Promoted", by, who, DevCity.CITY, 0, r + " -> " + rankName(who, r));
        if (who == city.me) city.notices.post("Promoted: " + rankName(who, r) + ", " + r.title());
        return null;
    }
    public String superiorName(long who, Role r) {
        Membership m = record(who, r); Org o = m == null ? null : orgs.get(m.org);
        if (o != null && o.leader != 0 && o.leader != who) return g.nameOf(o.leader);
        Offer of = offerFor(r); return of == null ? "your superior" : giverName(of);
    }
    public String superiorName(long who) { return superiorName(who, role(who)); }
    /** Who that superior is, as an id (null when nobody in particular). */
    Long superiorId(long who, Role r) {
        Membership m = record(who, r); Org o = m == null ? null : orgs.get(m.org);
        if (o != null && o.leader != 0 && o.leader != who) return o.leader;
        Offer of = offerFor(r); return of == null ? null : Residents.IDS.get(of.giver);
    }
    public Offer offerFor(Role r) { for (Offer o : offers.values()) if (o.role == r) return o; return null; }

    /**
     * An organisation's leader is gone (jailed, dead, departed): the highest-ranked remaining member succeeds, as an
     * authorised succession event; a group with nobody left has no leader until someone qualifies.
     */
    public void succession(Org org, String why) {
        long best = 0; int top = -1;
        for (long id : org.members) { Membership m = record(id, org.template); if (m != null && id != org.leader && m.rank > top && !m.suspended && incompatible(id, org.template, ranks.get(org.template).length - 1) == null && (!(g.actor(id) instanceof Npc n) || n.alive)) { best = id; top = m.rank; } }
        long was = org.leader;
        org.leader = best;
        if (best != 0) record(best, org.template).rank = ranks.get(org.template).length - 1;
        history.add(g.state.clockText() + " " + org.name + ": leadership passed from " + g.nameOf(was) + " to " + (best == 0 ? "nobody" : g.nameOf(best)) + " (" + why + ")"); if (city.adversaries != null) city.adversaries.newBoss(org, was, best);
        g.state.commit("Succession", was, best, DevCity.CITY, 0, org.name + ": " + why);
        if (best == city.me) city.notices.post("You lead: " + org.name);
    }

    // ------------------------------------------------------------------ crews: helpers, orders, territory
    /** Active direct orders the player has out (the helper's order counts as one). */
    public int ordersOut() { int n = 0; for (Org o : orgs.values()) if (o.helper != 0 && g.actor(o.helper) instanceof Npc h && (h.companionOf == city.me || city.tasks.helping(h) || h.postX != 0)) n++; return n; }
    /** Recruits one willing NPC as the helper of the organisation the player commands through (3.6). */
    public String recruit(Npc n) {
        Membership me = commanding(city.me);
        Org org = me == null ? null : orgs.get(me.org);
        if (org == null || !can(me, "recruit")) return "You have no authority to recruit.";
        if (org.helper != 0) return g.nameOf(org.helper) + " already works for you.";
        if (city.crew.has(n)) return n.name + " is with you as a friend. Send them home first.";
        Membership theirs = record(n.id, org.template);
        String clash = incompatible(n.id, org.template);
        if (clash != null) return n.name + " can't join " + org.template.title() + " alongside " + clash + ".";
        if (!city.relations.willingRecruit(n)) return n.name + " won't work for you.";
        if (theirs == null) { enrol(n.id, org.template, 0, org.id); org.members.add(n.id); }
        org.helper = n.id;
        g.state.commit("HelperRecruited", city.me, n.id, DevCity.CITY, 0, org.name);
        return null;
    }
    void releaseHelper(Org org) {
        if (g.actor(org.helper) instanceof Npc h) { g.ai.brain().companions.leave(h); h.nextThink = 0; }
        org.helper = 0;
    }
    /** Orders the helper: follow, deliver a parcel to someone, or staff a permitted location. The NPC may decline. */
    public String command(String order, long target, String place) {
        Membership me = commanding(city.me);
        Org org = me == null ? null : orgs.get(me.org);
        if (org == null) return "You can't give orders.";
        if (!(g.actor(org.helper) instanceof Npc h) || !h.alive) return "You have no helper.";
        if (!order.equals("dismiss") && h.companionOf != city.me && !city.tasks.helping(h) && ordersOut() >= ORDER_CAP[Math.min(4, me.rank)]) return "You can direct at most " + ORDER_CAP[Math.min(4, me.rank)] + " orders at your rank.";
        if (!order.equals("dismiss") && h.companionOf != city.me && ordersOut() + city.crew.deals.size() >= dark.social.Crew.ORDERS) return "You can direct at most " + dark.social.Crew.ORDERS + " people at once.";
        if (g.law.inCustody(h)) return h.name + " is in custody.";
        String why = city.relations.declines(h, order);
        if (why != null) return h.name + " declines: " + why;
        switch (order) {
            case "follow" -> { g.ai.brain().companions.join(h); }
            case "staff" -> { g.ai.brain().companions.leave(h); var p = DevCity.place(place); float[] at = p.points.values().iterator().next(); h.postX = at[0]; h.postZ = at[2]; h.postY = at[1]; if (h.routine != null) { h.routine.postX = at[0]; h.routine.postZ = at[2]; h.routine.postY = at[1]; } h.nextThink = 0; }
            case "deliver" -> { g.ai.brain().companions.leave(h); city.tasks.helperDelivery(h, target); }
            case "dismiss" -> { releaseHelper(org); return null; }
            default -> { return "Unknown order."; }
        }
        g.state.commit("CrewOrder", city.me, h.id, DevCity.CITY, 0, org.template + ": " + order);
        return null;
    }
    /**
     * Sets the Family's one local-control marker (2.4.2: a marker, not ownership - nobody's property, money or home
     * changes hands). The Boss's priority; the Union never claims territory.
     */
    // ------------------------------------------------------------------ the Union's work
    /** A work stoppage: the employer it is against, the willing members who walked out, and when it lapses. */
    public static final class Stoppage {
        public final String store; public final List<Long> participants = new ArrayList<>(); public double until; public final long event; public long by;
        Stoppage(String store, double until, long event) { this.store = store; this.until = until; this.event = event; }
    }
    /** The work stoppage under way, if any (one at a time). */
    public Stoppage stoppage;
    public long claimsRepresented, assistancePaid;

    /** Active Union members' unpaid wage claims (the claims the Union may know of and act on). */
    public List<dark.econ.Money.Claim> memberClaims() {
        List<dark.econ.Money.Claim> l = new ArrayList<>();
        for (var c : city.money.claims) if (c.wage && c.amount > 0 && unionWage(c.resident)) l.add(c);
        return l;
    }
    /** Who owes a claim, by name (the business behind an account). */
    public String payerName(String account) { var a = city.ledger.get(account); return a == null ? account : a.label; }

    /**
     * Representation: a Shop Steward or above takes a willing member's unpaid wage claim to the employer, who settles
     * it as far as its funds allow (income tax withheld as on any wage). It changes nothing the employer has not funded.
     */
    public String represent(dark.econ.Money.Claim c) { return represent(c, city.me); }
    /** The same by any representative: the player, or a resident Steward or above (the Union's own move, FactionOps). */
    public String represent(dark.econ.Money.Claim c, long by) {
        if (!can(by, Role.UNION, "represent")) return "Representing members is a Shop Steward's job.";
        if (!unionWage(c.resident)) return g.nameOf(c.resident) + " is not an active member.";
        if (c.resident != by && city.relations.of(c.resident, by) < -0.2f) return g.nameOf(c.resident) + " doesn't want " + (by == city.me ? "you" : g.nameOf(by)) + " speaking for them.";
        long owed = c.amount;
        long got = city.money.settleWages(c.source, c.resident);
        g.state.commit("WageClaimRepresented", by, c.resident, DevCity.CITY, 0, payerName(c.source) + ": $" + got + " of $" + owed);
        if (got == 0) return payerName(c.source) + " can't pay yet. The claim of $" + owed + " stands.";
        claimsRepresented++;
        if (c.resident != by) city.relations.nudge(c.resident, by, 0.1f, "got their wages paid");
        if (by == city.me) city.say(payerName(c.source) + " paid $" + got + " of " + g.nameOf(c.resident) + "'s wages" + (got < owed ? " ($" + (owed - got) + " still owed)." : "."));
        if (stoppage != null) endStoppageIfSettled();
        return null;
    }
    /**
     * Worker assistance from the Union treasury (the President): a recorded grant to a member owed wages, never more
     * than they are owed, and not earnings (it does not settle or reduce the employer's debt).
     */
    public String assist(dark.econ.Money.Claim c, long amount) {
        if (!can(city.me, Role.UNION, "treasury")) return "Only the Union President authorises assistance.";
        if (c.resident == city.me) return "Officers can't approve payments to themselves.";
        var org = orgs.get("union");
        long give = Math.min(amount, Math.min(c.amount, city.ledger.balance(org.treasury)));
        if (give <= 0) return "The Union treasury can't cover it.";
        if (!city.ledger.transfer(org.treasury, dark.econ.Money.pocket(c.resident), give, "Union worker assistance", city.ledger.newEvent())) return city.ledger.lastRefusal;
        assistancePaid += give;
        city.relations.nudge(c.resident, city.me, 0.15f, "Union assistance");
        g.state.commit("WorkerAssistance", city.me, c.resident, DevCity.CITY, 0, "$" + give + " while " + payerName(c.source) + " owes $" + c.amount);
        history.add(g.state.clockText() + " assistance of $" + give + " to " + g.nameOf(c.resident));
        city.say("The Union gives " + g.nameOf(c.resident) + " $" + give + " to tide them over.");
        return null;
    }
    /** Businesses with a wage dispute: an employer owing active members wages. */
    public List<String> disputes() {
        List<String> l = new ArrayList<>();
        for (var c : memberClaims()) for (var st : city.stores.stores.values()) if (st.account.equals(c.source) && !l.contains(st.id)) l.add(st.id);
        return l;
    }
    /**
     * A work stoppage (the President): against an employer in a wage dispute, the members it employs who are willing
     * walk out and picket for up to three hours. Nobody is compelled - non-members and unwilling members keep working,
     * and the shop serves as long as someone is behind the counter. It ends when the wages are paid or it lapses.
     */
    public String callStoppage(String storeId) { return callStoppage(storeId, city.me); }
    /** The same, called by whoever leads the Union (the player, or the resident who holds the post). */
    public String callStoppage(String storeId, long by) {
        if (!can(by, Role.UNION, "collective_action")) return "Only the Union President calls a stoppage.";
        if (stoppage != null) return "A stoppage is already under way.";
        var st = city.stores.get(storeId);
        if (st == null || !disputes().contains(storeId)) return "There's no wage dispute there.";
        Stoppage sp = new Stoppage(storeId, g.state.minutes + 180, g.state.newRequestId());
        sp.by = by;
        for (long id : city.staffOf(st)) {
            if (!(g.actor(id) instanceof Npc n) || !n.alive || !unionWage(id)) continue;
            if (city.relations.of(id, by) < 0) continue;   // willing only
            sp.participants.add(id);
            n.nextThink = 0;
        }
        if (sp.participants.isEmpty()) return "None of the members there are willing to walk out.";
        stoppage = sp;
        g.state.commit("LaborDisputeOpened", by, 0, DevCity.CITY, sp.event, st.name + " owes members wages");
        g.state.commit("CollectiveActionStarted", by, 0, DevCity.CITY, sp.event, sp.participants.size() + " walk out at " + st.name);
        // the player hears of it if they called it, are in the Union or work there (a walkout is no secret to them)
        if (hears(sp))
            city.notices.post("Walkout: " + sp.participants.size() + " at the " + st.name);
        return null;
    }
    /** Whether the player hears of a stoppage: they called it, are in the Union, or work where it is. */
    boolean hears(Stoppage sp) { var st = city.stores.get(sp.store); return sp.by == city.me || has(city.me, Role.UNION) || st != null && city.staffOf(st).contains(city.me); }
    /** Whether a resident is out on the stoppage now. */
    public boolean striking(long id) { return stoppage != null && stoppage.participants.contains(id); }
    /** Ends the stoppage when it lapses or the employer has paid what it owed the members. */
    public void updateStoppage() {
        if (stoppage == null) return;
        if (g.state.minutes >= stoppage.until) endStoppage("lapsed");
        else endStoppageIfSettled();
    }
    private void endStoppageIfSettled() {
        var st = city.stores.get(stoppage.store);
        boolean owed = false;
        if (st != null) for (long id : stoppage.participants) if (city.money.wagesOwed(st.account, id) > 0) owed = true;
        if (!owed) endStoppage("wages paid");
    }
    private void endStoppage(String why) {
        var st = city.stores.get(stoppage.store);
        g.state.commit("CollectiveActionEnded", city.me, 0, DevCity.CITY, stoppage.event, (st == null ? stoppage.store : st.name) + ": " + why);
        if (hears(stoppage)) city.notices.post("Walkout over: " + (st == null ? stoppage.store : st.name) + ", " + why);
        for (long id : stoppage.participants) if (g.actor(id) instanceof Npc n) n.nextThink = 0;
        stoppage = null;
    }

    public String claimTerritory(String placeId) {
        Org org = org(city.me, Role.MAFIA);
        if (org == null || !can(city.me, Role.MAFIA, "territory")) return "Only the Family's Boss sets its local priorities.";
        org.territory = placeId;
        g.state.commit("TerritoryClaimed", city.me, 0, DevCity.CITY, 0, org.name + " -> " + placeId);
        return null;
    }
    public String affiliate(String business) {
        Org org = org(city.me, Role.MAFIA);
        if (org == null || !can(city.me, Role.MAFIA, "affiliation")) return "Only the Family's boss sets its business affiliation.";
        org.affiliation = business;
        g.state.commit("AffiliationSet", city.me, 0, DevCity.CITY, 0, org.name + " -> " + business);
        return null;
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> ms = new ArrayList<>();
        for (Member x : members.values()) {
            List<Object> recs = new ArrayList<>();
            for (Membership r : x.records) recs.add(List.of(r.role.name(), r.rank, r.org, r.duties, r.dutiesAtRank, r.milestone, r.since, r.suspended));
            Map<String, Object> ap = new LinkedHashMap<>(); x.approval.forEach((k, v) -> ap.put(k.name(), v));
            Map<String, Object> d = new LinkedHashMap<>(); d.put("who", x.who); d.put("records", recs); d.put("approval", ap);
            ms.add(d);
        }
        m.put("members", ms);
        List<Object> os = new ArrayList<>();
        for (Org o : orgs.values()) { Map<String, Object> d = new LinkedHashMap<>(); d.put("id", o.id); d.put("name", o.name); d.put("template", o.template.name()); d.put("treasury", o.treasury); d.put("leader", o.leader); d.put("members", new ArrayList<>(o.members)); d.put("territory", o.territory == null ? "" : o.territory); d.put("affiliation", o.affiliation == null ? "" : o.affiliation); d.put("helper", o.helper); os.add(d); }
        m.put("orgs", os);
        Map<String, Object> st = new LinkedHashMap<>(); stages.forEach((k, v) -> st.put(k, v.name()));
        m.put("stages", st);
        m.put("history", new ArrayList<>(history));
        Map<String, Object> uc = new LinkedHashMap<>(); unionChangedAt.forEach((k, v) -> uc.put(String.valueOf(k), v));
        m.put("unionChangedAt", uc);
        if (stoppage != null) m.put("stoppage", List.of(stoppage.store, stoppage.until, stoppage.event, new ArrayList<>(stoppage.participants)));
        m.put("unionWork", List.of(claimsRepresented, assistancePaid));
        List<Object> ws = new ArrayList<>(); for (Word w : word) ws.add(List.of(w.key, w.from, w.name, w.line, w.due, w.inPerson, w.ring));
        if (!ws.isEmpty()) m.put("word", ws);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        if (!m.containsKey("members")) return;
        members.clear();
        java.util.Set<Long> retired = new java.util.HashSet<>();
        for (Object o : (List<Object>) m.get("members")) {
            if (!(o instanceof Map<?, ?> raw)) continue;
            Map<String, Object> d = (Map<String, Object>) raw;
            Member x = member(Data.lng(d, "who", 0));
            for (Object ro : (List<Object>) d.getOrDefault("records", List.of())) {
                List<Object> l = (List<Object>) ro;
                Role role = Role.parse((String) l.get(0));
                if (role == null) retired.add(x.who);
                if (role == null || l.size() < 8) continue;   // a record from an older build that no longer maps to anything
                Membership r = new Membership(role);
                r.rank = ((Number) l.get(1)).intValue(); r.org = (String) l.get(2); r.duties = ((Number) l.get(3)).intValue(); r.dutiesAtRank = ((Number) l.get(4)).intValue();
                r.milestone = ((Number) l.get(5)).intValue(); r.since = ((Number) l.get(6)).doubleValue(); r.suspended = (Boolean) l.get(7);
                x.records.add(r);
            }
            ((Map<String, Object>) d.getOrDefault("approval", Map.of())).forEach((k, v) -> { Role ar = Role.parse(k); if (ar != null) x.approval.put(ar, ((Number) v).intValue()); });
        }
        var known = new java.util.HashSet<>(members.keySet());
        orgs.clear();
        for (Object o : (List<Object>) m.getOrDefault("orgs", List.of())) {
            Map<String, Object> d = (Map<String, Object>) o;
            Role template = Role.parse((String) d.get("template"));
            if (template == null) continue;
            Org org = new Org((String) d.get("id"), (String) d.get("name"), template, (String) d.get("treasury"));
            org.leader = Data.lng(d, "leader", 0);
            for (Object x : (List<Object>) d.getOrDefault("members", List.of())) org.members.add(((Number) x).longValue());
            String t = Data.str(d, "territory", ""), a = Data.str(d, "affiliation", "");
            org.territory = t.isEmpty() ? null : t; org.affiliation = a.isEmpty() ? null : a;
            org.helper = Data.lng(d, "helper", 0);
            orgs.put(org.id, org);
        }
        stages.clear();
        ((Map<String, Object>) m.getOrDefault("stages", Map.of())).forEach((k, v) -> { for (Stage st : Stage.values()) if (st.name().equals(v)) stages.put(k, st); });
        history.clear(); for (Object o : (List<Object>) m.getOrDefault("history", List.of())) history.add(String.valueOf(o));
        // a save from before an organisation existed (the Union): it is founded with its fixture people seated, and
        // residents whose records belonged to a retired group take up their present standing (the player's own
        // history is left alone - their retired memberships are simply gone)
        java.util.Set<Role> founded = java.util.EnumSet.noneOf(Role.class);
        for (Map<String, Object> o : Data.list(Data.root(), "orgs")) {
            String id = Data.str(o, "id", "?");
            if (orgs.containsKey(id)) continue;
            Org org = orgFrom(o); orgs.put(id, org); founded.add(org.template);
            if (!city.ledger.has(org.treasury)) for (Map<String, Object> a : Data.list(Data.root(), "accounts")) if (org.treasury.equals(Data.str(a, "id", ""))) { city.ledger.open(org.treasury, Data.str(a, "label", org.name), 0); }
        }
        retired.remove(city.me);
        if (!founded.isEmpty()) seatFixture(founded::contains, id -> id != city.me);
        if (!retired.isEmpty()) seatFixture(r -> true, retired::contains);
        // Howard: and whoever's moved in since that save was made starts out as what they are, not as nobody
        for (Map<String, Object> o : Data.list(Data.root(), "orgs")) if (orgs.get(Data.str(o, "id", "?")) instanceof Org org) for (Object x : Data.raw(o, "members")) { Long id = Residents.IDS.get(String.valueOf(x)); if (id != null && !known.contains(id)) org.members.add(id); }
        seatFixture(r -> true, id -> !known.contains(id));
        unionChangedAt.clear(); ((Map<String, Object>) m.getOrDefault("unionChangedAt", Map.of())).forEach((k, v) -> unionChangedAt.put(Long.parseLong(k), ((Number) v).doubleValue()));
        stoppage = null;
        if (m.get("stoppage") instanceof List<?> sl && sl.size() == 4) {
            stoppage = new Stoppage((String) sl.get(0), ((Number) sl.get(1)).doubleValue(), ((Number) sl.get(2)).longValue());
            for (Object o : (List<?>) sl.get(3)) stoppage.participants.add(((Number) o).longValue());
        }
        word.clear();
        if (m.get("word") instanceof List<?> ws) for (Object o : ws) if (o instanceof List<?> l && l.size() == 7)
            word.add(new Word((String) l.get(0), ((Number) l.get(1)).longValue(), (String) l.get(2), (String) l.get(3), ((Number) l.get(4)).doubleValue(), (Boolean) l.get(5), (Boolean) l.get(6)));
        if (m.get("unionWork") instanceof List<?> uw && uw.size() == 2) { claimsRepresented = ((Number) uw.get(0)).longValue(); assistancePaid = ((Number) uw.get(1)).longValue(); }
    }
}
