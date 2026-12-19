package dark.law;

import dark.City;
import dark.Data;
import dark.ai.Residents;
import dark.econ.Money;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.interact.Result;
import rpg.ui.Dialog;

/**
 * DevCity's law on the inherited witness-and-report machinery: police are not omniscient - an offence becomes a
 * case only when a witness reports it (or an officer sees it); a case records the suspect, the charges, the evidence and
 * its status. Minor offences carry a fine (paid through the ledger to the police); qualifying offences carry custody. A
 * formal arrest takes all Pocket Cash and a small Checking fee once, secures possessions and books a sentence that runs
 * only in active play. Jail is a place: a cell, a common area with meals and a bunk, a guard - and a maintenance hatch
 * that can be worked loose (a choice with a failure state). Escaping keeps the unserved time and opens an escape case;
 * recapture restores it. Release hands back what was secured; lost cash is never refunded and records persist.
 */
public final class CityLaw {
    public enum State { FREE, INCARCERATED, FUGITIVE }

    /** One case: who, the charges and the evidence, what it comes to, where it stands. */
    public static final class Case {
        public final long id, suspect; public final double opened;
        public final List<String> charges = new ArrayList<>();
        public final Set<Long> witnesses = new LinkedHashSet<>();
        public String grounds, status = "OPEN";
        public long fine; public int custody;
        Case(long id, long suspect, double opened) { this.id = id; this.suspect = suspect; this.opened = opened; }
        public boolean open() { return status.equals("OPEN"); }
    }
    /** An offence: its fine, its custody minutes, and the initial authorized response tier. */
    public record Offence(String kind, long fine, int custody, String label, int tier) {}

    private final Rpg g;
    final City city;
    /** The cell doors' daily routine (open by day, locked at lights-out). */
    public final CellBlock block;
    public final Map<String, Offence> table = new LinkedHashMap<>();
    public final int sentenceCap, minimumSentence, prisonCap, laborCredit, jailClock;
    private final Map<Integer, Integer> prisonTiers = new LinkedHashMap<>();
    /** Where custody is served: "jail" (County Jail: the DevCity station's cells) or "prison" (the State Prison). */
    public String facility = "jail";
    /** Prison workshop sessions completed, and each session's reward id credited once (never again after a reload). */
    public int laborSessions;
    private final Set<Long> laborRewards = new LinkedHashSet<>();
    /** Sentence seconds credited by labour (kept apart from served time). */
    public double credited;
    public final List<Case> cases = new ArrayList<>();
    public State state = State.FREE;
    /** The sentence left, in seconds of active play (never the wall clock), and the cell held. */
    public double sentenceLeft;
    public int cell = 1;
    public long arrests, finesPaid, escapes, failedEscapes, recaptures, releases, misconduct;
    /** Each formal arrest event processed once (a reload or a repeat cannot take the cash twice). */
    private final Set<Long> processedArrests = new LinkedHashSet<>();
    /** The escape attempt under way at the hatch: when it began and how far it has got. */
    public double hatchWork = -1;
    float hatchSeen;
    public final List<String> record = new ArrayList<>();
    private double nextMeal;
    private long caseSeq = 1;

    public CityLaw(Rpg g, City city) {
        this.g = g; this.city = city;
        this.block = new CellBlock(g, this);
        Map<String, Object> law = Data.obj("law");
        Map<String, Object> off = Data.obj(law, "offences");
        for (var e : off.entrySet()) {
            @SuppressWarnings("unchecked") Map<String, Object> d = (Map<String, Object>) e.getValue();
            long cu = Data.lng(d, "custody", 0);
            table.put(e.getKey(), new Offence(e.getKey(), Data.lng(d, "fine", 0), (int) cu, Data.str(d, "label", e.getKey().toLowerCase()), (int) Data.lng(d, "tier", cu > 0 ? 2 : 1)));
        }
        sentenceCap = (int) Data.lng(law, "sentenceCap", 10); minimumSentence = (int) Data.lng(law, "minimumSentence", 3);
        prisonCap = (int) Data.lng(law, "prisonCap", 20); laborCredit = (int) Data.lng(law, "laborCredit", 120); jailClock = (int) Data.lng(law, "jailClock", 48);
        Data.obj(law, "prisonTiers").forEach((k, v) -> prisonTiers.put(Integer.parseInt(k), ((Number) v).intValue()));
        g.cfg.pursuitBounty = 999;   // a fine is a "petty" matter: the stop asks for payment; custody offences are pursued
    }
    public void init() { }

    /** The prison sentence an incident of this tier begins at (6.4: tier 4/5/6 -> 10/15/20 minutes). */
    public int prisonMinutes(int tier) { return prisonTiers.getOrDefault(Math.min(6, tier), 10 + (tier - 4) * 5); }
    public boolean inPrison() { return facility.equals("prison") && (state == State.INCARCERATED || state == State.FUGITIVE); }
    public dark.world.DevCity.Place facilityPlace() { return DevCity.place(facility.equals("prison") ? "prison" : "police"); }
    public Offence offence(String kind) { return table.getOrDefault(kind, new Offence(kind, 50, 0, kind.toLowerCase(), 1)); }
    /** The inherited law's charge for a kind of offence: the fine, or a severity above the fine range for custody. */
    public int charge(String kind) { Offence o = offence(kind); return o.custody > 0 ? 1000 * o.custody : (int) Math.max(1, o.fine); }

    // ------------------------------------------------------------------ cases
    public Case openCase(long suspect) { for (Case c : cases) if (c.suspect == suspect && c.open()) return c; Case c = new Case(caseSeq++, suspect, g.state.minutes); cases.add(c); return c; }
    public List<Case> casesAgainst(long who) { List<Case> l = new ArrayList<>(); for (Case c : cases) if (c.suspect == who && c.open()) l.add(c); return l; }
    /** Whether a resident has an open case or a conviction in the last three days (a police application looks). */
    public boolean hasRecord(long who) {
        for (Case c : cases) if (c.suspect == who && (c.open() || (c.status.equals("CUSTODY") || c.status.equals("FINED") || c.status.equals("OWED")) && g.state.minutes - c.opened < 3 * 1440)) return true;
        return false;
    }
    /** A witness's report reached an officer (Law.report): the case opens or grows, on that witness's word. */
    public void reported(Npc witness, Memory m, Npc lawman, long event) {
        // the report reaches the enforcement record: its source (the original eyewitness, so retold copies of one
        // account never count twice), what they saw of the clothes, how sure they were
        long source = m.witness != 0 ? m.witness : witness.id;
        boolean own = witness == lawman && source == lawman.id;
        String attire = m.evidence == null ? null : m.evidence.key.get(rpg.law.Evidence.Kind.ATTIRE);
        if (city.enforcement.incidents.get(m.eventId) == null && m.subject != 0) city.enforcement.incident(m.eventId, m.kind, g.actor(m.subject), witness.x, witness.z);
        var at = new java.util.LinkedHashMap<>(Enforcement.describe(m));
        if (attire != null) at.put("clothing", attire);
        city.enforcement.reportWith(m.eventId, (own ? "officer:" : "witness:") + source, m.subject, at, Math.max(0.3f, m.confidence), own ? 1f : 0.8f);
        if (m.subject == 0) return;
        Case c = openCase(m.subject);
        Offence o = offence(m.kind);
        boolean drug=m.kind.equals("DEALING") || m.kind.equals("POSSESSION");
        c.charges.add(o.label);
        c.witnesses.add(witness.id);
        c.grounds = witness == lawman ? "observed by " + lawman.name : "reported by " + witness.name + " to " + lawman.name;
        c.fine += drug ? Math.max(0,m.value) : o.fine; c.custody = Math.min(sentenceCap, c.custody + o.custody);
        g.state.commit("CaseOpened", lawman.id, m.subject, DevCity.CITY, event, "case " + c.id + ": " + o.label + " (" + c.grounds + ")");
        if (m.subject == city.me) {
            record.add(g.state.clockText() + " case " + c.id + ": " + o.label + " - " + c.grounds);
            city.notices.critical((witness == lawman ? "Seen by police: " : "Reported: ") + o.label + (c.custody > 0 ? "" : " - $" + c.fine + " fine")); city.wantedCue();
        }
    }
    /** The police alert the player can know about: none, a known case, an active pursuit, custody or fugitive. */
    public String alert() {
        if (state == State.INCARCERATED) return "In custody";
        if (state == State.FUGITIVE) return "Fugitive";
        boolean pursued = false;
        for (Npc n : g.npcs) if (n.alive && n.fightTarget == city.me && (n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN)) pursued = true;
        if (pursued) return "Police pursuit";
        List<Case> mine = casesAgainst(city.me);
        if (mine.isEmpty()) return city.enforcement.bounty(city.me) > 0 ? "Fine owed" : null;
        boolean custody = false; for (Case c : mine) if (c.custody > 0) custody = true;
        return custody ? "Wanted" : "Fine owed";
    }

    // ------------------------------------------------------------------ the stop
    /** The officer's stop, DevCity's way: the grounds read out, then the fine to pay or the arrest the case supports. */
    public Dialog stop(Npc guard, Actor p, String charges, boolean petty) {
        Case c = openCase(p.id);
        long fine = Math.max(c.fine, 0);
        String text = charges + (petty ? "That's a $" + fine + " fine. Pay it and we're done." : "You're under arrest for " + String.join(", ", c.charges) + ". Come quietly.");
        Dialog d = new Dialog(guard.name, text);
        d.npc = guard.id; d.standoff = true;
        if (petty) {
            Money.Route r = city.money.routeFor(fine);
            d.choice("Pay the $" + fine + " fine (" + (r == Money.Route.POCKET ? "cash" : "Checking") + ").", () -> { Result res = payFine(p, guard, g.state.newRequestId()); if (res.rejected()) { city.notices.critical(res.reason()); } });
            d.choice("You have the wrong person. (lie; risk arrest)", () -> g.law.denyCharge(p, guard, g.state.newRequestId()));
            boolean owes = city.enforcement.refusedFine(p.id);
            d.closeChoice(owes ? "I'm not paying. (you already owe one: they will arrest you)" : "I'm not paying. (the fine stays on your record)", () -> g.law.resist(p, guard));
            d.dismissed = () -> { if (guard.alive) g.law.resist(p, guard); };   // walking off is an answer too, smartass
        } else {
            d.choice("I'll come quietly.", () -> { if (p == g.player) city.arrests.player(guard, true); else g.law.arrest(p, DevCity.CITY, guard); });
            d.choice("You have the wrong person. (lie; risk a harder arrest)", () -> g.law.denyCharge(p, guard, g.state.newRequestId()));
            d.closeChoice("Run. (resist arrest)", () -> g.law.resist(p, guard));
        }
        return d;
    }
    /**
     * The player told an officer where to stick the fine. First time: the stars and the heat go, the debt stays. With one
     * already refused and still owed it's a custody offence, seen by the officer it was said to. True when they're let go.
     */
    public boolean refuseFine(Actor p, Npc officer) {
        boolean again = city.enforcement.refusedFine(p.id);
        city.enforcement.refuseFines(p.id);
        for (Case c : casesAgainst(p.id)) if (c.custody == 0) c.status = "OWED";
        if (!again) {
            record.add(g.state.clockText() + " fine refused; $" + city.enforcement.bounty(p.id) + " owed");
            if (p == g.player) city.notices.post("You still owe $" + city.enforcement.bounty(p.id) + ". Refuse another fine before paying and you'll be arrested.");
            return true;
        }
        Offence o = offence("FINE_DEFAULT");
        long id = city.enforcement.newIncidentId("FINE_DEFAULT", p.id);
        city.enforcement.incident(id, "FINE_DEFAULT", p, p.x, p.z);
        city.enforcement.reportWith(id, "officer:" + officer.id, p.id, java.util.Map.of("appearance", Enforcement.appearanceOf(p)), 0.95f, 1f);
        Case c = openCase(p.id);
        c.charges.add(o.label); c.witnesses.add(officer.id); c.custody = Math.min(sentenceCap, c.custody + o.custody);
        c.grounds = "observed by " + officer.name;
        record.add(g.state.clockText() + " case " + c.id + ": " + o.label + " - " + c.grounds);
        return false;
    }
    /**
     * A fine paid through the ledger to the government's collection account (never to the officers or a police
     * revenue budget): the open case's fine settled (remembered wrongdoing stays).
     */
    public Result payFine(Actor a, Npc to, long req) {
        if (a != g.player) return Result.no("Only residents pay fines here.");
        if (g.state.alreadyCommitted(req)) return Result.no("Already paid.");
        Case c = openCase(a.id);
        if (c.custody > 0) return Result.no("This case can't be settled with a fine.");
        long fine = Math.max(1, c.fine);
        var out = city.money.purchase(city.me, dark.econ.Tax.TREASURY, fine, "fine (" + String.join(", ", c.charges) + ")", city.ledger.newEvent());
        if (!out.ok()) return Result.no(out.message());
        c.status = "FINED";
        finesPaid += fine;
        city.money.tax.fine(fine);
        city.enforcement.finesPaid(a.id, fine);
        g.law.settleCase(a, DevCity.CITY);
        record.add(g.state.clockText() + " case " + c.id + " settled: $" + fine + " fine paid");
        g.state.commit(req, "FinePaid", a.id, to.id, DevCity.CITY, 0, "$" + fine + " case " + c.id);
        g.ai.say(to, "That settles it. Stay out of trouble.");
        city.profile.event("FINE_PAID", -2, "paid a fine");
        return Result.ok();
    }

    // ------------------------------------------------------------------ arrest, booking, custody
    /**
     * A formal arrest has taken the player in (Law.arrest, after securing their possessions in escrow): the cash is lost
     * and the fee charged once for this arrest event, owned firearms go to their locker, and the sentence is booked.
     */
    public void booked(Npc by, int bounty, long event, rpg.objects.Container escrow) {
        if (!processedArrests.add(event)) return;
        arrests++;
        long cash = city.money.losePocket(city.me, "formal arrest (cash forfeited)", city.ledger.newEvent());
        long fee = city.money.fee(city.me, dark.econ.Tax.TREASURY, city.money.arrestFee, "arrest fee", city.ledger.newEvent());
        city.money.tax.fine(fee);
        int guns = city.loadout.secureFrom(escrow);
        // (dark.law.Leads) booking takes a profile, and stolen goods in the seized property are read against open thefts
        if (escrow != null) for (int i = 0; i < escrow.contents.size(); i++) city.leads.recovered(city.me, escrow.contents.get(i));
        city.leads.profile(city.me);
        int evidence = Evidence.seize(g, city, escrow);
        boolean recaptured = state == State.FUGITIVE;
        Case c = openCase(city.me);
        // the BookingSnapshot (6.3): the highest peak among the qualifying incidents fixes the destination
        int[] snap = city.enforcement.bookingSnapshot(city.me);
        boolean prison = snap[0] >= 4 || recaptured && facility.equals("prison");
        int minutes = prison ? Math.max(prisonMinutes(4), Math.min(prisonCap, Math.max(snap[1], c.custody))) : Math.max(minimumSentence, Math.min(sentenceCap, Math.max(c.custody, snap[1])));
        // outstanding time is carried separately (never erased by the cap); recapture adds the escape charge
        int newTime = Math.max(offence("ESCAPE").custody, snap[1]);
        double left = recaptured ? sentenceLeft + Math.min(prison ? prisonCap : sentenceCap, newTime) * 60.0 : minutes * 60.0;
        sentenceLeft = left;
        if (recaptured) recaptures++;
        c.status = "CUSTODY";
        state = State.INCARCERATED;
        facility = prison ? "prison" : "jail";
        cell = 1 + (int) (arrests % (prison ? 4 : 3));
        g.law.holdPlayer(DevCity.CITY);
        Custody.placeInCell(g, this, cell);
        block.refresh();
        city.wardrobe.bookPlayer();   // the facility's uniform, worn; the resident's own clothes held in personal custody
        city.roles.suspend(city.me, true, "in custody");
        city.tasks.abandon();
        city.enforcement.booked(city.me);
        String line = "Booked: " + city.formalName() + ", case " + c.id + " (" + String.join(", ", c.charges) + "). Lost $" + cash + " cash; $" + fee + " arrest fee from Checking"
                + (guns > 0 ? "; " + guns + " owned gun(s) sent to your locker" : "") + (evidence > 0 ? "; " + evidence + " item(s) held as evidence" : "")
                + ". " + (prison ? "State Prison (response tier " + snap[0] + ")" : "County Jail") + ": " + (int) Math.ceil(sentenceLeft / 60) + " active minutes.";
        record.add(g.state.clockText() + " " + line);
        g.state.commit("Booked", by == null ? 0 : by.id, city.me, DevCity.CITY, event, line);
        // the full booking stays in the record and the journal; the screen gets the gist
        city.notices.critical("Booked: " + (prison ? "State Prison" : "County Jail") + ", " + (int) Math.ceil(sentenceLeft / 60) + " min");
        if (cash + fee > 0) city.notices.money("-$" + (cash + fee) + " seized and fees");
        city.profile.event("ARRESTED", 0, "arrested");
    }

    /**
     * The bunk. County Jail (6.4 jail sleep contract): sleeping until release advances the world by the equivalent time
     * (48 game minutes per active minute) and credits only that lawful custody. State Prison: rest restores needs and passes
     * ordinary time but earns no sentence credit - said before it happens.
     */
    public void restInCell() {
        if (facility.equals("prison")) {
            Dialog d = new Dialog("Prison bunk", "Rest restores you, but sleeping in prison earns no time off your sentence (" + (int) Math.ceil(sentenceLeft / 60) + " active minutes left). Work in the workshop to shorten it.");
            d.choice("Rest for half an hour (no sentence credit)", () -> { city.needs.slept(30); g.advanceTime(30, "a rest on the prison bunk"); city.say("You rest. The sentence is no shorter."); });
            if (block.lightsOut()) {
                int toUnlock = (int) Math.ceil(block.hoursToUnlock() * 60);
                d.choice("Sleep until the cells open (no sentence credit)", () -> { city.needs.slept(Math.min(480, toUnlock)); g.advanceTime(toUnlock, "a night on the prison bunk"); city.say("You sleep until the morning unlock. The sentence is no shorter."); });
            }
            d.closeChoice("Get up", () -> {});
            if (g.ui != null) g.ui.dialog(d); else { city.needs.slept(30); g.advanceTime(30, "a rest on the prison bunk"); }
            return;
        }
        int gameMinutes = (int) Math.ceil(sentenceLeft / 60.0 * jailClock);
        Dialog d = new Dialog("Jail bunk", (int) Math.ceil(sentenceLeft / 60) + " active minutes left. Sleeping until release moves the clock on about " + (gameMinutes / 60) + " h " + (gameMinutes % 60) + " min; rent, wages and the town carry on meanwhile.");
        d.choice("Sleep until release", this::sleepToRelease);
        d.closeChoice("Stay awake", () -> {});
        if (g.ui != null) g.ui.dialog(d); else sleepToRelease();
    }
    /** Sleeps through the rest of a jail sentence: the world advances first, then exactly that custody is credited. */
    public void sleepToRelease() {
        if (state != State.INCARCERATED || facility.equals("prison")) return;
        double owed = sentenceLeft;
        int gameMinutes = (int) Math.ceil(owed / 60.0 * jailClock);
        g.advanceTime(gameMinutes, "slept in a jail cell");
        city.needs.slept(Math.min(480, gameMinutes));
        if (state != State.INCARCERATED) return;   // something interrupted custody meanwhile: nothing is credited
        sentenceLeft = 0;
        g.state.commit("SentenceSlept", city.me, 0, DevCity.CITY, 0, (int) owed + " s credited over " + gameMinutes + " game minutes");
        release();
    }
    /** Active custody served (the world running, or the workshop while its screen is up). */
    public void serve(double seconds) { if (state == State.INCARCERATED && !city.recovery.guarded()) sentenceLeft -= seconds; }
    /** A workshop session ended: a pass credits up to 120 seconds once per reward id (capped at the time left). */
    public boolean laborDone(long reward, boolean passed) {
        if (!laborRewards.add(reward)) return false;
        laborSessions++;
        if (!passed || state != State.INCARCERATED) { g.state.commit("LaborSession", city.me, 0, DevCity.CITY, reward, "not passed"); return false; }
        double c = Math.min(laborCredit, Math.max(0, sentenceLeft));
        sentenceLeft -= c; credited += c;
        g.state.commit("LaborSession", city.me, 0, DevCity.CITY, reward, "passed: " + (int) c + " s credited");
        record.add(g.state.clockText() + " prison workshop: " + (int) c + " s credited");
        return true;
    }
    /** Opens the workshop (State Prison only, at the bench). */
    public String startLabor() {
        if (state != State.INCARCERATED || !facility.equals("prison")) return "The workshop is for prison inmates.";
        float[] b = DevCity.place("prison").point("labor");
        if (Math.hypot(g.player.x - b[0], g.player.z - b[2]) > 3) return "Stand at the workshop bench.";
        if (g.ui != null) g.ui.openScreen(new dark.ui.PrisonLaborScreen(g));
        return null;
    }

    public void update(float dt) {
        block.update(dt);
        if (state == State.INCARCERATED && g.player.alive) {
            serve(dt);
            // the common area: the meals come, the guard watches
            if (g.time >= nextMeal) { nextMeal = g.time + 120; if (city.needs.hunger > 0.4f) city.say("A tray of food is left at the mess table."); }
            if (hatchWork >= 0) hatch(dt);
            if (sentenceLeft <= 0) { release(); return; }
            if (!city.recovery.guarded()) bounds(dt);
        }
        if (state == State.FUGITIVE && discoverAt >= 0 && g.time >= discoverAt) { discoverAt = -1; escapeKnown(escapeX, escapeZ, "missed at the headcount"); }
        if (state == State.FUGITIVE && casesAgainst(city.me).isEmpty()) state = State.FREE;
    }

    public void release() {
        state = State.FREE;
        sentenceLeft = 0; hatchWork = -1; discoverAt = -1; strayed = 0;
        // Ending the sentence also ends a guarded hospital stay. Otherwise its stale timer can return a free player
        // to an empty cell later, including after a new scenario or a rapid early release.
        city.recovery.custodyReleased();
        releases++;
        for (Case c : cases) if (c.suspect == city.me && c.status.equals("CUSTODY")) c.status = "SERVED";
        g.law.dischargePlayer();
        city.enforcement.released(city.me);
        float[] out = facilityPlace().point("release");
        g.teleport(g.player, out[0], DevCity.FLOOR, out[2]);
        facility = "jail";
        block.refresh();
        city.wardrobe.recall("INMATE");
        city.roles.suspend(city.me, false, "released");
        record.add(g.state.clockText() + " released, sentence served");
        g.state.commit("Released", city.me, 0, DevCity.CITY, 0, "sentence served");
        city.notices.post("Released. Belongings returned.");
    }

    // ------------------------------------------------------------------ the hatch ('s designed escape)
    /** Begins working the maintenance hatch loose: a choice made knowing the guard may look over. */
    public String startEscape() {
        if (state != State.INCARCERATED) return "You aren't in custody.";
        boolean prison = facility.equals("prison");
        if (prison && laborSessions == 0) return "Only inmates on workshop duty get near the laundry cart. Work a session first.";
        float[] h = escapePoint();
        if (Math.hypot(g.player.x - h[0], g.player.z - h[2]) > 2.2) return prison ? "You need to be at the laundry cart." : "You need to be at the hatch.";
        hatchWork = 0; hatchSeen = 0;
        city.say(prison ? "You climb into the laundry cart and pull the sheets over you... keep still while the guard looks round." : "You start working at the grate's screws with your fingernails... keep an eye on the guard.");
        return null;
    }
    /** The facility's designed way out: the jail's maintenance hatch, the prison's laundry cart. */
    float[] escapePoint() { return facility.equals("prison") ? DevCity.place("prison").point("laundry") : DevCity.place("police").point("hatch"); }
    void hatch(float dt) {
        float[] h = escapePoint();
        if (Math.hypot(g.player.x - h[0], g.player.z - h[2]) > 2.2) { hatchWork = -1; city.say(facility.equals("prison") ? "You climb out of the cart." : "You leave the grate alone."); return; }
        hatchWork += dt;
        // a guard has to watch the work for a moment, but not without a break: time seen adds up while the attempt lasts
        Npc guard = guardWatching();
        // (within arm's reach there is nothing to work out: they see it at once)
        if (guard != null) hatchSeen += guard.distTo(g.player) < 2.5f ? 1 : dt;
        if (guard != null && hatchSeen > 0.75f) {
            hatchWork = -1; failedEscapes++;
            sentenceLeft += 60;
            Case c = openCase(city.me);
            c.charges.add("attempted escape");
            g.ai.say(guard, facility.equals("prison") ? "Out of the cart. Now." : "Hey! Get away from that grate!");
            boolean cart = facility.equals("prison");
            record.add(g.state.clockText() + (cart ? " caught in the laundry cart" : " caught at the hatch") + ": a minute added");
            g.state.commit("EscapeFailed", guard.id, city.me, DevCity.CITY, 0, (cart ? "caught in the laundry cart" : "caught working the hatch") + "; sentence +1 min");
            city.notices.critical("Caught. +1 minute.");
            return;
        }
        if (hatchWork >= (facility.equals("prison") ? 10 : 12)) escape();
    }
    Npc guardWatching() {
        for (Npc n : g.npcs) if (n.alive && (n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN) && n.distTo(g.player) < 18 && g.ai.canSee(n, g.player)
                && facilityPlace().inside(n.x, n.z)) {
            float dx = g.player.x - n.x, dz = g.player.z - n.z, d = (float) Math.hypot(dx, dz);
            float fx = (float) -Math.sin(n.yaw), fz = (float) -Math.cos(n.yaw);
            if (d < 2.5f || (fx * dx + fz * dz) / Math.max(0.01f, d) > 0.3f) return n;
        }
        return null;
    }
    /**
     * Where a prisoner is, each tick. Inside the block they are where they may be. Out of it but still inside
     * the facility (the intake, the yard, a corridor) a guard who sees them orders them back and, if they stay out under his
     * eye, it is a failed attempt: a minute added and the walk back to the cell. Past the facility's walls they are out -
     * however they got there (a door left open, a wall blown through) - and the escape is committed: EscapedFugitive, the
     * unserved time kept, the incident made at once if a guard saw it go, otherwise when the headcount misses them.
     */
    void bounds(float dt) {
        float x = g.player.x, z = g.player.z;
        if (Custody.inside(this, x, z)) { strayed = 0; return; }
        if (!facilityPlace().inside(x, z)) {
            Npc guard = guardWatching();
            escape("broke out of " + (facility.equals("prison") ? "the State Prison" : "the County Jail"), guard != null, false);
            return;
        }
        Npc guard = guardWatching();
        if (guard == null) return;
        if (strayed == 0) g.ai.say(guard, "You! Back to the block, now.");
        strayed += dt;
        if (strayed > 6) {
            strayed = 0; failedEscapes++;
            sentenceLeft += 60;
            openCase(city.me).charges.add("attempted escape");
            record.add(g.state.clockText() + " caught out of the block: a minute added");
            g.state.commit("EscapeFailed", guard.id, city.me, DevCity.CITY, 0, "caught out of the block; sentence +1 min");
            city.notices.critical("Caught. +1 minute.");
            Custody.placeInCell(g, this, cell);
        }
    }
    float strayed;
    /** An unseen escape is found at the next headcount: when, and where the prisoner was last placed. */
    public double discoverAt = -1;
    float escapeX, escapeZ;
    /** Seconds after an unseen breakout before the headcount finds the cell empty. */
    public static final double HEADCOUNT = 45;

    /** The facility's designed exit (the hatch, the laundry cart): out through the map's transition, unseen. */
    void escape() {
        float[] y = facility.equals("prison") ? DevCity.place("prison").point("loading") : DevCity.place("police").point("yard");
        g.teleport(g.player, y[0], DevCity.FLOOR, y[2]);
        escape(facility.equals("prison") ? "escaped from the State Prison in the laundry cart" : "escaped through the jail's maintenance hatch", false, true);
    }

    /**
     * The committed escape: custody ends as EscapedFugitive (the facility's hold and spawn lock cleared, service paused, the
     * unserved time kept on a reopened case). Seen, the incident is made at once; unseen, when the headcount finds out.
     */
    void escape(String how, boolean seen, boolean designed) {
        hatchWork = -1; strayed = 0;
        escapes++;
        state = State.FUGITIVE;
        g.law.escapedPlayer();
        Case c = openCase(city.me);
        c.charges.add(offence("ESCAPE").label);
        c.custody = Math.min(sentenceCap, (int) Math.ceil(sentenceLeft / 60) + offence("ESCAPE").custody);
        c.grounds = "escape from custody";
        c.status = "OPEN";
        block.refresh();
        escapeX = g.player.x; escapeZ = g.player.z;
        if (seen) escapeKnown(escapeX, escapeZ, "seen by the guard");
        else discoverAt = g.time + HEADCOUNT;
        record.add(g.state.clockText() + " " + how + "; " + (int) Math.ceil(sentenceLeft / 60) + " min unserved");
        g.state.commit("Escaped", city.me, 0, DevCity.CITY, 0, how + "; " + (int) sentenceLeft + " s unserved" + (seen ? "; seen" : "; unseen"));
        city.notices.critical(seen ? "Escaped. They saw you go. You're a fugitive." : "Escaped. You're a fugitive until they find the cell empty.");
        city.profile.event("ESCAPE", 6, "escaped custody");
    }
    /** The escape is known to the police: the incident, the bounty on the books and the search from where they were last seen. */
    void escapeKnown(float x, float z, String how) {
        city.enforcement.escaped(city.me, x, z);
        g.law.setBounty(g.player, DevCity.CITY, charge("ESCAPE") + (int) sentenceLeft);
        for (Npc n : g.npcs) if (n.alive && (n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN)) { n.hunt = new rpg.ai.Hunt(city.me, "an escape from custody", x, z, g.time, 120); n.nextThink = 0; }
        g.state.commit("EscapeDiscovered", 0, city.me, DevCity.CITY, 0, how);
    }

    // ------------------------------------------------------------------ developer commands (console only)
    /** Books the player into the jail or the prison for the given active minutes, through the ordinary arrest and booking. */
    public void devCustody(boolean prison, int minutes) {
        if (state == State.INCARCERATED) release();
        Npc by = Residents.IDS.containsKey("officer") && g.actor(Residents.id("officer")) instanceof Npc n ? n : null;
        Case c = openCase(city.me);
        c.charges.add("developer booking"); c.custody = Math.max(c.custody, minutes);
        g.law.arrest(g.player, DevCity.CITY, by);
        if (state != State.INCARCERATED) return;
        facility = prison ? "prison" : "jail";
        cell = city.arrests.cellFor(prison, 1 + (int) (arrests % (prison ? 4 : 3)));
        sentenceLeft = Math.max(60, minutes * 60.0);
        Custody.placeInCell(g, this, cell);
        block.refresh();
    }
    /** Commits an escape from custody where the player stands (unseen), as a breakout would. */
    public boolean devEscape() {
        if (state != State.INCARCERATED) return false;
        escape("left custody (developer command)", false, false);
        return true;
    }

    // ------------------------------------------------------------------ the player as police
    /** The grounds an officer has to arrest an NPC: a reported case or an offence seen by the player. Null if none. */
    public String groundsAgainst(Npc n) {
        for (Case c : cases) if (c.suspect == n.id && c.open()) return "case " + c.id + " (" + String.join(", ", c.charges) + ")";
        Double seen = observed.get(n.id);
        if (seen != null && g.time - seen < 120) return "an offence you saw";
        return null;
    }
    public final Map<Long, Double> observed = new LinkedHashMap<>();
    /** An NPC's offence the player saw happen (they can act on it as an officer). */
    public void playerSaw(Npc culprit) { observed.put(culprit.id, g.time); }

    /** An officer's arrest of an NPC: lawful only with the authority and grounds; otherwise refused and logged as misconduct. */
    public String officerArrest(Npc n) {
        if (!city.roles.can(city.me, "arrest")) { misconduct("tried to arrest " + n.name + " without the authority"); return "Only an Officer or above can make an arrest."; }
        String grounds = groundsAgainst(n);
        if (grounds == null) { misconduct("tried to arrest " + n.name + " with no grounds"); return "You have no grounds to arrest " + n.name + ". The attempt is logged as misconduct."; }
        g.law.arrest(n, DevCity.CITY, Residents.IDS.containsKey("sergeant") && g.actor(Residents.id("sergeant")) instanceof Npc s ? s : null);
        for (Case c : cases) if (c.suspect == n.id && c.open()) c.status = "CUSTODY";
        observed.remove(n.id);
        g.state.commit("OfficerArrest", city.me, n.id, DevCity.CITY, 0, n.name + " on " + grounds);
        city.notices.post("Arrested " + n.name + ".");
        // an arrest counts toward the officer's duty record; it earns no commission (arrest volume is never rewarded with pay)
        city.roles.dutyDone(city.me, dark.role.Roles.Role.LAW_ENFORCEMENT);
        return null;
    }
    /** An officer's fine on an NPC (Recruit and up), paid from the NPC's cash to the government's collection account. */
    public String officerFine(Npc n) {
        if (!city.roles.can(city.me, "fine")) { misconduct("tried to fine " + n.name + " without the authority"); return "You have no authority to fine anyone."; }
        String grounds = groundsAgainst(n);
        if (grounds == null) { misconduct("tried to fine " + n.name + " with no grounds"); return "You have no grounds to fine " + n.name + ". The attempt is logged as misconduct."; }
        long fine = 100;
        long take = Math.min(fine, city.money.pocketOf(n.id));
        if (take > 0 && city.ledger.transfer(Money.pocket(n.id), dark.econ.Tax.TREASURY, take, "fine paid by " + n.name, city.ledger.newEvent())) city.money.tax.fine(take);
        for (Case c : cases) if (c.suspect == n.id && c.open()) c.status = "FINED";
        observed.remove(n.id);
        g.state.commit("OfficerFine", city.me, n.id, DevCity.CITY, 0, n.name + " $" + take + " on " + grounds);
        return null;
    }
    /** Invalid use of police power: recorded, weighed on conduct; repeated, the department dismisses. */
    public void misconduct(String what) {
        misconduct++;
        record.add(g.state.clockText() + " misconduct: " + what);
        g.state.commit("Misconduct", city.me, 0, DevCity.CITY, 0, what);
        city.profile.event("ABUSE_OF_AUTHORITY", -1, what);
        if (misconduct >= 3 && city.roles.has(city.me, dark.role.Roles.Role.LAW_ENFORCEMENT)) city.roles.dismiss(city.me, dark.role.Roles.Role.LAW_ENFORCEMENT, "repeated misconduct");
    }
    public boolean patrolAllowed(Npc n) { return !g.law.inCustody(n); }

    // ------------------------------------------------------------------ death in custody
    /** Where a death in custody or as a fugitive recovers: guarded at the hospital, custody kept (never an escape). */
    public boolean custodial() { return state == State.INCARCERATED; }
    /** After guarded recovery, the prisoner is transferred back to their cell (the sentence untouched by dying). */
    public void backToCell() { if (state == State.INCARCERATED) { g.law.holdPlayer(DevCity.CITY); Custody.placeInCell(g, this, cell); } }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("state", state.name()); m.put("left", sentenceLeft); m.put("discover", discoverAt < 0 ? -1 : discoverAt - g.time); m.put("escapeAt", List.of(escapeX, escapeZ)); m.put("cell", cell); m.put("facility", facility); m.put("labor", laborSessions); m.put("credited", credited);
        m.put("rewards", new ArrayList<>(laborRewards));
        List<Object> cs = new ArrayList<>();
        for (Case c : cases) cs.add(List.of(c.id, c.suspect, c.opened, new ArrayList<>(c.charges), new ArrayList<>(c.witnesses), c.grounds == null ? "" : c.grounds, c.status, c.fine, c.custody));
        m.put("cases", cs);
        m.put("processed", new ArrayList<>(processedArrests));
        m.put("record", new ArrayList<>(record));
        m.put("stats", List.of(arrests, finesPaid, escapes, failedEscapes, recaptures, releases, misconduct, caseSeq));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        if (!m.containsKey("state")) return;
        state = State.valueOf(Data.str(m, "state", "FREE")); sentenceLeft = Data.num(m, "left", 0); cell = (int) Data.lng(m, "cell", 1);
        double disc = Data.num(m, "discover", -1); discoverAt = disc < 0 ? -1 : g.time + disc;
        List<Object> ea = (List<Object>) m.getOrDefault("escapeAt", List.of(0, 0)); escapeX = ((Number) ea.get(0)).floatValue(); escapeZ = ((Number) ea.get(1)).floatValue();
        facility = Data.str(m, "facility", "jail"); laborSessions = (int) Data.lng(m, "labor", 0); credited = Data.num(m, "credited", 0);
        laborRewards.clear(); for (Object o : (List<Object>) m.getOrDefault("rewards", List.of())) laborRewards.add(((Number) o).longValue());
        cases.clear();
        for (Object o : (List<Object>) m.getOrDefault("cases", List.of())) {
            List<Object> l = (List<Object>) o;
            Case c = new Case(((Number) l.get(0)).longValue(), ((Number) l.get(1)).longValue(), ((Number) l.get(2)).doubleValue());
            for (Object x : (List<Object>) l.get(3)) c.charges.add(String.valueOf(x));
            for (Object x : (List<Object>) l.get(4)) c.witnesses.add(((Number) x).longValue());
            c.grounds = (String) l.get(5); c.status = (String) l.get(6); c.fine = ((Number) l.get(7)).longValue(); c.custody = ((Number) l.get(8)).intValue();
            cases.add(c);
        }
        processedArrests.clear(); for (Object o : (List<Object>) m.getOrDefault("processed", List.of())) processedArrests.add(((Number) o).longValue());
        record.clear(); for (Object o : (List<Object>) m.getOrDefault("record", List.of())) record.add(String.valueOf(o));
        List<Object> st = (List<Object>) m.getOrDefault("stats", List.of(0, 0, 0, 0, 0, 0, 0, 1));
        arrests = ((Number) st.get(0)).longValue(); finesPaid = ((Number) st.get(1)).longValue(); escapes = ((Number) st.get(2)).longValue(); failedEscapes = ((Number) st.get(3)).longValue();
        recaptures = ((Number) st.get(4)).longValue(); releases = ((Number) st.get(5)).longValue(); misconduct = ((Number) st.get(6)).longValue(); caseSeq = ((Number) st.get(7)).longValue();
        if (state == State.INCARCERATED) g.law.holdPlayer(DevCity.CITY);
        block.refresh();
    }
}
