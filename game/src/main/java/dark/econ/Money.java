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
 * A resident's three balances and the rules that govern them (GDD 4.2): Pocket Cash (physical, hard cap), Checking (the
 * main bank balance, a soft cap that rises with earned income) and Savings (unlimited, protected, unlocked by a
 * milestone). Every movement goes through the {@link Ledger}; this class decides which account a payout or a purchase
 * uses and how much of it fits, and never silently substitutes one account for another.
 */
public final class Money {
    public enum Route { POCKET, CHECKING }

    /** The outcome of a payout, purchase or transfer: what moved, what did not and why. */
    public record Outcome(boolean ok, long moved, long left, String account, String message) {
        static Outcome no(String why) { return new Outcome(false, 0, 0, null, why); }
    }

    /**
     * A payout that did not fit, kept at its source until there is room for it (GDD 4.2 overflow). A wage claim keeps
     * its gross: what is still owed, what has been settled and the tax already withheld on it, so settling it in parts
     * withholds exactly what settling it whole would have (GDD 2.1.5).
     */
    public static final class Claim {
        public final long resident; public final String source, reason; public final Route route; public long amount;
        public final long event;
        public boolean wage; public long settled, taxed, base;
        public Claim(long resident, String source, long amount, Route route, String reason, long event) { this.resident = resident; this.source = source; this.amount = amount; this.route = route; this.reason = reason; this.event = event; }
        static Claim wage(long resident, String source, long base, long gross, Route route, String reason, long event) { Claim c = new Claim(resident, source, gross, route, reason, event); c.wage = true; c.base = base; return c; }
    }
    /** One wage as the worker's Finances show it (GDD 2.1.5): base, Union adjustment, gross, tax withheld, net, and what is still owed. */
    public record WageReceipt(double minute, String reason, long base, long union, long gross, long tax, long net, long owed) {
        public String status() { return owed == 0 ? "paid" : net == 0 ? "owed $" + owed : "part paid, $" + owed + " owed"; }
    }
    /** The player's recent wage receipts, newest last; and the taxes they have paid (withheld and at the till). */
    public final List<WageReceipt> receipts = new ArrayList<>();
    public long taxWithheld, salesTaxPaid;
    /** A wage's settlement: the gross owed, the part settled now, the tax withheld on it, the net credited, and what is still owed. */
    public record Wage(boolean ok, long gross, long settled, long tax, long net, long unpaid, String message) {}

    public final Ledger ledger;
    /** Income and sales tax, the treasury and the public budgets (GDD 2.1.5). */
    public final Tax tax;
    public final long pocketMax, threshold, savingsUnlockChecking, deathFee, arrestFee;
    private final long[][] tiers;
    private final Map<Long, Long> earned = new HashMap<>();
    private final Set<Long> savingsOpen = new HashSet<>(), rented = new HashSet<>();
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
        savingsUnlockChecking = Data.lng(m, "savingsUnlockChecking", 5000);
        deathFee = Data.lng(m, "deathFee", 100); arrestFee = Data.lng(m, "arrestFee", 150);
        List<Object> t = Data.raw(m, "checkingTiers");
        tiers = new long[t.size()][];
        for (int i = 0; i < t.size(); i++) { List<?> row = (List<?>) t.get(i); tiers[i] = new long[]{((Number) row.get(0)).longValue(), ((Number) row.get(1)).longValue()}; }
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
    /** The first residential rental done (one of the Savings milestone's two conditions). */
    public void rentedOnce(long r) { rented.add(r); checkSavings(r); }
    public boolean hasRented(long r) { return rented.contains(r); }
    /** Checking's soft cap now: the highest tier whose earned-income gate the resident has passed. */
    public long checkingCap(long r) { long cap = tiers[0][1]; long e = earned(r); for (long[] t : tiers) if (e >= t[0]) cap = t[1]; return cap; }
    public long finalCheckingCap() { return tiers[tiers.length - 1][1]; }
    public long tierGate(int i) { return tiers[Math.max(0, Math.min(tiers.length - 1, i))][0]; }

    private void checkSavings(long r) {
        if (!savingsOpen.contains(r) && rented.contains(r) && checkingOf(r) >= savingsUnlockChecking) {
            savingsOpen.add(r);
            if (r == playerId) notice.accept("Savings unlocked: protected long-term storage is now open at any ATM.");
        }
    }

    // ------------------------------------------------------------------ income
    /**
     * Pays a resident from a source account into the declared route. What fits is credited; the rest stays at its source
     * as a claim (never silently moved to the other account or lost). Counts as earned income unless told otherwise.
     */
    public Outcome pay(String source, long r, long amount, Route route, String reason, long event, boolean earnedIncome) {
        if (amount <= 0) return Outcome.no("Nothing to pay.");
        if (event > 0 && ledger.applied(event)) return Outcome.no("That payment was already made.");
        String to = route == Route.POCKET ? pocket(r) : checking(r);
        long room = route == Route.POCKET ? pocketMax - pocketOf(r) : Math.max(0, checkingCap(r) - checkingOf(r));
        long credit = Math.min(amount, Math.max(0, room));
        if (!ledger.has(source)) return Outcome.no("No such payer.");
        Ledger.Account src = ledger.get(source);
        if (!src.external && src.balance() < credit) return Outcome.no(src.label + " cannot pay (it has $" + src.balance() + ").");
        if (credit > 0 && !ledger.transfer(source, to, credit, reason, event)) return Outcome.no(ledger.lastRefusal);
        if (earnedIncome && credit > 0) earned.merge(r, credit, Long::sum);
        long left = amount - credit;
        if (left > 0) claims.add(new Claim(r, source, left, route, reason, event));
        checkSavings(r);
        String acct = route == Route.POCKET ? "Pocket Cash" : "Checking";
        String msg = left > 0 ? "+$" + credit + " " + acct + " (" + reason + "). $" + left + " could not fit (" + acct + " " + (route == Route.POCKET ? "holds at most $" + pocketMax : "is at its $" + checkingCap(r) + " limit") + ") and waits at the payer."
                : "+$" + credit + " " + acct + " (" + reason + ")";
        if (r == playerId) notice.accept(msg);
        return new Outcome(true, credit, left, to, msg);
    }

    private long room(long r, Route route) { return route == Route.POCKET ? pocketMax - pocketOf(r) : Math.max(0, checkingCap(r) - checkingOf(r)); }

    /**
     * Pays a legitimate wage (GDD 2.1.5): the employer funds the gross, the worker receives the gross less 6% income tax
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
        String acct = route == Route.POCKET ? "Pocket Cash" : "Checking";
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
        checkSavings(c.resident);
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
            long room = c.route == Route.POCKET ? pocketMax - pocketOf(r) : Math.max(0, checkingCap(r) - checkingOf(r));
            long take = Math.min(room, c.amount);
            if (take <= 0) continue;
            Ledger.Account src = ledger.get(c.source);
            if (src == null || !src.external && src.balance() < take) continue;
            if (!ledger.transfer(c.source, c.route == Route.POCKET ? pocket(r) : checking(r), take, "claim: " + c.reason, ledger.newEvent())) continue;
            earned.merge(r, take, Long::sum);
            c.amount -= take; got += take;
            if (c.amount <= 0) claims.remove(c);
        }
        if (got > 0 && r == playerId) notice.accept("+$" + got + " collected from payments that were waiting for room.");
        checkSavings(r);
        return got;
    }
    public long claimsOf(long r) { long t = 0; for (Claim c : claims) if (c.resident == r) t += c.amount; return t; }

    // ------------------------------------------------------------------ spending
    /** Which account a personal purchase of this total uses: Pocket Cash below the threshold, Checking at or above it. */
    public Route routeFor(long total) { return total >= threshold ? Route.CHECKING : Route.POCKET; }

    /** A personal purchase: the whole total from the routed account to the seller, or nothing (no substitution). */
    public Outcome purchase(long r, String seller, long total, String what, long event) {
        if (total <= 0) return Outcome.no("Nothing to pay.");
        Route route = routeFor(total);
        String from = route == Route.POCKET ? pocket(r) : checking(r);
        long have = ledger.balance(from);
        String acct = route == Route.POCKET ? "Pocket Cash" : "Checking";
        if (have < total) {
            String other = route == Route.POCKET ? "Purchases under $" + threshold + " use Pocket Cash: withdraw at an ATM first." : "Purchases of $" + threshold + " or more use Checking: deposit at an ATM first.";
            return Outcome.no("Not enough " + acct + " for " + what + " ($" + total + "; you have $" + have + "). " + other);
        }
        if (!ledger.transfer(from, seller, total, "purchase: " + what, event)) return Outcome.no(ledger.lastRefusal);
        String msg = "-$" + total + " " + acct + " for " + what + " ($" + ledger.balance(from) + " left)";
        if (r == playerId) notice.accept(msg);
        return new Outcome(true, total, 0, from, msg);
    }

    /**
     * A lawful retail purchase (GDD 2.1.5): 3% sales tax added to the subtotal, the payment account chosen by the final
     * total, the seller paid the subtotal and the treasury the tax - all of it, or nothing.
     */
    public Outcome retail(long r, String seller, long subtotal, String what, long event) {
        if (subtotal <= 0) return Outcome.no("Nothing to pay.");
        long t = tax.sales(subtotal), total = subtotal + t;
        Route route = routeFor(total);
        String from = route == Route.POCKET ? pocket(r) : checking(r);
        long have = ledger.balance(from);
        String acct = route == Route.POCKET ? "Pocket Cash" : "Checking";
        if (have < total) {
            String other = route == Route.POCKET ? "Purchases under $" + threshold + " use Pocket Cash: withdraw at an ATM first." : "Purchases of $" + threshold + " or more use Checking: deposit at an ATM first.";
            return Outcome.no("Not enough " + acct + " for " + what + " ($" + total + " with $" + t + " tax; you have $" + have + "). " + other);
        }
        if (!ledger.transfer(from, seller, subtotal, "purchase: " + what, event)) return Outcome.no(ledger.lastRefusal);
        if (t > 0) { ledger.transfer(from, Tax.TREASURY, t, "sales tax: " + what, ledger.newEvent()); tax.collected("sales", what, subtotal, t); if (r == playerId) salesTaxPaid += t; }
        String msg = "-$" + total + " " + acct + " for " + what + " ($" + subtotal + " + $" + t + " tax, $" + ledger.balance(from) + " left)";
        if (r == playerId) notice.accept(msg);
        return new Outcome(true, total, 0, from, msg);
    }

    /** A fee charged to Checking (death recovery, arrest): what is there, never below zero, never from Savings. */
    public long fee(long r, String to, long amount, String reason, long event) {
        long take = Math.min(amount, checkingOf(r));
        if (take > 0) ledger.transfer(checking(r), to, take, reason, event);
        return take;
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

    // ------------------------------------------------------------------ the ATM
    public Outcome deposit(long r, long amount) {
        if (amount <= 0) return Outcome.no("Enter an amount.");
        if (pocketOf(r) < amount) return Outcome.no("You only carry $" + pocketOf(r) + ".");
        long room = Math.max(0, checkingCap(r) - checkingOf(r));
        if (amount > room) return Outcome.no("Checking is limited to $" + checkingCap(r) + ": you can deposit at most $" + room + ".");
        ledger.transfer(pocket(r), checking(r), amount, "ATM deposit", ledger.newEvent());
        checkSavings(r);
        if (deposited != null) deposited.accept(r, amount);
        return new Outcome(true, amount, 0, checking(r), "Deposited $" + amount + " into Checking.");
    }
    public Outcome withdraw(long r, long amount) {
        if (amount <= 0) return Outcome.no("Enter an amount.");
        if (checkingOf(r) < amount) return Outcome.no("Checking holds $" + checkingOf(r) + ".");
        long room = pocketMax - pocketOf(r);
        if (amount > room) return Outcome.no("You can carry at most $" + pocketMax + " in cash: you can withdraw at most $" + room + ".");
        ledger.transfer(checking(r), pocket(r), amount, "ATM withdrawal", ledger.newEvent());
        return new Outcome(true, amount, 0, pocket(r), "Withdrew $" + amount + " in cash.");
    }
    public Outcome toSavings(long r, long amount) {
        if (!savingsUnlocked(r)) return Outcome.no("Savings opens after your first home rental and a Checking balance of $" + savingsUnlockChecking + ".");
        if (amount <= 0) return Outcome.no("Enter an amount.");
        if (checkingOf(r) < amount) return Outcome.no("Checking holds $" + checkingOf(r) + ".");
        ledger.transfer(checking(r), savings(r), amount, "to Savings", ledger.newEvent());
        return new Outcome(true, amount, 0, savings(r), "Moved $" + amount + " into Savings.");
    }
    public Outcome fromSavings(long r, long amount) {
        if (!savingsUnlocked(r)) return Outcome.no("Savings is not open yet.");
        if (amount <= 0) return Outcome.no("Enter an amount.");
        if (savingsOf(r) < amount) return Outcome.no("Savings holds $" + savingsOf(r) + ".");
        long room = Math.max(0, checkingCap(r) - checkingOf(r));
        if (amount > room) return Outcome.no("Checking is limited to $" + checkingCap(r) + ": you can move at most $" + room + " out of Savings now.");
        ledger.transfer(savings(r), checking(r), amount, "from Savings", ledger.newEvent());
        return new Outcome(true, amount, 0, checking(r), "Moved $" + amount + " from Savings into Checking.");
    }

    /** A developer fixture: seeds earned income (to test the Checking tiers) - never used by play. */
    public void fixtureEarned(long r, long amount) { earned.put(r, amount); checkSavings(r); }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> e = new LinkedHashMap<>(); earned.forEach((k, v) -> e.put(String.valueOf(k), v));
        m.put("earned", e);
        m.put("savings", new ArrayList<>(savingsOpen));
        m.put("rented", new ArrayList<>(rented));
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
        earned.clear(); savingsOpen.clear(); rented.clear(); claims.clear();
        ((Map<String, Object>) m.getOrDefault("earned", Map.of())).forEach((k, v) -> earned.put(Long.parseLong(k), ((Number) v).longValue()));
        for (Object o : (List<Object>) m.getOrDefault("savings", List.of())) savingsOpen.add(((Number) o).longValue());
        for (Object o : (List<Object>) m.getOrDefault("rented", List.of())) rented.add(((Number) o).longValue());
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
