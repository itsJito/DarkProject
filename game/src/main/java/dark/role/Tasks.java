package dark.role;

import dark.City;
import dark.Data;
import dark.ai.Residents;
import dark.econ.Money;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.Items;

/**
 * One task framework for every path: an errand, a shift, a medical call, a patrol, a delivery, a crew
 * assignment and a collection are all a list of steps carried out in the world - go to a place, work at a spot for a
 * while, serve at a counter, hand a parcel to someone, drop a box, treat a downed resident, collect a payment. Entry
 * tasks lead to an offer; duties are paid on completion from the real payer's account into the declared route, and
 * count toward promotion. Payment that the payer cannot cover is owed, never invented.
 */
public final class Tasks {
    public record Step(String kind, String at, String to, String item, int seconds, long amount, String label, String say) {}
    public record Def(String id, Roles.Role role, String title, String giver, String payer, Money.Route route, long payMin, long payMax, boolean duty, boolean entry, int milestone, List<Step> steps) {}

    /** The task under way. */
    public static final class Active {
        public final Def def; public int step; public float timer; public long pay; public long collected; public double started; public final long event;
        public long target;
        /** Whether the work began under the Union wage agreement (the eligibility snapshot of its first segment). */
        public boolean union;
        Active(Def def, long event) { this.def = def; this.event = event; }
        public Step current() { return step < def.steps().size() ? def.steps().get(step) : null; }
    }
    /** A helper's delivery under way. */
    public static final class HelperJob { public final long helper, target; public double since; HelperJob(long helper, long target, double since) { this.helper = helper; this.target = target; this.since = since; } }

    private final Rpg g;
    private final City city;
    public final Map<String, Def> defs = new LinkedHashMap<>();
    public Active active;
    public HelperJob helperJob;
    public final List<String> done = new ArrayList<>();
    public long completed, paidOut, owed;
    /** The last payment's base and gross (the Union's 5% shows as the difference). */
    public long lastBase, lastGross, lastTax, lastNet;

    public Tasks(Rpg g, City city) {
        this.g = g; this.city = city;
        Map<String, Object> all = Data.obj("tasks");
        for (var e : all.entrySet()) {
            @SuppressWarnings("unchecked") Map<String, Object> d = (Map<String, Object>) e.getValue();
            List<Step> steps = new ArrayList<>();
            for (Map<String, Object> s : Data.list(d, "steps"))
                steps.add(new Step(Data.str(s, "do", "go"), Data.str(s, "at", null), Data.str(s, "to", null), Data.str(s, "item", null), (int) Data.lng(s, "seconds", 0), Data.lng(s, "amount", 0), Data.str(s, "label", ""), Data.str(s, "say", null)));
            List<Object> pay = Data.raw(d, "pay");
            defs.put(e.getKey(), new Def(e.getKey(), Roles.Role.valueOf(Data.str(d, "role", "CIVILIAN")), Data.str(d, "title", e.getKey()), Data.str(d, "giver", ""), Data.str(d, "payer", ""),
                    Money.Route.valueOf(Data.str(d, "route", "POCKET")), pay.isEmpty() ? 0 : ((Number) pay.get(0)).longValue(), pay.isEmpty() ? 0 : ((Number) pay.get(1)).longValue(),
                    Data.bool(d, "duty", false), Data.bool(d, "entry", false), (int) Data.lng(d, "milestone", 0), steps));
        }
    }
    public void init() { }

    /** The duties a role offers (its repeating paid tasks). */
    public List<Def> duties(Roles.Role r) { List<Def> l = new ArrayList<>(); for (Def d : defs.values()) if (d.role() == r && (d.duty() || r == Roles.Role.CIVILIAN && !d.entry())) l.add(d); return l; }
    public Def entryFor(Roles.Offer o) { return defs.get(o.entry()); }

    /** Takes up a task from its giver (validated: role, nothing else under way, not in custody). */
    public String start(String id) {
        Def d = defs.get(id);
        if (d == null) return "No such task.";
        if (active != null) return "Finish \"" + active.def.title() + "\" first (or abandon it in your phone).";
        if (g.law.inCustody(g.player)) return "Not from custody.";
        if (!d.entry() && d.role() != Roles.Role.CIVILIAN && !city.roles.has(city.me, d.role())) return "That's work for " + d.role().title() + ".";
        if (d.milestone() > 0 && !id.equals(city.roles.milestoneFor(city.me, d.role()))) return "That promotion mission isn't open to you at your rank.";
        if (d.role() == Roles.Role.CIVILIAN && d.payer().equals("giver") && city.money.pocketOf(Residents.id(d.giver())) < d.payMin()) return g.nameOf(Residents.id(d.giver())) + " can't afford to pay for help right now.";
        if (id.equals("aid_call") && city.recovery.callTarget() == null) return "There are no calls right now.";
        if (d.payMax() > 0 && d.route() == Money.Route.CHECKING && !city.money.checkingOpen(city.me)) return "That pays into Checking. Open an account with the teller at the bank first.";
        long ev = g.state.newRequestId();
        active = new Active(d, ev);
        active.started = g.state.minutes;
        active.union = city.roles.unionWage(city.me);
        active.pay = d.payMin() + Math.round((d.payMax() - d.payMin()) * g.roll(ev, 77));
        for (Step s : d.steps()) if (s.item() != null && (s.kind().equals("deliver") || s.kind().equals("carry"))) { ItemDef it = Items.find(s.item()); if (it != null) g.give(g.player, it, 1); }
        if (id.equals("aid_call")) { Npc t = city.recovery.callTarget(); active.target = t == null ? 0 : t.id; }
        g.state.commit("TaskStarted", city.me, 0, DevCity.CITY, ev, d.title());
        city.notices.post("New task: " + d.title() + (d.payMax() > 0 ? ", $" + d.payMin() + "-" + d.payMax() : ""));
        return null;
    }
    /** Gives up the task under way (no pay; what it handed over is taken back). */
    public void abandon() {
        if (active == null) return;
        for (Step s : active.def.steps()) if (s.item() != null) { ItemDef it = Items.find(s.item()); if (it != null && g.player.count(it) > 0) { int n = g.player.count(it); g.player.takeItems(it, n); g.state.burn(it, n); } }
        g.state.commit("TaskAbandoned", city.me, 0, DevCity.CITY, active.event, active.def.title());
        city.notices.post("Dropped: " + active.def.title());
        active = null;
    }
    public void cancelFor(long who, Roles.Role r) { if (who == city.me && active != null && active.def.role() == r) abandon(); }

    /** Whether the player is serving at this store's counter now (a shift's serve step, in place). */
    public boolean playerServing(String store) {
        if (active == null || active.current() == null) return false;
        Step s = active.current();
        if (!s.kind().equals("serve") || s.at() == null || !s.at().startsWith(store + ":")) return false;
        return near(s.at(), 2.2f);
    }
    public boolean working() { return active != null && active.def.duty(); }
    /** Where the current step leads (for the HUD's tracked assignment and the minimap), or null. */
    public float[] waypoint() {
        if (active == null || active.current() == null) return null;
        Step s = active.current();
        if (s.at() != null) return point(s.at());
        if (s.to() != null && g.actor(Residents.id(s.to())) instanceof Npc n) return new float[]{n.x, n.y, n.z};
        if (s.kind().equals("treat") && g.actor(active.target) instanceof Npc n) return new float[]{n.x, n.y, n.z};
        return null;
    }
    public String label() { return active == null || active.current() == null ? null : active.current().label(); }

    float[] point(String at) { String[] p = at.split(":"); return DevCity.place(p[0]).point(p[1]); }
    boolean near(String at, float r) {
        float[] p = point(at);
        return Math.hypot(g.player.x - p[0], g.player.z - p[2]) < r && Math.abs(g.player.y - p[1]) < 2.2f;
    }

    public void update(float dt) {
        helperUpdate();
        if (active == null || !g.player.alive) return;
        Step s = active.current();
        if (s == null) { complete(); return; }
        boolean advance = false;
        switch (s.kind()) {
            case "go" -> advance = near(s.at(), 1.8f);
            case "use", "serve" -> {
                if (near(s.at(), s.kind().equals("serve") ? 2.2f : 1.8f)) active.timer += dt; else active.timer = Math.max(0, active.timer - dt * 0.5f);
                advance = active.timer >= s.seconds();
                if (advance && active.def.id().equals("aid_call") && s.at().startsWith("hospital:supply")) {
                    // the kit comes out of the clinic's real stock
                    var clinic = city.stores.get("clinic");
                    if (clinic == null || !city.stores.take(clinic, "trauma_kit", 1)) { city.notices.critical("No trauma kits"); abandon(); return; }
                    g.give(g.player, CityItems.TRAUMA_KIT, 1);
                }
            }
            case "deliver" -> {
                ItemDef it = Items.find(s.item());
                Npc to = g.actor(Residents.id(s.to())) instanceof Npc n ? n : null;
                if (to != null && to.alive && to.distTo(g.player) < 2.6f && it != null && g.player.has(it, 1)) {
                    g.player.takeItems(it, 1); g.state.burn(it, 1);
                    g.ai.say(to, "Oh, thanks for bringing this.");
                    city.relations.nudge(to.id, city.me, 0.05f, "a delivery");
                    advance = true;
                }
            }
            // walk up to somebody and have it out with them. They've got to be on their feet and not busy getting shot at
            case "meet" -> {
                if (g.actor(Residents.id(s.to())) instanceof Npc to && to.alive && to.distTo(g.player) < 2.6f && to.fightTarget == 0 && !g.law.inCustody(to)) {
                    if (s.say() != null) g.ai.say(to, s.say());
                    advance = true;
                }
            }
            case "carry" -> {
                ItemDef it = Items.find(s.item());
                if (near(s.at(), 1.8f) && it != null && g.player.has(it, 1)) { g.player.takeItems(it, 1); g.state.burn(it, 1); advance = true; }
            }
            case "treat" -> {
                Npc t = g.actor(active.target) instanceof Npc n ? n : null;
                if (t == null || !city.recovery.isDowned(t)) { city.notices.post("Patient's fine now"); active.step++; active.timer = 0; return; }
                if (t.distTo(g.player) < 2.2f && g.player.has(CityItems.TRAUMA_KIT, 1)) {
                    active.timer += dt;
                    if (active.timer > 3) { g.player.takeItems(CityItems.TRAUMA_KIT, 1); g.state.burn(CityItems.TRAUMA_KIT, 1); city.recovery.treat(t, g.player); advance = true; }
                }
            }
            case "collect" -> {
                if (near(s.at(), 2.0f)) { active.collected += s.amount(); advance = true; city.notices.post("Collected $" + s.amount() + ": take it to the office"); }
            }
            default -> advance = true;
        }
        if (advance) {
            active.step++; active.timer = 0;
            Step next = active.current();
            if (next == null) complete();
            else city.notices.post(next.label(), "checkpoint");
        }
    }

    void complete() {
        Active a = active;
        active = null;
        Def d = a.def;
        completed++; if (d.role().legitimateWork()) city.profile.worked(); if (d.role().syndicate()) city.factionOps.helped(Turf.org(d.role()), g.player.x, g.player.z);
        done.add(g.state.clockText() + " " + d.title());
        g.state.commit("TaskCompleted", city.me, 0, DevCity.CITY, a.event, d.title());
        // a collection's money reaches the treasury from its outside contracts before anyone is paid from it
        if (a.collected > 0) {
            var org = city.roles.org(city.me, d.role());
            String treasury = org != null ? org.treasury : "org:mafia";
            city.ledger.transfer("ext:contracts", treasury, a.collected, "collections (contract payments)", city.ledger.newEvent());
        }
        if (d.entry()) {
            for (Roles.Offer o : city.roles.offers.values()) if (o.entry().equals(d.id()) && city.roles.stage(city.me, o.id()) != null) city.roles.entryDone(city.me, o.id());
            if (d.payMax() > 0) pay(d, a);
            else city.notices.post("Done: " + d.title(), "checkpoint");
            return;
        }
        pay(d, a);
        if (d.duty()) city.roles.dutyDone(city.me, d.role());
        if (d.milestone() > 0) city.roles.milestoneDone(city.me, d.role(), d.milestone());
    }

    void pay(Def d, Active a) {
        String payer = d.payer().equals("giver") ? Money.pocket(Residents.id(d.giver())) : d.payer();
        if (!city.ledger.has(payer) || a.pay <= 0) return;
        // legitimate work earns an active Union member 5% more gross, funded by the payer like the rest of
        // the wage; the Family's assignments and illicit contracts never do
        long gross = d.role().legitimateWork() ? city.roles.unionGross(city.me, a.pay, a.started, a.union) : a.pay;
        lastBase = a.pay; lastGross = gross; lastTax = 0; lastNet = gross;
        if (gross > a.pay) g.state.commit("UnionWageAdjustment", city.me, 0, DevCity.CITY, a.event, d.title() + ": $" + a.pay + " base, $" + gross + " gross");
        if (d.role().legitimateWork()) {
            // legitimate pay is a wage: 6% income tax withheld from the gross the payer funds; what the payer
            // cannot fund stays owed as a gross wage claim, taxed only when it is settled
            var w = city.money.wage(payer, city.me, a.pay, gross, d.route(), d.title() + (gross > a.pay ? " (Union rate)" : ""), city.ledger.newEvent());
            lastTax = w.tax(); lastNet = w.net();
            paidOut += w.settled(); owed += w.unpaid();
            g.state.commit("WageCalculated", city.me, 0, DevCity.CITY, a.event, d.title() + ": $" + a.pay + " base, $" + gross + " gross, $" + w.tax() + " tax, $" + w.net() + " net");
            return;
        }
        long have = city.ledger.balance(payer);
        long pay = Math.min(gross, have);
        if (pay > 0) {
            var out = city.money.pay(payer, city.me, pay, d.route(), d.title() + (gross > a.pay ? " (Union rate)" : ""), city.ledger.newEvent(), true);
            if (out.ok()) paidOut += out.moved();
        }
        if (pay < gross) {
            owed += gross - pay;
            city.money.claims.add(new Money.Claim(city.me, payer, gross - pay, d.route(), "unpaid: " + d.title(), city.ledger.newEvent()));
            city.notices.critical("Underpaid: $" + (gross - pay) + " still owed");
        }
    }

    // ------------------------------------------------------------------ the crew helper's deliveries
    public void helperDelivery(Npc h, long target) { helperJob = new HelperJob(h.id, target, g.time); h.nextThink = 0; }
    public boolean helping(Npc n) { return helperJob != null && helperJob.helper == n.id; }
    void helperUpdate() {
        if (helperJob == null) return;
        if (!(g.actor(helperJob.helper) instanceof Npc h) || !h.alive || !(g.actor(helperJob.target) instanceof Npc t) || !t.alive) { helperJob = null; return; }
        if (g.ai.brain().travel(h, t.x, t.y, t.z, false, 2.0f)) {
            g.ai.say(h, "Delivered, like you asked.");
            g.state.commit("HelperDelivered", h.id, t.id, DevCity.CITY, 0, h.name + " delivered to " + t.name);
            city.notices.post("Delivered: " + h.name + " to " + t.name);
            helperJob = null;
        }
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        if (active != null) m.put("active", List.of(active.def.id(), active.step, (double) active.timer, active.pay, active.collected, active.started, active.event, active.target, active.union));
        m.put("done", new ArrayList<>(done));
        m.put("stats", List.of(completed, paidOut, owed));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        active = null;
        if (m.get("active") instanceof List<?> l && defs.containsKey((String) l.get(0))) {
            active = new Active(defs.get((String) l.get(0)), ((Number) l.get(6)).longValue());
            active.step = ((Number) l.get(1)).intValue(); active.timer = ((Number) l.get(2)).floatValue(); active.pay = ((Number) l.get(3)).longValue();
            active.collected = ((Number) l.get(4)).longValue(); active.started = ((Number) l.get(5)).doubleValue(); active.target = ((Number) l.get(7)).longValue();
            active.union = l.size() > 8 && Boolean.TRUE.equals(l.get(8));
        }
        done.clear(); for (Object o : (List<Object>) m.getOrDefault("done", List.of())) done.add(String.valueOf(o));
        List<Object> st = (List<Object>) m.getOrDefault("stats", List.of(0, 0, 0));
        completed = ((Number) st.get(0)).longValue(); paidOut = ((Number) st.get(1)).longValue(); owed = ((Number) st.get(2)).longValue();
    }
}
