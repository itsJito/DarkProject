package dark.econ;

import dark.City;
import dark.role.Roles;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * What residents carry (gamefixes: the cash you get from a robbery is the cash they have on them). Every resident has a
 * usual amount of Pocket Cash for who they are - a tourist's holiday money, a Family associate's roll, a vagrant's few
 * coins - drawn once from their id so it is theirs for life. Through the waking day they keep near it the way anyone
 * does: low, they take cash out of their own Checking. Someone with no bank behind them (a visitor, a stranger the
 * street made) came into the city with their savings in hand: that float is declared once, from the households'
 * outside account, and never again; after that their pocket only changes by what happens to it.
 *
 * <p>So whatever is taken from a person - robbed at gunpoint, searched dead on the pavement, a mugger caught by the
 * police - is exactly what the ledger says they had, and it is gone from them until they draw more.
 */
public final class Wallets {
    public static final String HOUSEHOLDS = "ext:households";
    private final Rpg g;
    private final City city;
    /** Who has had their one-time float (their own money brought into the city). */
    final Set<Long> floated = new HashSet<>();
    public long withdrawn, floatedTotal;

    public Wallets(Rpg g, City city) {
        this.g = g; this.city = city;
        city.ledger.external(HOUSEHOLDS, "Residents' own savings (brought into the city)");
    }

    /** The cash a person usually has on them ($, in fives). */
    public long usual(Npc n) {
        long lo, hi;
        Roles.Role role = city.roles.role(n.id);
        String title = n.title == null ? "" : n.title.toLowerCase(Locale.ROOT);
        if (n.role == Npc.Role.VAGRANT || title.contains("vagrant")) { lo = 0; hi = 8; }
        else if (title.contains("tourist") || n.routine != null && n.routine.visitor != null && title.contains("visitor")) { lo = 60; hi = 260; }
        else if (role == Roles.Role.MAFIA || role == Roles.Role.YAKUZA) { lo = 150; hi = 600; }
        else if (role.gang()) { lo = 40; hi = 320; }
        else if (role == Roles.Role.INDEPENDENT_CRIMINAL || n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG) { lo = 20; hi = 180; }
        else if (n.watch()) { lo = 30; hi = 110; }
        else if (n.soldier) { lo = 20; hi = 80; }
        else { lo = 15; hi = 140; }
        double r = g.roll(n.id, 0xCA5L);
        return Math.round((lo + (hi - lo) * r) / 5.0) * 5;
    }

    /** Everyone's pocket brought to their usual cash at the start (their float, or from their Checking). */
    public void seed() { for (Npc n : g.npcs) topUp(n, 1.0f); }
    /** The hour's errands: anyone awake and running low takes cash out. */
    public void hourly() {
        double h = g.state.hourOfDay();
        if (h < 7 || h > 22) return;
        for (Npc n : g.npcs) topUp(n, 0.4f);
    }
    /** Brings a pocket up to their usual cash if it is below {@code below} of it: Checking first, the float once. */
    void topUp(Npc n, float below) {
        if (n.dummy || !n.alive || g.law.inCustody(n) || n.id == city.me || !city.ledger.has(Money.pocket(n.id))) return;
        long want = usual(n), has = city.money.pocketOf(n.id);
        if (want <= 0 || has >= want * below) return;
        long need = want - has;
        long bank = Math.min(need, city.money.checkingOf(n.id));
        if (bank > 0 && city.ledger.transfer(Money.checking(n.id), Money.pocket(n.id), bank, "cash from the bank", city.ledger.newEvent())) { need -= bank; withdrawn += bank; }
        if (need > 0 && floated.add(n.id)) {
            city.ledger.transfer(HOUSEHOLDS, Money.pocket(n.id), need, "their own cash, brought into the city", city.ledger.newEvent());
            floatedTotal += need;
        }
    }

    public Map<String, Object> save() { return Map.of("floated", new ArrayList<>(floated)); }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        floated.clear();
        for (Object o : (List<Object>) m.getOrDefault("floated", List.of())) floated.add(((Number) o).longValue());
    }
}
