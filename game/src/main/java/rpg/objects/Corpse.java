package rpg.objects;

import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * A dead person's body, to be searched: what they carried is in its grid, and what they wore is still on them - the
 * search window mirrors their equipment, and a piece taken comes off the body you see. It lies where the body lies (the
 * AI moves it with the ragdoll). Searching an outlaw's body is fair; anyone else's belongings are theirs still, and taking
 * them is theft.
 */
public final class Corpse extends Container {
    /** Who is carrying the body (0: it lies where it fell). */
    public long heldBy;
    /** Whose body it is. */
    public final long body;
    public boolean delivered;
    /** (0.3.0) when the body was first known of in the world (game seconds): word of it reaches the mortician in time, seen or not. */
    public double knownAt = -1;
    /** (0.4.6) Taken up by the law (the police or the mortician): it, and the blood it leaves, are no new scene for anyone. */
    public boolean inCare;
    /** (DarkProject) how far it has decomposed: 0 fresh, 1 bloated, 2 decaying, 3 skeletal (dark.life.Remains). */
    public int decay;

    /**
     * The clothes a body still wears, where a game keeps garments apart from the equipment slots (DarkProject's wardrobe):
     * which slots are dressed, and taking one off as a carried item. Null: equipment is all there is.
     */
    public interface Clothes {
        List<String> worn(Rpg g, Npc n);
        /** Takes the garment off the body (the figure changes at once) as an item stack, or null if it is gone. */
        ItemStack take(Rpg g, Npc n, String slot);
    }
    public static Clothes clothes;

    public Corpse(long id, String name, long body, float x, float y, float z, long owner) {
        super(id, "corpse", name + "'s body", "corpse", x, y, z, 40, owner);
        this.body = body;
    }

    /** The dead person, while their body is there to search. */
    public Npc npc(Rpg g) { return g.actor(body) instanceof Npc n && !n.alive ? n : null; }

    /** What they still wear, slot by slot (nothing for a slot left empty). */
    public List<ItemDef.Slot> worn(Rpg g) {
        List<ItemDef.Slot> l = new ArrayList<>();
        Npc n = npc(g);
        if (n != null) for (ItemDef.Slot s : ItemDef.Slot.values()) if (n.eq.get(s) != null) l.add(s);
        return l;
    }

    public boolean empty(Rpg g) { return contents.isEmpty() && worn(g).isEmpty(); }

    @Override public float focusRadius() { return 0.8f; }
    @Override public float ay() { return y + 0.1f; }
    @Override public boolean exists() { return !removed; }

    @Override public List<Option> options(Rpg g, Actor a) {
        List<Option> o = new ArrayList<>();
        float r = g.cfg.interactRange;
        o.add(Option.on("open", "Search body" + (isTheft(a) ? " (theft)" : "") + (empty(g) ? " (nothing left)" : ""), 10, r));
        Npc n = npc(g);
        if (clothes != null && n != null && !clothes.worn(g, n).isEmpty()) o.add(Option.on("strip", "Take clothes" + (isTheft(a) ? " (theft)" : ""), 8, r));
        o.add(Option.when(heldBy == 0 && a.carryBody == 0, "carry", "Carry body", 5, "That body is already being carried.", 2.2f));
        return o;
    }

    @Override public Result perform(Rpg g, Actor a, String action, long req) {
        if (action.equals("carry")) return g.carrying.begin(a, this);
        if (heldBy != 0) return Result.no("Put the body down before searching it.");
        if (action.equals("open") || action.startsWith("takeall")) pocketCash(g, a);
        if (action.equals("strip")) return strip(g, a, req);
        if (action.startsWith("takeworn:")) return takeWorn(g, a, ItemDef.Slot.valueOf(action.substring(9)), req);
        if (action.startsWith("takeall")) {
            // what they carried, then what they wore (the items take-all leaves what is on the body)
            var which = takeAllFilter(action);
            boolean carried = contents.stacks().stream().anyMatch(which);
            boolean wornToo = !action.endsWith(":items") && !worn(g).isEmpty();
            if (!carried && !wornToo) return Result.no(action.endsWith(":items") ? "They carry no items." : "There's nothing on them.");
            Result r = carried ? super.perform(g, a, action, req) : Result.ok();
            if (r.rejected()) return r;
            if (wornToo) for (ItemDef.Slot s : worn(g)) { Result w = takeWorn(g, a, s, g.state.newRequestId()); if (w.rejected()) return w; }
            return Result.ok();
        }
        return super.perform(g, a, action, req);
    }

    /**
     * (DarkProject) The cash in the dead person's pockets comes with the search (the city keeps cash in the ledger, not
     * as items): an outlaw's is anyone's, anyone else's taken is theft.
     */
    void pocketCash(Rpg g, Actor a) {
        if (a == null) return;
        var money = g.city.money;
        long has = money.pocketOf(body);
        if (has <= 0) return;
        long took = money.hand(body, a.id, has, "cash taken from " + name + "'s body", g.city.ledger.newEvent());
        if (took <= 0) return;
        var ev = g.state.commit(g.state.newRequestId(), "CashTaken", a.id, id, jurisdiction(), 0, "$" + took + " from " + name);
        if (isTheft(a)) g.law.crime(a, "THEFT", owner, (int) took, this, ev.id());
        if (a == g.player) g.city.notices.post("You found $" + took + " on " + name + ".");
    }

    /** Takes a worn piece off the body: all of it or nothing, theft as for anything else of theirs. */
    public Result takeWorn(Rpg g, Actor a, ItemDef.Slot slot, long req) {
        String why = reach(g, a, g.cfg.interactRange);
        if (why != null) return Result.no(why);
        Npc n = npc(g);
        ItemStack s = n == null ? null : n.eq.get(slot);
        if (s == null) return Result.no("That's no longer there.");
        ItemStack moving = s.copyWhole();
        boolean theft = isTheft(a);
        if (theft) moving.markStolen(owner);
        if (!a.canStore(moving)) return Result.no("You don't have enough inventory space.");
        n.eq.set(slot, null);
        a.store(moving);
        var ev = g.state.commit(req, "ItemTaken", a.id, id, jurisdiction(), 0, moving + " worn by " + n.name);
        if (theft) g.law.theft(a, owner, moving, this, ev.id());
        if (a == g.player && g.sfx != null) g.sfx.pickup(moving, 0.5f);
        return Result.ok();
    }

    /** Takes every garment off the body into the taker's pack (stops at the first that will not fit; none is lost). */
    public Result strip(Rpg g, Actor a, long req) {
        String why = reach(g, a, g.cfg.interactRange);
        if (why != null) return Result.no(why);
        Npc n = npc(g);
        if (clothes == null || n == null) return Result.no("There's nothing to take.");
        boolean theft = isTheft(a);
        int took = 0;
        for (String slot : clothes.worn(g, n)) {
            ItemStack s = clothes.take(g, n, slot);
            if (s == null) continue;
            if (theft) s.markStolen(owner);
            if (!a.canStore(s) || !a.store(s)) g.objects.drop(s, a.x, a.y + 0.4f, a.z);
            var ev = g.state.commit(req, "ItemTaken", a.id, id, jurisdiction(), 0, s + " worn by " + n.name);
            if (theft) g.law.theft(a, owner, s, this, ev.id());
            took++;
        }
        if (took == 0) return Result.no("There's nothing to take.");
        if (a == g.player && g.sfx != null) g.sfx.ui("pickup", 0.5f);
        return Result.ok();
    }

    @Override public java.util.Map<String, Object> save() { var m = super.save(); m.put("delivered", delivered); if (inCare) m.put("inCare", true); if (decay > 0) m.put("decay", decay); return m; }
    @Override public void load(Rpg g, java.util.Map<String, Object> m) { super.load(g, m); delivered = astratto.util.Json.bool(m, "delivered", false); inCare = astratto.util.Json.bool(m, "inCare", false); decay = m.get("decay") instanceof Number d ? d.intValue() : 0; heldBy = 0; }
}
