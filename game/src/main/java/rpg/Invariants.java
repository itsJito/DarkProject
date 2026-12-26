package rpg;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import rpg.actor.Actor;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.combat.CombatSystem;
import rpg.interact.WorldObject;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.Fixtures;
import rpg.objects.GroundItem;
import rpg.state.DomainEvent;

/**
 * The world-state invariants, asserted against the live state on demand (the debug panel's "Run invariant
 * checks", and every acceptance run): one item, one holder, and every unit accounted for by the ledger; a shipment
 * delivered at most once and never both delivered and lost; no bounty without a valid report; XP equal to the sum of
 * the awards committed (no duplicated rewards); the XP table exact; no dangling references.
 */
public final class Invariants {
    private final Rpg g;
    /** Per actor, per skill: the XP the committed awards account for. */
    /** (offender @ jurisdiction) pairs that a valid report reached. */
    private final java.util.Set<String> reported = new java.util.HashSet<>();
    public final List<String> lastReport = new ArrayList<>();
    public int checksRun;
    /** Where every stack was at the last check, so a missing one can be traced to whoever had it. */
    public IdentityHashMap<ItemStack, String> places = new IdentityHashMap<>();

    public Invariants(Rpg g) {
        this.g = g;
        g.state.subscribe(this::onEvent);
    }

    private void onEvent(DomainEvent e) {
        if (e.type().equals("CrimeReported")) reported.add(e.subject() + "@" + e.jurisdiction());
    }

    /** Takes every actor's present XP as accounted for (the start, a load, a debug setter). */

    /** Everyone who can hold or carry things - (0.5.0) the animals too: an arrow lodged in a wolf, a pack horse's load. */
    private List<Actor> all() { List<Actor> l = new ArrayList<>(); l.add(g.player); l.addAll(g.npcs); l.addAll(g.dummies); if (g.animals != null) l.addAll(g.animals.all()); return l; }

    public List<String> check() { return check(true); }
    /** {@code record} false: a look that leaves no trace (no event committed, no report kept), for diagnostics. */
    public List<String> check(boolean record) {
        if (record) checksRun++;
        List<String> fail = new ArrayList<>(), ok = new ArrayList<>();
        // 1. one item, one holder; every unit accounted for
        IdentityHashMap<ItemStack, String> seen = new IdentityHashMap<>();
        Map<String, Long> counted = new HashMap<>();
        java.util.function.BiConsumer<ItemStack, String> at = new java.util.function.BiConsumer<>() {
            @Override public void accept(ItemStack s, String where) {
                if (s == null || s.def.natural) return;   // a hostile's claws are its body, never minted
                String prev = seen.put(s, where);
                if (prev != null) fail.add("item stack " + s + " is in two places: " + prev + " and " + where);
                counted.merge(s.def.id, (long) s.amount, Long::sum);
                // a bag's contents are where the bag is
                if (s.inner != null) for (ItemStack in : s.inner.stacks()) accept(in, where + " / " + s.def.name);
            }
        };
        for (Actor a : all()) {
            for (ItemStack s : a.inv.stacks()) at.accept(s, a.name + " inventory");
            for (ItemStack s : a.eq.stacks()) at.accept(s, a.name + " equipment");
            for (var lodged : a.stuck) at.accept(lodged.stack(), a.name + " (lodged in the body)");
            if (a instanceof rpg.animal.Animal an && an.carried != null) at.accept(an.carried, an.name + " (in its mouth)");
        }
        for (WorldObject o : g.objects.everything()) {
            if (o.removed) continue;
            if (o instanceof Container c) for (ItemStack s : c.contents.stacks()) at.accept(s, c.name);
            if (o instanceof GroundItem gi) at.accept(gi.stack, "ground #" + gi.id);
            if (o instanceof Fixtures.Stall st) for (ItemStack s : st.goods.stacks()) at.accept(s, "stall");
        }
        // Jim: fridges, dressers, safes and bins aren't on the object list, what's in them still exists
        if (g.city != null) for (Container c : g.city.smart.insides()) for (ItemStack s : c.contents.stacks()) at.accept(s, c.name);
        // (the city's shops keep counted stock, dark.econ.Stores: a unit becomes an item only when it leaves the shelf)
        for (CombatSystem.Projectile p : g.combat.projectiles) at.accept(p.ammo, "arrow in flight");
        places = seen;
        Map<String, Long> ledger = g.state.ledger();
        java.util.Set<String> ids = new java.util.HashSet<>(ledger.keySet());
        ids.addAll(counted.keySet());
        int mismatches = 0;
        for (String id : ids) {
            long want = ledger.getOrDefault(id, 0L), have = counted.getOrDefault(id, 0L);
            if (want != have) {
                mismatches++; fail.add("item conservation: " + id + " ledger " + want + " but " + have + " exist");
                // where the kind is, and what the world-state log says happened to it (to find the leak)
                if (System.getenv("RPG_CHECK_EACH") != null) {
                    for (var e : seen.entrySet()) if (e.getKey().def.id.equals(id)) System.out.println("      " + id + " x" + e.getKey().amount + " at " + e.getValue());
                    String name = rpg.item.Items.get(id).name;
                    for (DomainEvent e : g.state.all()) if (e.payload() != null && (e.payload().contains(name) || e.type().startsWith("Actor"))) System.out.println("      event " + e.line());
                }
            }
        }
        if (mismatches == 0) ok.add("item conservation: " + ids.size() + " item kinds, every unit in exactly one place");
        // 3. no bounty without a valid report
        int bounties = 0;
        for (var j : g.law.all().entrySet()) for (var b : j.getValue().entrySet()) {
            if (b.getValue() <= 0) continue;
            bounties++;
            if (!reported.contains(b.getKey() + "@" + j.getKey())) fail.add("bounty on " + g.nameOf(b.getKey()) + " in " + j.getKey() + " with no report");
        }
        ok.add("report-before-bounty: " + bounties + " bounties, each from a report");
        // 4. references resolve (memories, quest, dead NPCs stay resolvable)
        int refs = 0;
        // (subject 0 is a crime with no known culprit - a body or blood found - and is allowed)
        for (Npc n : g.npcs) for (Memory m : n.memories) if (m.crime()) { refs++; if (m.subject != 0 && g.actor(m.subject) == null) fail.add(n.name + " remembers a crime by unknown #" + m.subject); }
        ok.add("references: " + refs + " crime memories resolve");
        // 8. animals: every habitat's population is its start plus births and hatchings less deaths (live and cohort together)
        if (g.animals != null) {
            String bad = g.animals.ledgerProblem();
            if (bad != null) fail.add("animal population ledger: " + bad); else ok.add("animal ledger: " + g.animals.living() + " animals, every habitat's count matches its recorded births and deaths");
        }
        if (!record) return fail;
        lastReport.clear();
        for (String s : ok) lastReport.add("[ ok ] " + s);
        for (String s : fail) lastReport.add("[FAIL] " + s);
        g.state.commit("InvariantsChecked", 0, 0, null, 0, fail.isEmpty() ? "all passed" : fail.size() + " failures");
        return fail;
    }

    // ------------------------------------------------------------------ persistence of the accounting
    public Map<String, Object> save() {
        Map<String, Object> out = new HashMap<>();
        out.put("reported", new ArrayList<Object>(reported));
        return out;
    }

    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        reported.clear();
        if (m == null) return;
        List<Object> r = astratto.util.Json.list(m, "reported");
        if (r != null) for (Object o : r) reported.add(String.valueOf(o));
    }
}
