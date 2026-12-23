package dark.role;

import dark.City;
import dark.econ.Money;
import dark.life.Recovery;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.ui.Dialog;

/**
 * Killing for money, and the reasons people pay for it. Somebody gets hurt and remembers who did it. If they run with a
 * crew it goes up the chain and the boss decides. If they don't, they save up. The money's put aside when somebody
 * says yes, and it goes to whoever did it or back where it came from, once. Nobody gets a dot on a map.
 */
public final class Contracts {
    public enum State { REQUESTED, ACTIVE, SUSPENDED, COMPLETED, FAILED, INVALIDATED, CANCELLED, EXPIRED; public boolean open() { return ordinal() < 3; } }
    /** OPEN it still hurts, REPORTED somebody above knows, SANCTIONED it's being dealt with, RESTITUTION paid for. */
    public enum Standing { OPEN, REPORTED, WARNED, SANCTIONED, DISMISSED, RESTITUTION, RESOLVED; public boolean live() { return ordinal() < 3; } }

    public static final class Grievance {
        public final long id, root, holder; public long subject; public final String kind; public int severity; public final double minutes; public float sure;
        public Standing standing = Standing.OPEN; public String org = "", note = ""; public long told; public int times = 1;
        Grievance(long id, long root, long holder, long subject, String kind, int severity, double minutes, float sure) { this.id = id; this.root = root; this.holder = holder; this.subject = subject; this.kind = kind; this.severity = severity; this.minutes = minutes; this.sure = sure; }
    }
    public static final class Contract {
        public final long id, by, subject, grievance, amount; public final String org; public final double made;
        public State state = State.REQUESTED; public long who, offered; public double due = -1, offerTill = -1; public String from = "", outcome = ""; public boolean intro, downed, known, tried;
        double engagedAt = -1, lookAt = -1; float seenX = Float.NaN, seenZ;
        Contract(long id, String org, long by, long subject, long grievance, long amount, double made) { this.id = id; this.org = org; this.by = by; this.subject = subject; this.grievance = grievance; this.amount = amount; this.made = made; }
        public boolean engaged() { return engagedAt >= 0; }
    }
    /** What they're known for: taken, done, walked away from, came to nothing. */
    public static final class Record { public int taken, done, quit, off; }

    public static final long[] TIERS = {500, 1500, 3000, 5000};
    public static final double LASTS = 72 * 60, COOLDOWN = 48 * 60, GRACE = 24 * 60, OFFER = 24 * 60;
    public static final String ESCROW = "escrow:contracts";
    private static final int KEEP = 160;

    private final Rpg g;
    private final City city;
    public final List<Grievance> grievances = new ArrayList<>();
    public final List<Contract> contracts = new ArrayList<>();
    public final Map<Long, Record> records = new LinkedHashMap<>();
    public final Map<Long, Double> cooling = new LinkedHashMap<>();
    public final List<String> log = new ArrayList<>();
    public boolean available;
    private long next = 1, hour = Long.MIN_VALUE;
    private double thinkAt;
    private final Map<String, Long> moved = new LinkedHashMap<>();

    public Contracts(Rpg g, City city) { this.g = g; this.city = city; }

    // ------------------------------------------------------------------ who wronged who
    public static int severity(String kind) {
        return switch (kind) {
            case "MURDER", "ARMED_ASSAULT", "KIDNAPPING" -> 4;
            case "ASSAULT", "ROBBERY", "ARMED_ROBBERY", "ARSON" -> 3;
            case "THEFT", "BURGLARY", "PICKPOCKET", "VANDALISM" -> 2;
            case "DISORDERLY", "BRANDISHING" -> 1;
            default -> 0;
        };
    }
    static String deed(String kind) {
        return switch (kind) { case "MURDER" -> "killed one of ours"; case "ARMED_ASSAULT" -> "pulled a weapon on us"; case "ASSAULT" -> "put hands on us"; case "ROBBERY", "ARMED_ROBBERY" -> "robbed us"; case "KIDNAPPING" -> "took one of ours"; case "ARSON" -> "burned us out"; default -> "did us wrong"; };
    }
    /** Something was done to somebody. They remember it, and so does anyone there who'd care. */
    public void wronged(Actor by, long victim, String kind, long root, List<Npc> seen) {
        int s = severity(kind); if (s == 0 || by == null || victim == 0 || victim == by.id) return;
        if (by instanceof Npc n && (n.watch() || n.soldier)) return;   // that's their job, apparently
        boolean mask = by == g.player ? city.wardrobe.worn("mask") != null : by.look != null && by.look.mask != 0;
        Actor v = g.actor(victim);
        if (v == g.player) { if (v.alive && Math.hypot(by.x - v.x, by.z - v.z) < 30) hold(root, victim, mask ? 0 : by.id, kind, s, mask ? 0 : 1); }
        else if (v instanceof Npc n && n.alive && !n.watch() && g.ai.canSee(n, by)) hold(root, victim, mask ? 0 : by.id, kind, s, mask ? 0 : .95f);
        if (s >= 3 && seen != null) for (Npc w : seen) {
            if (w.id == victim || w.id == by.id || w.watch() || !g.ai.canSee(w, by)) continue;
            Roles.Membership a = city.roles.crew(w.id), b = city.roles.crew(victim);
            if (a != null && b != null && a.role == b.role && (city.roles.crew(by.id) == null || city.roles.crew(by.id).role != a.role) || kind.equals("MURDER") && city.relations.of(w.id, victim) > .4f) hold(root, w.id, mask ? 0 : by.id, kind, s, mask ? 0 : .85f);
        }
    }
    public Grievance hold(long root, long holder, long subject, String kind, int severity, float sure) {
        for (Grievance q : grievances) if (q.holder == holder && (q.root == root || q.subject == subject && subject != 0 && q.standing.live() && g.state.minutes - q.minutes < 10)) { if (severity > q.severity) q.severity = severity; if (q.subject == 0) { q.subject = subject; q.sure = sure; } return q; }
        Grievance q = new Grievance(next++, root, holder, subject, kind, severity, g.state.minutes, sure);
        if (subject != 0) for (Grievance o : grievances) if (o.holder == holder && o.subject == subject && o.severity >= 3) q.times++;
        grievances.add(q);
        if (grievances.size() > KEEP) for (int i = 0; i < grievances.size(); i++) { Grievance o = grievances.get(i); if (o.holder != city.me && contracts.stream().noneMatch(c -> c.state.open() && c.grievance == o.id)) { grievances.remove(i); break; } }
        return q;
    }
    public Grievance grievance(long id) { for (Grievance q : grievances) if (q.id == id) return q; return null; }
    private boolean worthIt(Grievance q, boolean org) { return q.subject != 0 && q.sure >= .7f && q.standing.live() && (q.severity >= 4 || q.severity == 3 && (!org || q.times > 1)); }

    // ------------------------------------------------------------------ the rules
    private boolean busy(long who) { for (Contract c : contracts) if (c.state.open() && c.who == who) return true; return false; }
    private boolean asked(long by) { for (Contract c : contracts) if (c.state.open() && c.by == by && c.org.isEmpty()) return true; return false; }
    private boolean marked(long subject) { for (Contract c : contracts) if (c.state.open() && c.subject == subject) return true; return false; }
    /** Why nobody can be paid to go after them, or null. Says nothing it shouldn't. */
    public String offLimits(long subject) {
        if (marked(subject)) return "Not now.";
        if (g.state.minutes < cooling.getOrDefault(subject, -1d)) return "Too soon.";
        if (subject == city.me) return city.law.custodial() ? "Not now." : null;
        if (!(g.actor(subject) instanceof Npc n) || !n.alive || city.recovery.isDowned(n) || g.law.inCustody(n)) return "Not now.";
        if (Recovery.protectedResident(n) || n.watch() || n.soldier || n.routine == null || city.roles.role(n.id) == Roles.Role.MEDICAL_RESPONDER) return "Nobody will touch that one.";
        Roles.Org o = city.roles.org(n.id); if (o != null && (o.leader == n.id || o.members.size() <= 3)) return "Nobody will touch that one.";
        return null;
    }
    private Roles.Role role(long who) { return city.roles.role(who); }
    /** Somebody who'd take money for it: owns a gun already, no badge, no crew, and the stomach for it. */
    public boolean wouldDo(Npc n, String org) {
        if (n == null || !n.alive || !n.loaded || n.watch() || n.soldier || n.routine == null || city.recovery.isDowned(n) || g.law.inCustody(n) || n.companionOf != 0 || busy(n.id) || !armed(n)) return false;
        var o = city.roles.org(n.id);
        if (!org.isEmpty() && o != null && o.id.equals(org)) return o.leader != n.id;
        if (city.roles.tight(n.id)) return false;
        Roles.Role r = role(n.id); if (r != Roles.Role.CIVILIAN && r != Roles.Role.INDEPENDENT_CRIMINAL) return false;
        return r == Roles.Role.INDEPENDENT_CRIMINAL || FactionOps.willingness(n.routine.trait) >= 40;
    }
    private static boolean armed(Npc n) { var m = n.eq.get(rpg.item.ItemDef.Slot.MAIN); if (m != null && dark.item.CityItems.firearm(m.def)) return true; for (var i : n.inv.stacks()) if (i != null && dark.item.CityItems.firearm(i.def)) return true; return false; }
    /** The most they'd be offered, going on what they've done and what's in the account. 0 when there isn't the money. */
    long price(long have, int severity, long who) {
        int done = records.containsKey(who) ? records.get(who).done : 0, top = severity >= 4 && done >= 6 ? 3 : done >= 3 ? 2 : done >= 1 ? 1 : 0;
        for (int i = top; i >= 0; i--) if (have >= TIERS[i]) return TIERS[i];
        return 0;
    }
    private String purse(long who, long amount) { return city.money.pocketOf(who) >= amount ? Money.pocket(who) : city.money.checkingOf(who) >= amount ? Money.checking(who) : null; }
    private long funds(long who) { return Math.max(city.money.pocketOf(who), city.money.checkingOf(who)); }
    private Record record(long who) { return records.computeIfAbsent(who, k -> new Record()); }
    private void note(String s) { log.add(g.state.clockText() + "\t" + s); if (log.size() > 80) log.remove(0); }

    // ------------------------------------------------------------------ the life of one
    public Contract request(Grievance q, String org, long by, long amount) {
        if (q == null || by == q.subject || offLimits(q.subject) != null || org.isEmpty() && asked(by)) return null;
        if (!org.isEmpty()) for (Contract c : contracts) if (c.state.open() && c.org.equals(org)) return null;
        Contract c = new Contract(next++, org, by, q.subject, q.id, amount, g.state.minutes); c.offerTill = g.state.minutes + OFFER; contracts.add(c);
        if (contracts.size() > KEEP) for (int i = 0; i < contracts.size(); i++) if (!contracts.get(i).state.open()) { contracts.remove(i); break; }
        note(g.nameOf(by) + " wants " + g.nameOf(q.subject) + " gone, $" + amount);
        return c;
    }
    /** They shake on it. The money leaves whoever's paying, right now, or there's no deal. */
    public String accept(Contract c, long who) {
        if (c.state != State.REQUESTED) return "That's gone.";
        if (who == c.subject || who == c.by) return "No.";
        if (busy(who)) return "One at a time.";
        if (g.state.minutes > c.offerTill) { end(c, State.EXPIRED, "nobody took it"); return "That's gone."; }
        Grievance q = grievance(c.grievance); if (q == null || !q.standing.live() && q.standing != Standing.SANCTIONED) { end(c, State.INVALIDATED, "settled"); return "That's settled."; }
        c.state = State.CANCELLED; String no = offLimits(c.subject); c.state = State.REQUESTED; if (no != null) { end(c, State.INVALIDATED, "out of reach"); return "That's off."; }
        String from = c.org.isEmpty() ? purse(c.by, c.amount) : city.roles.orgs.containsKey(c.org) ? city.roles.orgs.get(c.org).treasury : null;
        city.ledger.open(ESCROW, "Held money", 0);
        if (from == null || !city.ledger.transfer(from, ESCROW, c.amount, "put aside", city.ledger.newEvent())) { end(c, State.INVALIDATED, "no money"); return "They can't pay."; }
        c.from = from; c.who = who; c.state = State.ACTIVE; c.due = g.state.minutes + LASTS; record(who).taken++;
        note(g.nameOf(who) + " took it: " + g.nameOf(c.subject) + ", $" + c.amount);
        g.state.commit("ContractAccepted", c.by, who, DevCity.CITY, c.id, "$" + c.amount);
        overheard(c);
        return null;
    }
    /** Two people agreeing on a murder, in public. If somebody's standing right there, that's their problem now. */
    private void overheard(Contract c) {
        if (!(g.actor(c.by) instanceof Actor a) || !(g.actor(c.who) instanceof Actor b) || Math.hypot(a.x - b.x, a.z - b.z) > 5) return;
        for (Npc n : g.npcs) {
            if (n == a || n == b || !n.alive || !n.loaded || n.asleep() || n.distTo(a) > 5 || !g.vox.sight(n.x, n.eyeY(), n.z, a.x, a.eyeY(), a.z)) continue;
            if (c.subject == city.me && city.relations.of(n.id, city.me) >= .1f) { warn(c, n); continue; }
            if (city.roles.tight(n.id)) continue;
            if (a == g.player || b == g.player) { g.law.crime(g.player, "CONTRACT", 0, 0, null, g.state.newRequestId()); g.ai.say(n, "Did you just say what I think you said?"); return; }
        }
    }
    private void warn(Contract c, Npc n) { if (c.known) return; c.known = true; city.phone.message("contract:" + c.id, n.name, "Watch your back. Somebody's paying to have you hurt. I heard " + g.nameOf(c.by) + " say it."); }
    public void end(Contract c, State s, String why) {
        if (!c.state.open()) return;
        boolean held = !c.from.isEmpty(); c.state = s; c.outcome = why; Grievance q = grievance(c.grievance);
        if (held && s == State.COMPLETED) city.money.pay(ESCROW, c.who, c.amount, Money.Route.POCKET, "a job", city.ledger.newEvent(), false);
        else if (held) { String to = city.ledger.has(c.from) ? c.from : Money.checking(c.by); city.ledger.transfer(ESCROW, to, c.amount, "money back", city.ledger.newEvent()); }
        if (c.who != 0) { Record r = record(c.who); if (s == State.COMPLETED) r.done++; else if (s == State.CANCELLED || s == State.EXPIRED) r.quit++; else r.off++; }
        if (s == State.COMPLETED || c.tried) cooling.put(c.subject, g.state.minutes + COOLDOWN);
        if (q != null) { if (s == State.COMPLETED) q.standing = Standing.RESOLVED; else if (q.standing == Standing.SANCTIONED) q.standing = Standing.REPORTED; }
        if (g.actor(c.who) instanceof Npc n) { if (n.duty != null && n.duty.incident == c.id && n.duty.why.startsWith("looking for some")) n.duty = null; if (s != State.COMPLETED && n.fightTarget == c.subject) n.fightTarget = 0; n.nextThink = 0; }
        note(g.nameOf(c.subject) + ": " + s.name().toLowerCase() + ", " + why);
        g.state.commit("ContractClosed", c.by, c.who, DevCity.CITY, c.id, s + ": " + why);
        if (c.who == city.me) { if (s == State.COMPLETED) city.phone.message("contract:" + c.id, g.nameOf(c.by), "It's done. We're square."); else if (s != State.CANCELLED) city.phone.message("contract:" + c.id, g.nameOf(c.by), "Forget the job. It's off."); }
        else if (c.by == city.me && held) city.phone.message("contract:" + c.id, g.nameOf(c.who), s == State.COMPLETED ? "It's done. Don't call me." : "Couldn't do it. You get your money back.");
    }

    // ------------------------------------------------------------------ what happened to them
    public void downed(Actor v, Actor by) { for (Contract c : contracts) if (c.state.open() && c.who != 0 && c.subject == v.id && by != null && by.id == c.who) { c.downed = true; c.tried = true; } }
    /** Somebody's dead for good (or it's you, on the floor). Pays out only if the right person did it. */
    public void died(Actor v, long by) {
        for (Contract c : List.copyOf(contracts)) {
            if (!c.state.open()) continue;
            if (c.subject == v.id) {
                boolean theirs = c.who != 0 && (by == c.who || by == 0 && c.downed);
                if (theirs) { if (c.who != city.me && v != g.player) city.factionOps.deathDay = Math.floor(g.state.minutes / 1440); end(c, State.COMPLETED, "done"); }
                else if (v != g.player) end(c, State.INVALIDATED, "somebody else got there");
            } else if (c.who == v.id && v != g.player) end(c, State.FAILED, "died trying");
            else if (c.by == v.id && v != g.player && c.org.isEmpty()) end(c, State.INVALIDATED, "nobody left to pay");
        }
    }

    // ------------------------------------------------------------------ the clock
    /** Whether that crew's already made its move this hour. */
    public boolean moved(String org) { return moved.getOrDefault(org, -1L) == (long) Math.floor(g.state.minutes / 60); }
    public void update() {
        if (g.time < thinkAt) return; thinkAt = g.time + .4;
        city.flags.raise("contracts.from", g.state.minutes);
        double now = g.state.minutes;
        for (Contract c : List.copyOf(contracts)) {
            if (c.state == State.REQUESTED && now > c.offerTill) end(c, State.EXPIRED, "nobody took it");
            else if (c.state.open() && c.due > 0 && now > c.due) end(c, State.EXPIRED, "ran out of time");
            else if (c.state.open() && c.who != 0 && c.who != city.me) work(c);
        }
        if (available && introDue()) intro();
        long h = (long) Math.floor(now / 60); if (h == hour) return; boolean first = hour == Long.MIN_VALUE; hour = h; if (first) return;
        cooling.values().removeIf(t -> t < now);
        passUp(); for (Roles.Org o : city.roles.orgs.values()) if (o.template.syndicate()) review(o);
        private_(); hire();
    }
    /** Somebody in a crew tells somebody above them. In person if they're about, otherwise it gets there. */
    private void passUp() {
        for (Grievance q : List.copyOf(grievances)) {
            if (q.standing != Standing.OPEN || q.holder == city.me || !(g.actor(q.holder) instanceof Npc n) || !n.alive || g.law.inCustody(n) || city.recovery.isDowned(n)) continue;
            Roles.Org o = city.roles.org(q.holder); if (o == null || !o.template.syndicate()) continue;
            Npc up = above(o, n); if (up != null || o.leader == n.id) tell(q, o, up == null ? n.id : up.id);
        }
    }
    private Npc above(Roles.Org o, Npc n) { Npc b = null; int mine = city.roles.record(n.id, o.template) == null ? 0 : city.roles.record(n.id, o.template).rank; for (long id : o.members) if (id != n.id && id != city.me && g.actor(id) instanceof Npc m && m.alive && !g.law.inCustody(m)) { var r = city.roles.record(id, o.template); if (r != null && r.rank > mine && (b == null || r.rank < city.roles.record(b.id, o.template).rank)) b = m; } return b; }
    public void tell(Grievance q, Roles.Org o, long to) {
        for (Grievance p : grievances) if (p != q && p.org.equals(o.id) && p.standing != Standing.OPEN && p.subject == q.subject && p.root == q.root) { q.standing = Standing.DISMISSED; q.note = "already heard"; return; }
        q.standing = Standing.REPORTED; q.org = o.id; q.told = to; note(g.nameOf(q.holder) + " told " + g.nameOf(to) + " about " + (q.subject == 0 ? "somebody" : g.nameOf(q.subject)));
        if (g.actor(q.holder) instanceof Npc n && g.actor(to) instanceof Npc m && n.distTo(m) < 7) g.ai.say(n, "You need to hear what happened.");
    }
    /** One decision an hour, and only from somebody allowed to make it. If that's you, it waits for you. */
    private void review(Roles.Org o) {
        if (o.leader == city.me) return;
        long boss = o.leader; if (!(g.actor(boss) instanceof Npc b) || !b.alive || g.law.inCustody(b)) return;
        for (Grievance q : grievances) {
            if (!q.org.equals(o.id) || q.standing != Standing.REPORTED) continue;
            if (q.subject == 0) { if (g.state.minutes - q.minutes > 3 * 1440) { q.standing = Standing.DISMISSED; q.note = "never found out who"; } continue; }
            if (!worthIt(q, true)) { q.standing = q.severity <= 1 ? Standing.DISMISSED : Standing.WARNED; q.note = "not worth it"; return; }
            double r = g.roll(q.id * 31, boss); long day = (long) Math.floor(g.state.minutes / 1440);
            if (day == lastSaid(o.id)) return;
            if (r < .4) { q.standing = Standing.WARNED; q.note = "let it go, this time"; }
            else sanction(q, o, boss);
            return;
        }
    }
    private long lastSaid(String org) { return moved.getOrDefault(org, -100L) / 24; }
    public String sanction(Grievance q, Roles.Org o, long by) {
        var m = city.roles.record(by, o.template); if (m == null || m.rank < 3 && by != o.leader || m.suspended) return "Not your call.";   // nobody above him: it's his call
        if (!worthIt(q, true)) return "Not for that.";
        if (moved(o.id)) return "Not this hour.";
        String no = offLimits(q.subject); if (no != null) return no;
        long have = city.ledger.balance(o.treasury) - FactionOps.RESERVE, pay = q.severity >= 4 && have >= TIERS[1] * 3 ? TIERS[1] : have >= TIERS[0] ? TIERS[0] : 0; if (pay == 0) return "The money isn't there.";
        Contract c = request(q, o.id, by, pay); if (c == null) return "One at a time.";
        q.standing = Standing.SANCTIONED; moved.put(o.id, (long) Math.floor(g.state.minutes / 60)); hire(); return null;
    }
    /** People with no crew, a grudge and savings. Most of them think better of it. */
    private void private_() {
        long day = (long) Math.floor(g.state.minutes / 1440);
        for (Grievance q : List.copyOf(grievances)) {
            if (q.holder == city.me || q.standing != Standing.OPEN || !worthIt(q, false) || !(g.actor(q.holder) instanceof Npc n) || !n.alive || n.watch() || city.roles.tight(n.id) || n.routine == null) continue;
            var t = dark.social.Temperament.of(n).objective; double lean = t == dark.social.Temperament.Objective.CONFRONT ? .10 : t == dark.social.Temperament.Objective.OWN_GOAL ? .06 : .015;
            if (q.kind.equals("MURDER")) lean *= 2; if (g.roll(q.id * 7919 + day, (long) Math.floor(g.state.minutes / 60)) > lean / 4) continue;
            long pay = price(funds(n.id), q.severity, 0); if (pay > 0 && request(q, "", n.id, pay) != null) return;
        }
    }
    /** Finds somebody for every job going begging. You hear about it if you've said you'd listen. */
    private void hire() {
        for (Contract c : List.copyOf(contracts)) {
            if (c.state != State.REQUESTED || c.who != 0 || c.by == city.me || c.offered == city.me) continue;
            if (available && c.subject != city.me && !busy(city.me) && contracts.stream().noneMatch(q -> q.state == State.REQUESTED && q.offered == city.me) && city.relations.of(c.by, city.me) >= -.1f && !fellow(c.subject, city.me)) { offer(c); continue; }
            Npc best = null; double top = 0;
            for (Npc n : g.npcs) if (wouldDo(n, c.org) && n.id != c.by && n.id != c.subject && !fellow(n.id, c.subject) && city.relations.of(n.id, c.subject) < .2f) { double v = g.roll(c.id * 13, n.id) + (records.containsKey(n.id) ? .3 : 0); if (v > top) { top = v; best = n; } }
            if (best != null) { if (accept(c, best.id) == null) return; }
        }
    }
    private boolean fellow(long a, long b) { var x = city.roles.crew(a); var y = city.roles.crew(b); return x != null && y != null && x.role == y.role; }
    private void offer(Contract c) {
        c.offered = city.me; String n = g.nameOf(c.by);
        if (g.actor(c.by) instanceof Npc b && city.relations.of(b.id, city.me) > .05f) city.phone.message("contract:" + c.id, n, "Got work, if you want it. Not over the phone. Come and see me.");
        else city.notices.post("Contract: see " + n);
    }

    // ------------------------------------------------------------------ the first one
    private boolean introDue() { return !city.flags.has("contracts.intro") && !busy(city.me) && g.state.minutes - city.flags.since("contracts.from") >= 0; }
    /** Two real people, one of them with the money and a reason. Said no? Then that's that, it isn't offered twice. */
    private void intro() {
        Grievance q = null;
        for (Grievance x : grievances) if (x.holder != city.me && x.subject != city.me && worthIt(x, false) && !city.roles.tight(x.holder) && g.actor(x.holder) instanceof Npc h && h.alive && !h.watch() && funds(h.id) >= TIERS[0] && offLimits(x.subject) == null) { q = x; break; }
        if (q == null) {
            Npc a = null, b = null; double ta = 0, tb = 0;
            for (Npc n : g.npcs) { if (!n.alive || !n.loaded || n.watch() || n.soldier || n.routine == null || role(n.id) == Roles.Role.MEDICAL_RESPONDER || city.roles.tight(n.id) || n.companionOf != 0) continue; double r = g.roll(0x1A7, n.id); if (funds(n.id) >= TIERS[0] && r > ta) { ta = r; a = n; } }
            for (Npc n : g.npcs) if (n != a && a != null && n.loaded && offLimits(n.id) == null && !city.roles.tight(n.id) && role(n.id) == Roles.Role.CIVILIAN && city.relations.of(a.id, n.id) < .1f) { double r = g.roll(0x51F, n.id); if (r > tb) { tb = r; b = n; } }
            if (a == null || b == null) return;
            q = hold(-next, a.id, b.id, "ARMED_ROBBERY", 4, 1); q.note = "before you got here";
        }
        Contract c = request(q, "", q.holder, TIERS[0]); if (c == null) return;
        c.intro = true; c.offerTill = g.state.minutes + LASTS; city.flags.raise("contracts.intro", g.state.minutes); offer(c);
    }

    // ------------------------------------------------------------------ somebody's out there working
    private void work(Contract c) {
        Npc n = g.actor(c.who) instanceof Npc x ? x : null; Actor v = g.actor(c.subject); double now = g.state.minutes;
        if (n == null || v == null) return;
        if (!n.alive && !city.recovery.isDowned(n)) { end(c, State.FAILED, "died trying"); return; }
        boolean out = city.recovery.isDowned(n) || g.law.inCustody(n) || city.consciousness.unconscious(n);
        if (out) { if (c.engaged()) { c.tried = true; end(c, State.FAILED, "didn't walk away from it"); } else c.state = State.SUSPENDED; return; }
        c.state = State.ACTIVE;
        if (!n.loaded || v instanceof Npc z && !z.loaded) return;
        if (c.engaged()) { fight(c, n, v); return; }
        if (v == g.player ? !fairGame() : !v.alive || v instanceof Npc t && (city.recovery.isDowned(t) || g.law.inCustody(t)) || city.factionOps.deathDay == Math.floor(now / 1440)) { letGo(c, n); return; }
        if (n.fightTarget != 0 || n.fearOf != 0 || n.asleep() || n.duty != null && n.duty.incident != c.id) return;
        boolean sees = g.ai.canSee(n, v); float d = n.distTo(v); if (sees) { c.seenX = v.x; c.seenZ = v.z; c.lookAt = g.time; }
        if (sees && d < 13) {
            // not in front of the police. They're paid, not stupid
            for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && o.distTo(n) < 28 && g.ai.canSee(o, n)) return;
            if (v == g.player && city.adversaries.held() != null) return;
            c.engagedAt = g.time; c.tried = true; n.duty = null; note(g.nameOf(n.id) + " found " + g.nameOf(v.id));
            if (v == g.player) { city.adversaries.claim(n.id); c.known = true; }
            g.ai.say(n, dark.ai.GangTalk.say(g, n, v == g.player ? "Nothing personal. Somebody paid for you." : "This is from an old friend."));
            g.ai.provoked(n, v); city.policeArms.ready(n, v); return;
        }
        // where they were a minute ago, or where they always are. Nobody hands out live coordinates
        float gx, gz; boolean warm = !Float.isNaN(c.seenX) && g.time - c.lookAt < 60;
        if (warm) { gx = c.seenX; gz = c.seenZ; }
        else { double h = g.state.hourOfDay(); if (h < 9 || h > 23) { letGo(c, n); return; } float[] at = haunt(c, v); gx = at[0]; gz = at[1]; }
        if (n.duty == null || !warm && n.duty.arrived() && g.time - n.duty.arrivedAt > 60 || Math.hypot(n.duty.x - gx, n.duty.z - gz) > (warm ? 2 : 30)) { n.duty = new Duty(Duty.Kind.EVENT, c.id, gx, gz, Float.NaN, false, g.time + 240, "looking for somebody"); n.duty.within = warm ? 1.5f : 6; n.nextThink = 0; }
    }
    private void letGo(Contract c, Npc n) { if (n.duty != null && n.duty.incident == c.id && n.duty.why.startsWith("looking for some")) { n.duty = null; n.nextThink = 0; } }
    private float[] haunt(Contract c, Actor v) {
        if (v instanceof Npc t && t.routine != null) { double h = g.state.hourOfDay(); boolean home = h < 10 || h > 20; if (!home && t.routine.postX != 0) return new float[]{t.routine.postX, t.routine.postZ}; if (t.homeX != 0) return new float[]{t.homeX, t.homeZ}; }
        var u = v == g.player ? city.leases.home(city.me) : null;
        if (u != null && city.relations.dealtWith(c.by, city.me)) { float[] door = city.enforcement.entrance(u.place()); if (door != null) return door; }
        return new float[]{DevCity.spawnX, DevCity.spawnZ};
    }
    /** New in town, locked up, laid up or in the middle of something: not today. */
    public boolean fairGame() { if (g.notarget()) return false;
        var p = g.player; double from = city.flags.since("contracts.from");
        return p.alive && !Double.isNaN(from) && g.state.minutes - from >= GRACE && !city.law.custodial() && !g.law.inCustody(p) && !city.recovery.guarded() && !city.consciousness.unconscious(p);
    }
    private void fight(Contract c, Npc n, Actor v) {
        double t = g.time - c.engagedAt;
        if (c.downed && v instanceof Npc q) {
            if (q.alive) { end(c, State.FAILED, "they lived"); return; }
            if (n.duty == null) { float dx = n.x - v.x, dz = n.z - v.z, d = (float) Math.max(.1, Math.hypot(dx, dz)); n.fightTarget = 0; n.duty = new Duty(Duty.Kind.EVENT, c.id, n.x + dx / d * 40, n.z + dz / d * 40, Float.NaN, true, g.time + 30, "looking for somewhere else to be"); n.nextThink = 0; }
            return;
        }
        if (!v.alive) return;   // the death settles it, not this
        if (t > 90 || n.distTo(v) > 70) { n.fightTarget = 0; n.provokedUntil = 0; end(c, State.FAILED, "they got away"); return; }
        if (n.fightTarget != v.id && n.fearOf == 0 && g.ai.canSee(n, v)) { g.ai.provoked(n, v); city.policeArms.ready(n, v); }
    }

    // ------------------------------------------------------------------ you
    public Contract mine() { for (Contract c : contracts) if (c.state.open() && c.who == city.me) return c; return null; }
    private String left(Contract c) { double h = (c.due > 0 ? c.due - g.state.minutes : c.offerTill - g.state.minutes) / 60; return h < 1 ? "under an hour" : (int) h + " h"; }
    private String place(Npc n) { var p = n.routine == null || n.routine.postPlace == null ? null : DevCity.placeOrNull(n.routine.postPlace); if (p == null && n.routine != null && n.routine.home != null) p = DevCity.placeOrNull(n.routine.home); return p == null ? "around town" : p.name; }
    private String brief(Contract c) {
        Npc v = g.actor(c.subject) instanceof Npc x ? x : null; Grievance q = grievance(c.grievance);
        return (v == null ? "Somebody" : v.name) + ". They " + deed(q == null ? "" : q.kind) + ". " + (v == null ? "" : "You'll find them at " + place(v) + ". ") + "$" + c.amount + " when they're dead, and not before. You've got three days.";
    }
    /** What there is to say to them about all this, if anything. */
    public void talk(Dialog d, Npc n) {
        var s = city.services;
        for (Contract c : contracts) {
            if (!c.state.open()) continue;
            if (c.by == n.id && c.state == State.REQUESTED && c.offered == city.me) d.choice("The job", () -> { Dialog b = new Dialog(n.name, brief(c)); b.npc = n.id;
                b.closeChoice("Accept", () -> { String why = accept(c, city.me); if (why != null) city.notices.critical(why); else { g.ai.say(n, "Good. We never spoke."); city.notices.post("Contract accepted"); } });
                b.closeChoice("Decline", () -> { end(c, State.CANCELLED, "you said no"); g.ai.say(n, "Then you didn't hear it from me."); }); s.show(b); });
            else if (c.by == n.id && c.who == city.me) d.choice("Call it off", () -> { end(c, State.CANCELLED, "you backed out"); s.say(n.name, "Fine. I keep my money, you keep your mouth shut."); });
            else if (c.by == n.id && c.subject == city.me && c.known) { long cost = c.amount; d.choice("Settle it ($" + cost + ")", () -> s.result(settle(c), "It's settled")); }
        }
        for (Grievance q : grievances) if (q.holder == city.me && q.standing == Standing.OPEN) { Roles.Org o = city.roles.org(city.me); if (o != null && o.template.syndicate() && o.members.contains(n.id) && city.roles.record(n.id, o.template) != null && city.roles.record(n.id, o.template).rank > city.roles.record(city.me, o.template).rank) { d.choice("Report grievance", () -> { for (Grievance x : List.copyOf(grievances)) if (x.holder == city.me && x.standing == Standing.OPEN) tell(x, o, n.id); s.say(n.name, "I'll take it up the chain. Leave it with me."); }); break; } }
        if (!asked(city.me) && wouldDo(n, "") && grievances.stream().anyMatch(q -> q.holder == city.me && worthIt(q, false))) d.choice("Request contract", () -> ask(n));
    }
    /** Pays for what was done. They take it or they don't, but the money's real either way. */
    public String settle(Contract c) {
        String from = purse(city.me, c.amount); if (from == null) return "You can't cover it.";
        if (c.engaged()) return "Bit late for that.";
        String to = c.org.isEmpty() ? Money.checking(c.by) : city.roles.orgs.get(c.org).treasury;
        if (!city.ledger.transfer(from, to, c.amount, "made it right", city.ledger.newEvent())) return city.ledger.lastRefusal;
        Grievance q = grievance(c.grievance); end(c, State.CANCELLED, "you paid for it"); if (q != null) q.standing = Standing.RESTITUTION; city.relations.nudge(c.by, city.me, .1f, "made it right"); return null;
    }
    private void ask(Npc n) {
        Dialog d = new Dialog(n.name, "Who?"); d.npc = n.id; var s = city.services;
        for (Grievance q : grievances) { if (q.holder != city.me || !worthIt(q, false)) continue; String why = offLimits(q.subject);
            d.choice(g.nameOf(q.subject), () -> { if (why != null) { s.say(n.name, why); return; } Dialog m = new Dialog(n.name, "And what's it worth?"); m.npc = n.id; for (long t : TIERS) if (funds(city.me) >= t) m.closeChoice("$" + t, () -> g.ai.say(n, commission(q, n, t))); m.closeChoice("Forget it", () -> { }); if (m.choices.size() == 1) s.say(n.name, "Come back when you've got $500."); else s.show(m); }); }
        d.closeChoice("Never mind", () -> { }); s.show(d);
    }
    /** What they say to it. */
    public String commission(Grievance q, Npc n, long amount) {
        if (!wouldDo(n, "") || city.relations.of(n.id, city.me) < -.2f) return "I don't know what you think I am.";
        if (city.relations.of(n.id, q.subject) >= .2f || fellow(n.id, q.subject)) return "Them? No. Get away from me.";
        double nerve = .35 + amount / 5000.0 * .4 + city.relations.of(n.id, city.me) * .5 + (records.containsKey(n.id) ? .15 : 0);
        if (g.roll(q.id * 101 + (long) Math.floor(g.state.minutes / 1440), n.id) > nerve) return "Not for that money.";
        Contract c = request(q, "", city.me, amount); if (c == null) return "Not now.";
        String why = accept(c, n.id); return why == null ? "Three days. Then you never knew me." : why;
    }
    /** The phone and the journal, same words in both. */
    public void opportunities(Dialog d, Runnable again) {
        d.choice("Contract work: " + (available ? "On" : "Off"), () -> { available = !available; if (!available) for (Contract c : List.copyOf(contracts)) if (c.state == State.REQUESTED && c.offered == city.me) { c.offered = 0; if (c.intro) end(c, State.CANCELLED, "you said no"); } else { } update(); again.run(); });
        for (Contract c : contracts) if (c.state == State.REQUESTED && c.offered == city.me) d.choice("Contract - see " + g.nameOf(c.by) + ", " + (g.actor(c.by) instanceof Npc n ? place(n) : "around town") + ". $" + c.amount + ", " + left(c), again);
    }
    public void missions(Dialog d, Runnable again) {
        for (Contract c : contracts) {
            if (c.state.open() && c.who == city.me) d.choice("Contract: " + g.nameOf(c.subject) + ". $" + c.amount + ", " + left(c), () -> { Dialog b = new Dialog("Contract", brief(c)); b.choice("Withdraw", () -> { end(c, State.CANCELLED, "you backed out"); again.run(); }); b.choice("Back", again); city.services.show(b); });
            else if (c.state.open() && c.by == city.me && c.who != 0) d.choice("Paid for: " + g.nameOf(c.subject) + ". " + left(c), () -> { Dialog b = new Dialog("Contract", g.nameOf(c.who) + " has it. $" + c.amount + " put aside."); b.choice("Withdraw", () -> { if (!c.engaged()) end(c, State.CANCELLED, "called off"); else city.notices.critical("Too late."); again.run(); }); b.choice("Back", again); city.services.show(b); });
            else if (c.state.open() && c.subject == city.me && c.known) d.choice("Threat: " + g.nameOf(c.by) + " paid someone. " + left(c), again);
        }
        for (Grievance q : grievances) if (q.holder == city.me && q.standing.live() && q.severity >= 3) d.choice("Grievance: " + (q.subject == 0 ? "someone masked" : g.nameOf(q.subject)), again);
        int k = 0; for (int i = contracts.size() - 1; i >= 0 && k < 3; i--) { Contract c = contracts.get(i); if (!c.state.open() && (c.who == city.me || c.by == city.me)) { k++; d.choice("Closed: " + g.nameOf(c.subject) + ", " + c.outcome, again); } }
    }
    /** For whoever gets to decide. */
    public void duty(Dialog d, Runnable again) {
        Roles.Org o = city.roles.org(city.me); if (o == null || !o.template.syndicate()) return; var m = city.roles.record(city.me, o.template); if (m == null || m.rank < 2) return;
        for (Grievance q : grievances) {
            if (!q.org.equals(o.id) || q.standing != Standing.REPORTED) continue; String who = q.subject == 0 ? "unknown" : g.nameOf(q.subject);
            d.choice("Grievance: " + who, () -> { Dialog b = new Dialog("Review grievance", g.nameOf(q.holder) + " says " + who + " " + deed(q.kind).replace("us", "them").replace("ours", "theirs") + "."); b.choice("Dismiss", () -> { q.standing = Standing.DISMISSED; again.run(); }); b.choice("Warn", () -> { q.standing = Standing.WARNED; again.run(); }); if (m.rank >= 3) b.choice("Sanction", () -> { city.services.result(sanction(q, o, city.me), "Sanctioned"); again.run(); }); b.choice("Back", again); city.services.show(b); });
        }
    }

    // ------------------------------------------------------------------ saves
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>(); m.put("next", next); m.put("hour", hour == Long.MIN_VALUE ? -1 : hour); m.put("available", available); m.put("log", new ArrayList<>(log)); m.put("moved", new LinkedHashMap<>(moved));
        List<Object> a = new ArrayList<>(), b = new ArrayList<>();
        for (Grievance q : grievances) { Map<String, Object> x = new LinkedHashMap<>(); x.put("id", q.id); x.put("root", q.root); x.put("holder", q.holder); x.put("subject", q.subject); x.put("kind", q.kind); x.put("severity", q.severity); x.put("minutes", q.minutes); x.put("sure", q.sure); x.put("standing", q.standing.name()); x.put("org", q.org); x.put("note", q.note); x.put("told", q.told); x.put("times", q.times); a.add(x); }
        for (Contract c : contracts) { Map<String, Object> x = new LinkedHashMap<>(); x.put("id", c.id); x.put("org", c.org); x.put("by", c.by); x.put("subject", c.subject); x.put("grievance", c.grievance); x.put("amount", c.amount); x.put("made", c.made); x.put("state", c.state.name()); x.put("who", c.who); x.put("offered", c.offered); x.put("due", c.due); x.put("offerTill", c.offerTill); x.put("from", c.from); x.put("outcome", c.outcome); x.put("intro", c.intro); x.put("downed", c.downed); x.put("known", c.known); x.put("tried", c.tried); b.add(x); }
        m.put("grievances", a); m.put("contracts", b);
        Map<String, Object> r = new LinkedHashMap<>(); records.forEach((k, v) -> r.put(String.valueOf(k), List.of(v.taken, v.done, v.quit, v.off))); m.put("records", r);
        Map<String, Object> cd = new LinkedHashMap<>(); cooling.forEach((k, v) -> cd.put(String.valueOf(k), v)); m.put("cooling", cd);
        return m;
    }
    private static long l(Map<String, Object> m, String k) { return m.get(k) instanceof Number n ? n.longValue() : 0; }
    private static double f(Map<String, Object> m, String k) { return m.get(k) instanceof Number n ? n.doubleValue() : 0; }
    private static String s(Map<String, Object> m, String k) { return m.get(k) instanceof String x ? x : ""; }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        grievances.clear(); contracts.clear(); records.clear(); cooling.clear(); log.clear(); moved.clear(); thinkAt = 0;
        next = Math.max(1, l(m, "next")); hour = m.containsKey("hour") && l(m, "hour") >= 0 ? l(m, "hour") : Long.MIN_VALUE; available = Boolean.TRUE.equals(m.get("available"));
        for (Object o : (List<Object>) m.getOrDefault("log", List.of())) log.add(String.valueOf(o));
        ((Map<String, Object>) m.getOrDefault("moved", Map.of())).forEach((k, v) -> moved.put(k, ((Number) v).longValue()));
        for (Object o : (List<Object>) m.getOrDefault("grievances", List.of())) { var x = (Map<String, Object>) o; Grievance q = new Grievance(l(x, "id"), l(x, "root"), l(x, "holder"), l(x, "subject"), s(x, "kind"), (int) l(x, "severity"), f(x, "minutes"), (float) f(x, "sure")); q.standing = Standing.valueOf(s(x, "standing")); q.org = s(x, "org"); q.note = s(x, "note"); q.told = l(x, "told"); q.times = (int) l(x, "times"); grievances.add(q); }
        for (Object o : (List<Object>) m.getOrDefault("contracts", List.of())) { var x = (Map<String, Object>) o; Contract c = new Contract(l(x, "id"), s(x, "org"), l(x, "by"), l(x, "subject"), l(x, "grievance"), l(x, "amount"), f(x, "made")); c.state = State.valueOf(s(x, "state")); c.who = l(x, "who"); c.offered = l(x, "offered"); c.due = f(x, "due"); c.offerTill = f(x, "offerTill"); c.from = s(x, "from"); c.outcome = s(x, "outcome"); c.intro = Boolean.TRUE.equals(x.get("intro")); c.downed = Boolean.TRUE.equals(x.get("downed")); c.known = Boolean.TRUE.equals(x.get("known")); c.tried = Boolean.TRUE.equals(x.get("tried")); contracts.add(c); }
        ((Map<String, Object>) m.getOrDefault("records", Map.of())).forEach((k, v) -> { var z = (List<Object>) v; Record r = new Record(); r.taken = ((Number) z.get(0)).intValue(); r.done = ((Number) z.get(1)).intValue(); r.quit = ((Number) z.get(2)).intValue(); r.off = ((Number) z.get(3)).intValue(); records.put(Long.parseLong(k), r); });
        ((Map<String, Object>) m.getOrDefault("cooling", Map.of())).forEach((k, v) -> cooling.put(Long.parseLong(k), ((Number) v).doubleValue()));
    }
}
