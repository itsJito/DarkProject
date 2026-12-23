package dark.econ;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every dollar in DevCity, in one atomic ledger: residents' Pocket Cash, Checking and Savings, every
 * business's till and bank, the treasuries and payrolls - and the declared external accounts money enters and leaves the
 * island by (the starting fixture, outside payroll and contracts, import suppliers, losses). A transfer either moves the
 * whole amount or nothing; no internal account ever goes negative; every movement is logged with its origin, destination,
 * amount, reason and event id; an event id applied once is never applied again (a reload or a repeat cannot pay twice).
 * The internal balances always reconcile against the external flows ({@link #reconcile}).
 */
public final class Ledger {
    /** One account: internal (a balance that must stay at or above zero) or external (a declared source or sink). */
    public static final class Account {
        public final String id, label;
        public final long owner;
        public final boolean external;
        long balance;
        Account(String id, String label, long owner, boolean external) { this.id = id; this.label = label; this.owner = owner; this.external = external; }
        public long balance() { return balance; }
        /** Every dollar that's been through it since the game started. */
        public transient long turnover;
        @Override public String toString() { return label + " $" + balance; }
    }

    /** One movement of money. */
    public record Entry(long event, double minute, String from, String to, long amount, String reason) {}

    private final Map<String, Account> accounts = new LinkedHashMap<>();
    private final List<Entry> log = new ArrayList<>();
    private final Set<Long> applied = new HashSet<>();
    /** What has come in from (and gone out to) each external account, all game long. */
    private final Map<String, Long> externalOut = new HashMap<>(), externalIn = new HashMap<>();
    public long transfers, refused;
    public String lastRefusal = "";
    /** The game clock (minutes) for the log. */
    public java.util.function.DoubleSupplier clock = () -> 0;
    private long nextEvent = 1;

    /** Opens (or finds) an internal account. */
    public Account open(String id, String label, long owner) {
        return accounts.computeIfAbsent(id, k -> new Account(id, label, owner, false));
    }
    /** Opens (or finds) a declared external account (a source or sink of the island's money). */
    public Account external(String id, String label) {
        return accounts.computeIfAbsent(id, k -> new Account(id, label, 0, true));
    }
    public Account get(String id) { return accounts.get(id); }
    public boolean has(String id) { return accounts.containsKey(id); }
    public long balance(String id) { Account a = accounts.get(id); return a == null ? 0 : a.balance; }
    public java.util.Collection<Account> accounts() { return accounts.values(); }
    public List<Entry> log() { return log; }
    /** A fresh event id for a movement that is not tied to a game event already. */
    public long newEvent() { return -(nextEvent++); }

    /**
     * Moves an amount from one account to another, whole or not at all. Refused (false, with {@link #lastRefusal}) when
     * an account is unknown, the amount is not positive, the source is internal and short of it, or the event was
     * applied already.
     */
    public boolean transfer(String from, String to, long amount, String reason, long event) {
        Account a = accounts.get(from), b = accounts.get(to);
        String why = a == null || b == null ? "no such account (" + (a == null ? from : to) + ")"
                : amount <= 0 ? "nothing to move"
                : event > 0 && applied.contains(event) ? "already applied"
                : !a.external && a.balance < amount ? a.label + " has $" + a.balance + " of $" + amount
                : a == b ? "the same account"
                : !b.external && b.balance > Long.MAX_VALUE - amount ? "destination balance overflow"
                : a.external && externalOut.getOrDefault(a.id, 0L) > Long.MAX_VALUE - amount ? "external outflow overflow"
                : b.external && externalIn.getOrDefault(b.id, 0L) > Long.MAX_VALUE - amount ? "external inflow overflow" : null;
        if (why != null) { refused++; lastRefusal = why; return false; }
        a.turnover += amount; b.turnover += amount;
        if (!a.external) a.balance -= amount; else externalOut.merge(a.id, amount, Long::sum);
        if (!b.external) b.balance += amount; else externalIn.merge(b.id, amount, Long::sum);
        if (event > 0) applied.add(event);
        log.add(new Entry(event, clock.getAsDouble(), from, to, amount, reason));
        if (log.size() > 20000) log.subList(0, 5000).clear();
        transfers++;
        return true;
    }
    public boolean applied(long event) { return applied.contains(event); }

    /** Every internal balance summed. */
    public long internalTotal() { long t = 0; for (Account a : accounts.values()) if (!a.external) t += a.balance; return t; }
    /** What has come onto the island from outside, less what has left it. */
    public long netExternal() {
        long t = 0;
        for (long v : externalOut.values()) t += v;
        for (long v : externalIn.values()) t -= v;
        return t;
    }
    /** Everything that ever came in from outside, and everything that left. */
    public long poured() { long t = 0; for (long v : externalOut.values()) t += v; return t; }
    public long drained() { long t = 0; for (long v : externalIn.values()) t += v; return t; }
    public long externalOut(String id) { return externalOut.getOrDefault(id, 0L); }
    public long externalIn(String id) { return externalIn.getOrDefault(id, 0L); }
    /** Null when every internal balance is non-negative and the internal total equals the net external flow; else what is wrong. */
    public String reconcile() {
        for (Account a : accounts.values()) if (!a.external && a.balance < 0) return a.label + " is negative ($" + a.balance + ")";
        long in = internalTotal(), net = netExternal();
        return in == net ? null : "internal $" + in + " but external flows net $" + net;
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> accs = new ArrayList<>();
        for (Account a : accounts.values()) accs.add(List.of(a.id, a.label, a.owner, a.external, a.balance));
        m.put("accounts", accs);
        m.put("out", new LinkedHashMap<>(externalOut));
        m.put("in", new LinkedHashMap<>(externalIn));
        m.put("applied", new ArrayList<>(applied));
        m.put("next", nextEvent);
        List<Object> recent = new ArrayList<>();
        for (int i = Math.max(0, log.size() - 400); i < log.size(); i++) { Entry e = log.get(i); recent.add(List.of(e.event, e.minute, e.from, e.to, e.amount, e.reason)); }
        m.put("log", recent);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        accounts.clear(); externalOut.clear(); externalIn.clear(); applied.clear(); log.clear();
        for (Object o : (List<Object>) m.getOrDefault("accounts", List.of())) {
            List<Object> l = (List<Object>) o;
            Account a = new Account((String) l.get(0), (String) l.get(1), ((Number) l.get(2)).longValue(), (Boolean) l.get(3));
            a.balance = ((Number) l.get(4)).longValue();
            accounts.put(a.id, a);
        }
        ((Map<String, Object>) m.getOrDefault("out", Map.of())).forEach((k, v) -> externalOut.put(k, ((Number) v).longValue()));
        ((Map<String, Object>) m.getOrDefault("in", Map.of())).forEach((k, v) -> externalIn.put(k, ((Number) v).longValue()));
        for (Object o : (List<Object>) m.getOrDefault("applied", List.of())) applied.add(((Number) o).longValue());
        nextEvent = ((Number) m.getOrDefault("next", 1)).longValue();
        for (Object o : (List<Object>) m.getOrDefault("log", List.of())) {
            List<Object> l = (List<Object>) o;
            log.add(new Entry(((Number) l.get(0)).longValue(), ((Number) l.get(1)).doubleValue(), (String) l.get(2), (String) l.get(3), ((Number) l.get(4)).longValue(), (String) l.get(5)));
        }
    }
}
