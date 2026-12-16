package dark.property;

import dark.City;
import dark.Data;
import dark.econ.Money;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;

/**
 * The Bills on owned property (GDD 4.6.6). Each owned lot has a weekly schedule from the time it was acquired; at each due
 * time one invoice is made for that lot and period - its components (electricity, water, waste, routine upkeep, the
 * property service charge) each owed to its own payee, the total fixed by the lot's class, whole dollars, tax-exempt. The
 * payer is told a day before, at the due time, and when the day's grace runs out (then the invoice is flagged overdue -
 * no late fee, no shut-off, no eviction). A new invoice falls due every period whether or not the last was paid. Payment is
 * at the property manager, never remote: a lot's whole outstanding total from Pocket Cash or Checking, every component
 * to its payee, all of it or nothing. A sale stops future invoices to the seller; what was billed stays owed.
 */
public final class Bills {
    public static final class Bill {
        public final String id, lot, unitName; public final long payer; public final double due;
        public final long[] parts; public final String[] payees;
        public boolean paid, overdue; public long receipt; public double paidAt;
        Bill(String id, String lot, String unitName, long payer, double due, long[] parts, String[] payees) {
            this.id = id; this.lot = lot; this.unitName = unitName; this.payer = payer; this.due = due; this.parts = parts; this.payees = payees;
        }
        public long total() { long t = 0; for (long p : parts) t += p; return t; }
    }
    /** One lot's schedule: who it bills, the next due time and period number, and whether the day-ahead notice went out. */
    static final class Schedule { long payer; double next; int period; boolean warned; }

    private final Rpg g;
    private final City city;
    public final double cycle, grace;
    public final List<String> components = new ArrayList<>(), payees = new ArrayList<>();
    public final List<Bill> bills = new ArrayList<>();
    final Map<String, Schedule> schedules = new LinkedHashMap<>();
    public long paidTotal;

    public Bills(Rpg g, City city) {
        this.g = g; this.city = city;
        var p = Data.obj("property");
        cycle = Data.num(p, "billCycleDays", 7) * 1440; grace = Data.num(p, "billGraceDays", 1) * 1440;
        for (Object o : Data.raw(p, "billComponents")) components.add(String.valueOf(o));
        for (Object o : Data.raw(p, "billPayees")) payees.add(String.valueOf(o));
    }

    /** The components of one period's bill for a lot class (the GDD's table, from data). */
    public long[] parts(String lotClass) {
        List<Object> l = Data.raw(Data.obj(Data.obj("property"), "lotClasses"), lotClass);
        long[] out = new long[components.size()];
        for (int i = 0; i < out.length && i < l.size(); i++) out[i] = ((Number) l.get(i)).longValue();
        return out;
    }
    public long periodTotal(String lotClass) { long t = 0; for (long v : parts(lotClass)) t += v; return t; }

    /** A lot changes hands to its new owner: the schedule starts afresh from now. */
    public void acquired(Leases.Unit u) {
        Schedule s = new Schedule(); s.payer = u.owner; s.next = g.state.minutes + cycle; s.period = 1;
        schedules.put(u.id, s);
    }
    /** A lot is sold: nothing further is billed to the old owner; their invoices stand. */
    public void transferred(Leases.Unit u) { schedules.remove(u.id); }

    public List<Bill> unpaid(String lot) { List<Bill> l = new ArrayList<>(); for (Bill b : bills) if (!b.paid && (lot == null || b.lot.equals(lot))) l.add(b); return l; }
    public long outstanding(long payer, String lot) { long t = 0; for (Bill b : bills) if (!b.paid && b.payer == payer && (lot == null || b.lot.equals(lot))) t += b.total(); return t; }
    /** When a lot's next invoice falls due (-1 if it is not billed). */
    public double nextDue(String lot) { Schedule s = schedules.get(lot); return s == null ? -1 : s.next; }

    public void update() {
        double now = g.state.minutes;
        for (var e : schedules.entrySet()) {
            Schedule s = e.getValue();
            Leases.Unit u = city.leases.unit(e.getKey());
            if (u == null) continue;
            if (!s.warned && now >= s.next - 1440 && now < s.next) {
                s.warned = true;
                tell(s.payer, "Bills for " + u.name + " ($" + periodTotal(u.lot) + ") are due tomorrow. Pay them with the property manager.");
            }
            // one invoice per period, made once at its due time (a long absence makes each missed period's invoice)
            while (now >= s.next) {
                String id = u.id + ":" + s.period;
                if (bills.stream().noneMatch(b -> b.id.equals(id))) {
                    Bill b = new Bill(id, u.id, u.name, s.payer, s.next, parts(u.lot), payees.toArray(new String[0]));
                    bills.add(b);
                    g.state.commit("BillDue", s.payer, 0, DevCity.CITY, 0, u.name + " $" + b.total() + " (period " + s.period + ")");
                    tell(s.payer, "Bills for " + u.name + " are due: $" + b.total() + ". Pay them with the property manager.");
                }
                s.next += cycle; s.period++; s.warned = false;
            }
        }
        for (Bill b : bills) if (!b.paid && !b.overdue && now >= b.due + grace) {
            b.overdue = true;
            g.state.commit("BillOverdue", b.payer, 0, DevCity.CITY, 0, b.unitName + " $" + b.total());
            tell(b.payer, "Bills for " + b.unitName + " are overdue ($" + b.total() + "). They stay owed until paid.");
        }
    }
    private void tell(long payer, String text) {
        if (payer != city.me) return;
        city.notices.post(text);
        city.phone.message("bills:" + text.hashCode() + ":" + (long) g.state.minutes, city.phone.residentName("landlord", "Property manager"), text);
    }

    /**
     * Pays every unpaid invoice on one lot, from the account chosen: the balance is checked first, then each component goes
     * to its payee under one event and the invoices are marked paid with that receipt. Nothing partial, nothing remote.
     */
    public String pay(long payer, String lot, Money.Route route) {
        List<Bill> due = new ArrayList<>();
        for (Bill b : bills) if (!b.paid && b.payer == payer && b.lot.equals(lot)) due.add(b);
        if (due.isEmpty()) return "Nothing is owed on that property.";
        long total = 0; for (Bill b : due) total += b.total();
        String from = route == Money.Route.POCKET ? Money.pocket(payer) : Money.checking(payer);
        String acct = route == Money.Route.POCKET ? "Pocket Cash" : "Checking";
        if (!city.ledger.has(from)) return "You have no " + acct + " account.";
        if (city.ledger.balance(from) < total) return "Not enough " + acct + " for the Bills ($" + total + "; you have $" + city.ledger.balance(from) + ").";
        for (Bill b : due) for (String p : b.payees) if (!city.ledger.has(p)) return "A payee for these Bills isn't taking payments right now.";
        long ev = city.ledger.newEvent();
        for (Bill b : due) for (int i = 0; i < b.parts.length; i++) if (b.parts[i] > 0)
            city.ledger.transfer(from, b.payees[i], b.parts[i], "bills: " + components.get(i).toLowerCase() + ", " + b.unitName, ev);
        for (Bill b : due) { b.paid = true; b.receipt = ev; b.paidAt = g.state.minutes; }
        paidTotal += total;
        g.state.commit("BillsPaid", payer, 0, DevCity.CITY, ev, due.get(0).unitName + " $" + total + " (" + due.size() + " invoice" + (due.size() == 1 ? "" : "s") + ")");
        return null;
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> bs = new ArrayList<>();
        for (Bill b : bills) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id", b.id); d.put("lot", b.lot); d.put("name", b.unitName); d.put("payer", b.payer); d.put("due", b.due);
            List<Object> parts = new ArrayList<>(); for (long p : b.parts) parts.add(p); d.put("parts", parts);
            d.put("payees", new ArrayList<>(List.of(b.payees)));
            d.put("paid", b.paid); d.put("overdue", b.overdue); d.put("receipt", b.receipt); d.put("paidAt", b.paidAt);
            bs.add(d);
        }
        m.put("bills", bs);
        Map<String, Object> ss = new LinkedHashMap<>();
        for (var e : schedules.entrySet()) ss.put(e.getKey(), List.of(e.getValue().payer, e.getValue().next, e.getValue().period, e.getValue().warned));
        m.put("schedules", ss);
        m.put("paid", paidTotal);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        bills.clear(); schedules.clear();
        for (Object o : (List<Object>) m.getOrDefault("bills", List.of())) {
            Map<String, Object> d = (Map<String, Object>) o;
            List<Object> pl = (List<Object>) d.getOrDefault("parts", List.of());
            long[] parts = new long[pl.size()]; for (int i = 0; i < parts.length; i++) parts[i] = ((Number) pl.get(i)).longValue();
            List<Object> py = (List<Object>) d.getOrDefault("payees", List.of());
            String[] pay = new String[py.size()]; for (int i = 0; i < pay.length; i++) pay[i] = String.valueOf(py.get(i));
            Bill b = new Bill(Data.str(d, "id", "?"), Data.str(d, "lot", "?"), Data.str(d, "name", "?"), Data.lng(d, "payer", 0), Data.num(d, "due", 0), parts, pay);
            b.paid = Data.bool(d, "paid", false); b.overdue = Data.bool(d, "overdue", false); b.receipt = Data.lng(d, "receipt", 0); b.paidAt = Data.num(d, "paidAt", 0);
            bills.add(b);
        }
        for (var e : ((Map<String, Object>) m.getOrDefault("schedules", Map.of())).entrySet()) {
            List<Object> l = (List<Object>) e.getValue();
            Schedule s = new Schedule(); s.payer = ((Number) l.get(0)).longValue(); s.next = ((Number) l.get(1)).doubleValue(); s.period = ((Number) l.get(2)).intValue(); s.warned = (Boolean) l.get(3);
            schedules.put(e.getKey(), s);
        }
        paidTotal = Data.lng(m, "paid", 0);
    }
}
