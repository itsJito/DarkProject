package dark.econ;

import dark.Data;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DevCity's public finance: the canonical 6% income tax withheld from legitimate wages and 3% sales tax on
 * lawful retail, both rounded half up to the whole dollar; the government treasury that receives them, together with
 * fines and public fees; the recorded allocation of tax receipts to the police (70%) and civic services (the rest, the
 * hospital and custody) at each day's settlement; and the declared outside appropriations that keep essential services
 * funded when local receipts fall short. Collection is always a real ledger posting - nothing is deducted from a
 * displayed balance - so the total money supply never changes by being taxed.
 */
public final class Tax {
    public static final String TREASURY = "gov:treasury", POLICE = "pub:police", CIVIC = "pub:clinic", OUTSIDE = "ext:appropriation";

    /** One assessment: what was taxed, how much, from where (an earned wage segment or a retail sale). */
    public record Assessment(long id, String kind, String source, long taxable, long tax, double minute) {}
    /** One recorded budget allocation or outside appropriation. */
    public record Allocation(double minute, String kind, String to, long amount, String reason) {}

    private final Ledger ledger;
    /** Basis points: income 600 (6%), sales 300 (3%), the police share of tax receipts 7000 (70%). */
    public final int incomeBp, salesBp, policeBp;
    /** The policy version recorded with every assessment. */
    public final String policy;
    /** The operating floor each essential budget is kept at by outside appropriation, and the most appropriated a day. */
    public final long policeFloor, civicFloor, dailyAppropriation;
    /** Tax receipts in the treasury not yet apportioned, with the assessments they came from. */
    public long unallocated;
    public final List<Long> pending = new ArrayList<>();
    public long incomeCollected, salesCollected, allocatedPolice, allocatedCivic, appropriated, fines;
    public final List<Assessment> assessments = new ArrayList<>();
    public final List<Allocation> allocations = new ArrayList<>();
    private long nextId = 1;
    public java.util.function.DoubleSupplier clock = () -> 0;

    public Tax(Ledger ledger) {
        this.ledger = ledger;
        var m = Data.obj("tax");
        incomeBp = (int) Data.lng(m, "incomeBasisPoints", 600);
        salesBp = (int) Data.lng(m, "salesBasisPoints", 300);
        policeBp = (int) Data.lng(m, "policeShareBasisPoints", 7000);
        policy = Data.str(m, "policy", "devcity-2.1.5");
        policeFloor = Data.lng(m, "policeFloor", 2500);
        civicFloor = Data.lng(m, "civicFloor", 2500);
        dailyAppropriation = Data.lng(m, "dailyAppropriation", 3000);
    }

    /** A share of a whole-dollar amount in basis points, rounded half up. */
    public static long share(long amount, int bp) { return amount <= 0 ? 0 : (amount * bp + 5000) / 10000; }
    /** The income tax withheld from a gross wage. */
    public long income(long gross) { return share(gross, incomeBp); }
    /** The sales tax on a taxable pre-tax subtotal. */
    public long sales(long subtotal) { return share(subtotal, salesBp); }
    /** A retail subtotal's final total, tax included (what the $1,000 payment boundary is judged on). */
    public long total(long subtotal) { return subtotal + sales(subtotal); }

    /** Records a tax collected into the treasury (the ledger posting is the caller's, in the same step). */
    public Assessment collected(String kind, String source, long taxable, long tax) {
        Assessment a = new Assessment(nextId++, kind, source, taxable, tax, clock.getAsDouble());
        if (tax > 0) {
            unallocated += tax; pending.add(a.id);
            if (kind.equals("income")) incomeCollected += tax; else salesCollected += tax;
        }
        assessments.add(a);
        if (assessments.size() > 2000) assessments.subList(0, 500).clear();
        return a;
    }
    /** A fine or public fee received by the government (no allocation: it is not a tax receipt, and never an arrest bonus). */
    public void fine(long amount) { fines += amount; }

    /**
     * The day's settlement: apportions the tax receipts collected since the last one, 70% to police operations (half up)
     * and the remainder to civic services, then tops each essential budget up to its operating floor from declared outside
     * appropriations (at most the day's appropriation between them). Returns what it did, for the notices and the log.
     */
    public String settle() {
        StringBuilder out = new StringBuilder();
        long avail = Math.min(unallocated, ledger.balance(TREASURY));
        if (avail > 0) {
            long police = share(avail, policeBp), civic = avail - police;
            if (police > 0 && ledger.transfer(TREASURY, POLICE, police, "tax allocation: police operations (" + pending.size() + " receipts)", ledger.newEvent())) { allocatedPolice += police; record("BudgetAllocated", POLICE, police, "70% of tax receipts"); }
            else police = 0;
            if (civic > 0 && ledger.transfer(TREASURY, CIVIC, civic, "tax allocation: civic services", ledger.newEvent())) { allocatedCivic += civic; record("BudgetAllocated", CIVIC, civic, "30% of tax receipts"); }
            else civic = 0;
            unallocated -= police + civic;
            if (unallocated <= 0) { unallocated = 0; pending.clear(); }
            out.append("Tax receipts of $").append(police + civic).append(" allocated: $").append(police).append(" police, $").append(civic).append(" civic services.");
        }
        long budget = dailyAppropriation;
        for (String[] b : new String[][]{{POLICE, "police operations"}, {CIVIC, "civic services"}}) {
            long floor = b[0].equals(POLICE) ? policeFloor : civicFloor;
            long need = Math.min(budget, Math.max(0, floor - ledger.balance(b[0])));
            if (need > 0 && ledger.transfer(OUTSIDE, b[0], need, "outside appropriation: " + b[1], ledger.newEvent())) {
                appropriated += need; budget -= need; record("PublicFundingReceived", b[0], need, "essential " + b[1] + " (declared outside appropriation)");
                if (out.length() > 0) out.append(' ');
                out.append("$").append(need).append(" appropriated to ").append(b[1]).append('.');
            }
        }
        return out.toString();
    }
    /** The day's public money, posted once whether it's needed or not. Nobody rings up for more because the drawer's empty. */
    public void appropriate(String to, long amount, String what) {
        if (amount > 0 && ledger.transfer(OUTSIDE, to, amount, "outside appropriation: " + what, ledger.newEvent())) { appropriated += amount; record("PublicFundingReceived", to, amount, what + " (scheduled outside appropriation)"); }
    }
    private void record(String kind, String to, long amount, String reason) {
        allocations.add(new Allocation(clock.getAsDouble(), kind, to, amount, reason));
        if (allocations.size() > 500) allocations.subList(0, 100).clear();
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("policy", policy);
        m.put("totals", List.of(unallocated, incomeCollected, salesCollected, allocatedPolice, allocatedCivic, appropriated, fines, nextId));
        m.put("pending", new ArrayList<>(pending));
        List<Object> as = new ArrayList<>();
        for (int i = Math.max(0, assessments.size() - 300); i < assessments.size(); i++) { var a = assessments.get(i); as.add(List.of(a.id, a.kind, a.source, a.taxable, a.tax, a.minute)); }
        m.put("assessments", as);
        List<Object> al = new ArrayList<>();
        for (var a : allocations) al.add(List.of(a.minute, a.kind, a.to, a.amount, a.reason));
        m.put("allocations", al);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        pending.clear(); assessments.clear(); allocations.clear();
        unallocated = incomeCollected = salesCollected = allocatedPolice = allocatedCivic = appropriated = fines = 0;
        if (m == null) return;
        List<Object> t = (List<Object>) m.get("totals");
        if (t != null && t.size() >= 8) {
            unallocated = n(t.get(0)); incomeCollected = n(t.get(1)); salesCollected = n(t.get(2)); allocatedPolice = n(t.get(3));
            allocatedCivic = n(t.get(4)); appropriated = n(t.get(5)); fines = n(t.get(6)); nextId = n(t.get(7));
        }
        for (Object o : (List<Object>) m.getOrDefault("pending", List.of())) pending.add(n(o));
        for (Object o : (List<Object>) m.getOrDefault("assessments", List.of())) {
            List<Object> l = (List<Object>) o;
            assessments.add(new Assessment(n(l.get(0)), (String) l.get(1), (String) l.get(2), n(l.get(3)), n(l.get(4)), ((Number) l.get(5)).doubleValue()));
        }
        for (Object o : (List<Object>) m.getOrDefault("allocations", List.of())) {
            List<Object> l = (List<Object>) o;
            allocations.add(new Allocation(((Number) l.get(0)).doubleValue(), (String) l.get(1), (String) l.get(2), n(l.get(3)), (String) l.get(4)));
        }
    }
    private static long n(Object o) { return ((Number) o).longValue(); }
}
