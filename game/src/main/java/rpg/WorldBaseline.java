package rpg;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.interact.WorldObject;
import rpg.item.ItemIO;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.Fixtures;
import rpg.objects.GroundItem;

/**
 * The world as it was built, before anybody fucked with it. Taken once when a session's world is ready. A save writes
 * down what differs from this and nothing else; a load puts everything it has no record of back to this.
 */
public final class WorldBaseline {
    /** What somebody was issued: pack, worn gear, training, trade and clothes. */
    public record Person(Map<String, Object> gear, long[] xp, rpg.ai.Profession profession, Map<String, String> outfit) {}

    private final Map<Long, Map<String, Object>> fixtures = new HashMap<>();
    private final Map<Long, Person> people = new HashMap<>();

    static WorldBaseline of(Rpg g) {
        WorldBaseline b = new WorldBaseline();
        for (WorldObject o : g.objects.everything()) if (Ids.fixture(o.id)) b.fixtures.put(o.id, o.save());
        for (Npc n : g.npcs) b.people.put(n.id, new Person(gear(n), n.skills.raw().clone(), n.profession, g.city.wardrobe.outfit(n.id)));
        return b;
    }

    public Person person(long id) { return people.get(id); }
    public Map<String, Object> fixture(long id) { return fixtures.get(id); }

    /** Everything on somebody that the item ledger counts. */
    public static Map<String, Object> gear(Actor a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("inv", ItemIO.inventory(a.inv)); m.put("invW", a.inv.w);
        m.put("eq", ItemIO.equipment(a.eq));
        if (!a.stuck.isEmpty()) m.put("lodged", ItemIO.lodged(a.stuck));
        return m;
    }

    // ------------------------------------------------------------------ counting units, by the same rules Invariants uses
    public static void count(Actor a, Map<String, Long> into) {
        for (ItemStack s : a.inv.stacks()) count(s, into);
        for (ItemStack s : a.eq.stacks()) count(s, into);
        for (var lodged : a.stuck) count(lodged.stack(), into);
    }
    public static void count(WorldObject o, Map<String, Long> into) {
        if (o.removed) return;
        if (o instanceof Container c) for (ItemStack s : c.contents.stacks()) count(s, into);
        if (o instanceof GroundItem gi) count(gi.stack, into);
        if (o instanceof Fixtures.Stall st) for (ItemStack s : st.goods.stacks()) count(s, into);
    }
    private static void count(ItemStack s, Map<String, Long> into) {
        if (s == null || s.def.natural) return;
        into.merge(s.def.id, (long) s.amount, Long::sum);
        if (s.inner != null) for (ItemStack in : s.inner.stacks()) count(in, into);
    }

    // ------------------------------------------------------------------ how much litter and how many stiffs a save will carry
    static final int LOOSE_ITEMS = 150, BODIES = 16;
    /**
     * The newest {@code budget} of these survive; anything {@code must} flags always does. Ids only go up, so the
     * highest id is the latest thing to hit the floor.
     */
    static <T> java.util.Set<T> recent(List<T> all, java.util.function.ToLongFunction<T> id, java.util.function.Predicate<T> must, int budget) {
        java.util.Set<T> keep = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        List<T> rest = new java.util.ArrayList<>();
        for (T t : all) if (must.test(t)) keep.add(t); else rest.add(t);
        rest.sort(java.util.Comparator.comparingLong(id).reversed());
        keep.addAll(rest.subList(0, Math.min(budget, rest.size())));
        return keep;
    }
}
