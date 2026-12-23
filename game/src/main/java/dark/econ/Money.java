package dark.econ;

import dark.Data;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A resident's three balances and the rules that govern them: Pocket Cash (physical, hard cap), Checking (the
 * main bank balance, no cap, opened at a teller) and Savings (no cap, protected, opened at a teller out of Checking). Every movement goes through the {@link Ledger}; this class decides which account a payout or a purchase
 * uses and how much of it fits, and never silently substitutes one account for another.
 */
public final class Money {
    public enum Route { POCKET, CHECKING }

    /** The outcome of a payout, purchase or transfer: what moved, what did not and why. */
    public record Outcome(boolean ok, long moved, long left, String account, String message) {
        static Outcome no(String why) { return new Outcome(false, 0, 0, null, why); }
    }

    /**
     * A payout that did not fit, kept at its source until there is room for it (overflow). A wage claim keeps
     * its gross: what is still owed, what has been settled and the tax already withheld on it, so settling it in parts
     * withholds exactly what settling it whole would have.
     */
    public static final class Claim {
        public final long resident; public final String source, reason; public final Route route; public long amount;
        public final long event;
        public boolean wage; public long settled, taxed, base;
        public Claim(long resident, String source, long amount, Route route, String reason, long event) { this.resident = resident; this.source = source; this.amount = amount; this.route = route; this.reason = reason; this.event = event; }
        static Claim wage(long resident, String source, long base, long gross, Route route, String reason, long event) { Claim c = new Claim(resident, source, gross, route, reason, event); c.wage = true; c.base = base; return c; }
    }
    /** One wage as the worker's Finances show it: base, Union adjustment, gross, tax withheld, net, and what is still owed. */
    public record WageReceipt(double minute, String reason, long base, long union, long gross, long tax, long net, long owed) {
        public String status() { return owed == 0 ? "paid" : net == 0 ? "owed $" + owed : "part paid, $" + owed + " owed"; }
    }
    /** The player's recent wage receipts, newest last; and the taxes they have paid (withheld and at the till). */
    public final List<WageReceipt> receipts = new ArrayList<>();
    public long taxWithheld, salesTaxPaid;
    /** A wage's settlement: the gross owed, the part settled now, the tax withheld on it, the net credited, and what is still owed. */
    public record Wage(boolean ok, long gross, long settled, long tax, long net, long unpaid, String message) {}

    public final Ledger ledger;
    /** Income and sales tax, the treasury and the public budgets. */
    public final Tax tax;
    public final long pocketMax, threshold, checkingFee, savingsOpening, deathFee, arrestFee;
    /** Where the fee for opening an account goes. */
    public static final String BANK = "biz:bank";
    private final Map<Long, Long> earned = new HashMap<>();
    private final Set<Long> savingsOpen = new HashSet<>();
    /** Residents who never walked into the bank: no Checking to pay from or into. */
    private final Set<Long> unopened = new HashSet<>();
    /** What the player pays with when there is a choice; null lets the till work it out (Checking if it covers it, else cash). */
    public Route payWith;
    /** A fee they couldn't cover. It sits here until they pay it: no interest, nothing taken behind their back. */
    public static final class Debt {
        public final long id, resident, amount; public final String to, reason; public final double minute; public long paid;
        Debt(long id, long resident, String to, long amount, String reason, double minute) { this.id = id; this.resident = resident; this.to = to; this.amount = amount; this.reason = reason; this.minute = minute; }
        public long owed() { return amount - paid; }
    }
    public final List<Debt> debts = new ArrayList<>();
    public final List<Claim> claims = new ArrayList<>();
    /** Told of every change to a resident's balances (the HUD's money events). */
    public java.util.function.Consumer<String> notice = s -> {};
    public long playerId = 1;

    /** Told of every completed cash deposit (resident, amount): the bank's own records, which the police can read. */
    public java.util.function.BiConsumer<Long, Long> deposited;

    public Money(Ledger ledger) {
        this.ledger = ledger;
        this.tax = new Tax(ledger);
        var m = Data.obj("money");
        pocketMax = Data.lng(m, "pocketMax", 10000); threshold = Data.lng(m, "purchaseThreshold", 1000);
        checkingFee = Data.lng(m, "checkingFee", 50); savingsOpening = Data.lng(m, "savingsOpening", 500);
        deathFee = Data.lng(m, "deathFee", 100); arrestFee = Data.lng(m, "arrestFee", 150);
    }

    public static String pocket(long r) { return "res:" + r + ":pocket"; }
    public static String checking(long r) { return "res:" + r + ":checking"; }
    public static String savings(long r) { return "res:" + r + ":savings"; }

    /** Opens a resident's accounts (idempotent). */
    public void openResident(long r, String name) {
        ledger.open(pocket(r), name + " (Pocket Cash)", r);
        ledger.open(checking(r), name + " (Checking)", r);
        ledger.open(savings(r), name + " (Savings)", r);
    }
    public long pocketOf(long r) { return ledger.balance(pocket(r)); }
    public long checkingOf(long r) { return ledger.balance(checking(r)); }
    public long savingsOf(long r) { return ledger.balance(savings(r)); }
    public long earned(long r) { return earned.getOrDefault(r, 0L); }
    public boolean savingsUnlocked(long r) { return savingsOpen.contains(r); }
    public boolean checkingOpen(long r) { return !unopened.contains(r); }
    /** Somebody new in town, no bank account yet. */
    public void newcomer(long r) { unopened.add(r); }
    /** The checks only: the player has an account already. */
    public void openForChecks() { unopened.remove(playerId); }

    // ------------------------------------------------------------------ income
    /**
     * Pays a resident from a source account into the declared route. What fits is credited; the rest stays at its source
     * as a claim (never silently moved to the other account or lost). Counts as earned income unless told otherwise.
     */
    public Outcome pay(String source, long r, long amount, Route route, String reason, long event, boolean earnedIncome) {
        if (amount <= 0) return Outcome.no("Nothing to pay.");
        if (event > 0 && ledger.applied(event)) return Outcome.no("That payment was already made.");
        String to = route == Route.POCKET ? pocket(r) : checking(r);
        long room = room(r, route);
        long credit = Math.min(amount, Math.max(0, room));
        if (!ledger.has(source)) return Outcome.no("No such payer.");
        Ledger.Account src = ledger.get(source);
        if (!src.external && src.balance() < credit) return Outcome.no(src.label + " cannot pay (it has $" + src.balance() + ").");
        if (credit > 0 && !ledger.transfer(source, to, credit, reason, event)) return Outcome.no(ledger.lastRefusal);
        if (earnedIncome && credit > 0) earned.merge(r, credit, Long::sum);
        long left = amount - credit;
        if (left > 0) claims.add(new Claim(r, source, left, route, reason, event));
        String acct = route == Route.POCKET ? "Cash" : "Checking";
        String msg = left > 0 ? "+$" + credit + " " + acct + " (" + reason + "). $" + left + " could not fit (" + acct + " " + (route == Route.POCKET ? "holds at most $" + pocketMax : "isn't open yet: see the teller") + ") and waits at the payer."
                : "+$" + credit + " " + acct + " (" + reason + ")";
        if (r == playerId) notice.accept(msg);
        return new Outcome(true, credit, left, to, msg);
    }

    /** How much more an account can take: cash fills up, Checking only has to exist. */
    public long room(long r, Route route) { return route == Route.POCKET ? pocketMax - pocketOf(r) : checkingOpen(r) ? Long.MAX_VALUE / 4 : 0; }

    /**
     * Pays a legitimate wage: the employer funds the gross, the worker receives the gross less 6% income tax
     * withheld, the government treasury the tax. What the employer cannot fund, or the worker's account cannot take,
     * stays owed at the employer as a wage claim with its gross (never taxed until it is settled).
     */
    public Wage wage(String employer, long r, long base, long gross, Route route, String reason, long event) {
        if (gross <= 0) return new Wage(false, 0, 0, 0, 0, 0, "Nothing to pay.");
        if (event > 0 && ledger.applied(event)) return new Wage(false, gross, 0, 0, 0, 0, "That payment was already made.");
        if (!ledger.has(employer)) return new Wage(false, gross, 0, 0, 0, gross, "No such payer.");
        Claim c = Claim.wage(r, employer, base, gross, route, reason, event);
        long[] got = settle(c, event);
        if (c.amount > 0) claims.add(c);
        receipt(r, reason, base, gross, got, c.amount);
        String acct = route == Route.POCKET ? "Cash" : "Checking";
        String msg = got[0] == 0 ? ledger.get(employer).label + " could not pay your wage ($" + gross + " gross): it is owed to you."
                : "+$" + got[2] + " " + acct + " (" + reason + ": $" + got[0] + " gross, $" + got[1] + " tax)" + (c.amount > 0 ? ". $" + c.amount + " gross is still owed by " + ledger.get(employer).label + "." : "");
        if (r == playerId) notice.accept(msg);
        return new Wage(got[0] > 0, gross, got[0], got[1], got[2], c.amount, msg);
    }
    /**
     * Settles as much of a wage claim as the employer's funds and the worker's room allow, withholding the tax due on the
     * cumulative gross settled (so parts withhold exactly what the whole would). Returns {gross, tax, net} settled now.
     */
    private void receipt(long r, String reason, long base, long gross, long[] got, long owed) {
        if (r != playerId) return;
        receipts.add(new WageReceipt(ledger.clock.getAsDouble(), reason, base, Math.max(0, gross - base), got[0], got[1], got[2], owed));
        if (receipts.size() > 40) receipts.remove(0);
    }
    long[] settle(Claim c, long event) {
        Ledger.Account src = ledger.get(c.source);
        if (src == null || c.amount <= 0) return new long[3];
        long avail = src.external ? c.amount : Math.min(c.amount, src.balance());
        long room = room(c.resident, c.route);
        long lo = 0, hi = avail;
        while (lo < hi) { long mid = (lo + hi + 1) / 2; long net = mid - (tax.income(c.settled + mid) - c.taxed); if (net <= room) lo = mid; else hi = mid - 1; }
        long x = lo;
        if (x <= 0) return new long[3];
        long due = tax.income(c.settled + x) - c.taxed, net = x - due;
        String to = c.route == Route.POCKET ? pocket(c.resident) : checking(c.resident);
        long ev = event > 0 && !ledger.applied(event) ? event : ledger.newEvent();
        if (net > 0 && !ledger.transfer(c.source, to, net, c.reason, ev)) return new long[3];
        if (due > 0) { ledger.transfer(c.source, Tax.TREASURY, due, "income tax withheld: " + c.reason, ledger.newEvent()); tax.collected("income", c.reason, x, due); }
        c.amount -= x; c.settled += x; c.taxed += due;
        if (c.resident == playerId) taxWithheld += due;
        earned.merge(c.resident, x, Long::sum);   // settled gross counts once toward earned income
        return new long[]{x, due, net};
    }
    /** Settles a resident's wage claims owed by one employer (a business paying the wages it owes); returns the gross settled. */
    public long settleWages(String employer, long r) {
        long got = 0;
        for (Claim c : new ArrayList<>(claims)) {
            if (c.resident != r || !c.wage || !c.source.equals(employer)) continue;
            long[] s = settle(c, 0);
            got += s[0];
            if (s[0] > 0) receipt(r, c.reason + " (owed wage)", c.base, s[0] + c.amount, s, c.amount);
            if (c.amount <= 0) claims.remove(c);
        }
        return got;
    }
    /** Records a wage owed (earned now, to be paid later): a gross wage claim at the employer, settled by {@link #settleWages}. */
    public void owe(String employer, long r, long base, long gross, Route route, String reason) {
        if (gross > 0) claims.add(Claim.wage(r, employer, base, gross, route, reason, ledger.newEvent()));
    }
    /** What one employer owes a resident in wages (gross). */
    public long wagesOwed(String employer, long r) { long t = 0; for (Claim c : claims) if (c.resident == r && c.wage && c.source.equals(employer)) t += c.amount; return t; }

    /** Pending claims for a resident, collected as far as there is room now; returns what was collected. */
    public long collectClaims(long r) {
        long got = 0;
        for (Claim c : new ArrayList<>(claims)) {
            if (c.resident != r) continue;
            if (c.wage) { long[] s = settle(c, 0); got += s[2]; if (s[0] > 0) receipt(r, c.reason + " (owed wage)", c.base, s[0] + c.amount, s, c.amount); if (c.amount <= 0) claims.remove(c); continue; }
            long take = Math.min(room(r, c.route), c.amount);
            if (take <= 0) continue;
            Ledger.Account src = ledger.get(c.source);
            if (src == null || !src.external && src.balance() < take) continue;
            if (!ledger.transfer(c.source, c.route == Route.POCKET ? pocket(r) : checking(r), take, "claim: " + c.reason, ledger.newEvent())) continue;
            earned.merge(r, take, Long::sum);
            c.amount -= take; got += take;
            if (c.amount <= 0) claims.remove(c);
        }
        if (got > 0 && r == playerId) notice.accept("+$" + got + " Back pay");
        return got;
    }
    public long claimsOf(long r) { long t = 0; for (Claim c : claims) if (c.resident == r) t += c.amount; return t; }

    // ------------------------------------------------------------------ spending
    /** Which account the player's purchase of this total comes out of. */
    public Route routeFor(long total) { return routeFor(playerId, total); }
    /** Checking at or above the threshold, always; under it cash, unless they said Checking or there isn't enough cash and Checking has it. */
    public Route routeFor(long r, long total) {
        if (total >= threshold) return Route.CHECKING;
        if (r == playerId && payWith != null) return payWith;
        return pocketOf(r) < total && checkingOpen(r) && checkingOf(r) >= total ? Route.CHECKING : Route.POCKET;
    }
    public String payLabel() { return payWith == Route.CHECKING ? "Checking" : "Cash"; }
    /** Cash or Checking (once there is one). */
    public void nextPay() { payWith = payWith != Route.CHECKING && checkingOpen(playerId) ? Route.CHECKING : null; }

    /** Why this purchase can't be paid, or null. Never tries the other account. */
    private String broke(long r, Route route, long total, long tax, String what) {
        if (route == Route.CHECKING && !checkingOpen(r)) return "Needs a Checking account";
        long have = route == Route.POCKET ? pocketOf(r) : checkingOf(r);
        if (have >= total) return null;
        return "Not enough " + (route == Route.POCKET ? "Cash" : "Checking") + ": $" + total + (tax > 0 ? " with tax" : "");
    }

    /** A personal purchase: the whole total from the one account to the seller, or nothing (no substitution). */
    public Outcome purchase(long r, String seller, long total, String what, long event) { return spend(r, seller, total, 0, what, event); }
    /**
     * A lawful retail purchase: 3% sales tax added to the subtotal, the payment account chosen by the final
     * total, the seller paid the subtotal and the treasury the tax - all of it, or nothing.
     */
    public Outcome retail(long r, String seller, long subtotal, String what, long event) { return spend(r, seller, subtotal, tax.sales(subtotal), what, event); }

    /** Told about every purchase once it's gone through. */
    public interface Paid { void by(long buyer, String seller, boolean card); }
    public Paid paid = (r, seller, card) -> {};
    /** Somebody took cash out. */
    public java.util.function.LongConsumer drew = r -> {};

    /** A fine or the like: the city doesn't take a fistful of notes for it, and there's no change given either. */
    public Outcome official(long r, String to, long total, String what, long event) {
        if (total <= 0) return Outcome.no("Nothing to pay.");
        if (!checkingOpen(r)) return Outcome.no(NO_CHECKING);
        return spend(r, Route.CHECKING, to, total, 0, what, event);
    }

    private Outcome spend(long r, String seller, long subtotal, long t, String what, long event) { return spend(r, routeFor(r, subtotal + t), seller, subtotal, t, what, event); }
    private Outcome spend(long r, Route route, String seller, long subtotal, long t, String what, long event) {
        if (subtotal <= 0) return Outcome.no("Nothing to pay.");
        long total = subtotal + t;
        String why = broke(r, route, total, t, what);
        if (why != null) return Outcome.no(why);
        String from = route == Route.POCKET ? pocket(r) : checking(r);
        if (!ledger.transfer(from, seller, subtotal, "purchase: " + what, event)) return Outcome.no(ledger.lastRefusal);
        if (t > 0) { ledger.transfer(from, Tax.TREASURY, t, "sales tax: " + what, ledger.newEvent()); tax.collected("sales", what, subtotal, t); if (r == playerId) salesTaxPaid += t; }
        paid.by(r, seller, route == Route.CHECKING);
        String msg = "-$" + total + " " + (route == Route.POCKET ? "Cash" : "Checking") + " for " + what + " (" + (t > 0 ? "$" + subtotal + " + $" + t + " tax, " : "") + "$" + ledger.balance(from) + " left)";
        if (r == playerId) notice.accept(msg);
        return new Outcome(true, total, 0, from, msg);
    }

    /** A fee charged to Checking (a fine off a resident): what is there, never below zero, never from Savings. */
    public long fee(long r, String to, long amount, String reason, long event) {
        long take = Math.min(amount, checkingOf(r));
        if (take > 0) ledger.transfer(checking(r), to, take, reason, event);
        return take;
    }
    /** A fee that doesn't go away (death recovery, arrest): Checking covers what it can now, the rest is owed. Returns what was paid. */
    public long charge(long r, String to, long amount, String reason, long event) {
        long take = fee(r, to, amount, reason, event);
        if (take < amount) {
            Debt d = new Debt(event, r, to, amount, reason, ledger.clock.getAsDouble());
            d.paid = take; debts.add(d);
            if (r == playerId) notice.accept("-$" + d.owed() + " Owed: " + reason);
        }
        return take;
    }
    public long owes(long r) { long t = 0; for (Debt d : debts) if (d.resident == r) t += d.owed(); return t; }
    /** Pays off unpaid fees from Checking, oldest first. */
    public Outcome payDebts(long r, long amount) {
        long left = Math.min(amount, owes(r));
        if (left <= 0) return Outcome.no("Nothing owed");
        if (!checkingOpen(r)) return Outcome.no("Needs a Checking account");
        if (checkingOf(r) < left) return Outcome.no("Checking holds $" + checkingOf(r) + ".");
        long moved = left;
        for (Debt d : new ArrayList<>(debts)) {
            if (d.resident != r || left <= 0) continue;
            long part = Math.min(left, d.owed());
            if (!ledger.transfer(checking(r), d.to, part, "paid off: " + d.reason, ledger.newEvent())) return Outcome.no(ledger.lastRefusal);
            if (d.to.equals(Tax.TREASURY)) tax.fine(part);
            d.paid += part; left -= part;
            if (d.owed() <= 0) debts.remove(d);
        }
        return new Outcome(true, moved, 0, checking(r), "Paid $" + moved + " in fees. " + (owes(r) > 0 ? "$" + owes(r) + " still owed." : "Nothing left to pay."));
    }

    /**
     * Cash handed over from one pocket to another (a mugging paid off, a toll, a tip): what the giver has, no more. A
     * stranger with no account of their own in the ledger takes it off the books (to the street's external account).
     */
    public long hand(long from, long to, long amount, String reason, long event) {
        long take = Math.min(amount, pocketOf(from));
        if (take <= 0) return 0;
        String into = ledger.has(pocket(to)) ? pocket(to) : ledger.external("ext:street", "Cash gone on the street").id;
        ledger.transfer(pocket(from), into, take, reason, event);
        return take;
    }
    /** All Pocket Cash lost for good (death, formal arrest): to the declared loss sink. */
    public long losePocket(long r, String reason, long event) {
        long all = pocketOf(r);
        if (all > 0) ledger.transfer(pocket(r), "ext:loss", all, reason, event);
        return all;
    }

    // ------------------------------------------------------------------ the bank
    private static final String NO_CHECKING = "You have no Checking account. Open one with the teller at the bank.";

    /** At the teller: $50 cash, and there it is, empty. Wages that were waiting for it land straight away. */
    public Outcome openChecking(long r) {
        if (checkingOpen(r)) return Outcome.no("Already open");
        if (pocketOf(r) < checkingFee) return Outcome.no("Not enough Cash: $" + checkingFee);
        ledger.open(BANK, "Island Trust", 0);
        if (!ledger.transfer(pocket(r), BANK, checkingFee, "Checking opened", ledger.newEvent())) return Outcome.no(ledger.lastRefusal);
        unopened.remove(r);
        collectClaims(r);
        return new Outcome(true, checkingFee, 0, checking(r), "Checking is open. -$" + checkingFee + " Cash.");
    }
    /** At the teller: the first $500 goes over from Checking. */
    public Outcome openSavings(long r) {
        if (savingsUnlocked(r)) return Outcome.no("Already open");
        if (!checkingOpen(r)) return Outcome.no(NO_CHECKING);
        if (checkingOf(r) < savingsOpening) return Outcome.no("Not enough Checking: $" + savingsOpening);
        if (!ledger.transfer(checking(r), savings(r), savingsOpening, "Savings opened", ledger.newEvent())) return Outcome.no(ledger.lastRefusal);
        savingsOpen.add(r);
        return new Outcome(true, savingsOpening, 0, savings(r), "Savings is open with $" + savingsOpening + " in it.");
    }
    public Outcome deposit(long r, long amount) {
        if (!checkingOpen(r)) return Outcome.no(NO_CHECKING);
        if (amount <= 0) return Outcome.no("Enter an amount.");
        if (pocketOf(r) < amount) return Outcome.no("You only carry $" + pocketOf(r) + ".");
        ledger.transfer(pocket(r), checking(r), amount, "cash deposit", ledger.newEvent());
        if (deposited != null) deposited.accept(r, amount);
        return new Outcome(true, amount, 0, checking(r), "Deposited $" + amount + " into Checking.");
    }
    public Outcome withdraw(long r, long amount) {
        if (!checkingOpen(r)) return Outcome.no(NO_CHECKING);
        if (amount <= 0) return Outcome.no("Enter an amount.");
        if (checkingOf(r) < amount) return Outcome.no("Checking holds $" + checkingOf(r) + ".");
        long room = pocketMax - pocketOf(r);
        if (amount > room) return Outcome.no("Too much to carry: $" + room + " at most");
        ledger.transfer(checking(r), pocket(r), amount, "cash withdrawal", ledger.newEvent());
        drew.accept(r);
        return new Outcome(true, amount, 0, pocket(r), "Withdrew $" + amount + " in cash.");
    }
    public Outcome toSavings(long r, long amount) {
        if (!savingsUnlocked(r)) return Outcome.no("No Savings account");
        if (amount <= 0) return Outcome.no("Enter an amount.");
        if (checkingOf(r) < amount) return Outcome.no("Checking holds $" + checkingOf(r) + ".");
        ledger.transfer(checking(r), savings(r), amount, "to Savings", ledger.newEvent());
        return new Outcome(true, amount, 0, savings(r), "Moved $" + amount + " into Savings.");
    }
    /** Only over the counter: the machines don't do this one. */
    public Outcome fromSavings(long r, long amount) {
        if (!savingsUnlocked(r)) return Outcome.no("No Savings account");
        if (amount <= 0) return Outcome.no("Enter an amount.");
        if (savingsOf(r) < amount) return Outcome.no("Savings holds $" + savingsOf(r) + ".");
        ledger.transfer(savings(r), checking(r), amount, "from Savings", ledger.newEvent());
        return new Outcome(true, amount, 0, checking(r), "Moved $" + amount + " from Savings into Checking.");
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> e = new LinkedHashMap<>(); earned.forEach((k, v) -> e.put(String.valueOf(k), v));
        m.put("earned", e);
        m.put("savings", new ArrayList<>(savingsOpen));
        m.put("unopened", new ArrayList<>(unopened));
        if (payWith != null) m.put("payWith", payWith.name());
        List<Object> dl = new ArrayList<>();
        for (Debt d : debts) dl.add(List.of(d.id, d.resident, d.to, d.amount, d.reason, d.minute, d.paid));
        m.put("debts", dl);
        List<Object> cl = new ArrayList<>();
        for (Claim c : claims) cl.add(List.of(c.resident, c.source, c.amount, c.route.name(), c.reason, c.event, c.wage, c.settled, c.taxed, c.base));
        m.put("claims", cl);
        List<Object> rc = new ArrayList<>();
        for (WageReceipt w : receipts) rc.add(List.of(w.minute(), w.reason(), w.base(), w.union(), w.gross(), w.tax(), w.net(), w.owed()));
        m.put("receipts", rc);
        m.put("taxPaid", List.of(taxWithheld, salesTaxPaid));
        m.put("tax", tax.save());
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        earned.clear(); savingsOpen.clear(); unopened.clear(); claims.clear(); debts.clear();
        payWith = m.get("payWith") instanceof String w ? Route.valueOf(w) : null;
        ((Map<String, Object>) m.getOrDefault("earned", Map.of())).forEach((k, v) -> earned.put(Long.parseLong(k), ((Number) v).longValue()));
        for (Object o : (List<Object>) m.getOrDefault("savings", List.of())) savingsOpen.add(((Number) o).longValue());
        for (Object o : (List<Object>) m.getOrDefault("unopened", List.of())) unopened.add(((Number) o).longValue());   // an older save has none: they keep the account they had
        for (Object o : (List<Object>) m.getOrDefault("debts", List.of())) {
            List<Object> l = (List<Object>) o;
            Debt d = new Debt(((Number) l.get(0)).longValue(), ((Number) l.get(1)).longValue(), (String) l.get(2), ((Number) l.get(3)).longValue(), (String) l.get(4), ((Number) l.get(5)).doubleValue());
            d.paid = ((Number) l.get(6)).longValue(); debts.add(d);
        }
        for (Object o : (List<Object>) m.getOrDefault("claims", List.of())) {
            List<Object> l = (List<Object>) o;
            Claim c = new Claim(((Number) l.get(0)).longValue(), (String) l.get(1), ((Number) l.get(2)).longValue(), Route.valueOf((String) l.get(3)), (String) l.get(4), ((Number) l.get(5)).longValue());
            if (l.size() >= 9) { c.wage = Boolean.TRUE.equals(l.get(6)); c.settled = ((Number) l.get(7)).longValue(); c.taxed = ((Number) l.get(8)).longValue(); }
            c.base = l.size() >= 10 ? ((Number) l.get(9)).longValue() : c.amount;
            claims.add(c);
        }
        tax.load((Map<String, Object>) m.get("tax"));
        receipts.clear(); taxWithheld = salesTaxPaid = 0;
        for (Object o : (List<Object>) m.getOrDefault("receipts", List.of())) {
            List<Object> l = (List<Object>) o; long[] v = new long[6];   // base, union, gross, tax, net, owed (indices 2-7)
            for (int i = 0; i < 6; i++) v[i] = ((Number) l.get(i + 2)).longValue();
            receipts.add(new WageReceipt(((Number) l.get(0)).doubleValue(), (String) l.get(1), v[0], v[1], v[2], v[3], v[4], v[5]));
        }
        if (m.get("taxPaid") instanceof List<?> tp && tp.size() == 2) { taxWithheld = ((Number) tp.get(0)).longValue(); salesTaxPaid = ((Number) tp.get(1)).longValue(); }
    }
}
