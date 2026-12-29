package dark.smart;

import dark.City;
import dark.econ.Stores;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.objects.Furniture;

/**
 * Money changing hands over a counter: notes into the clerk's hand and the till going, or a card out. The books are square
 * before any of this starts, so none of it can lose anybody a dollar.
 */
public final class Paying {
    /** Further than this and nobody's handing anybody anything (m). */
    static final float ACROSS = 3.2f, TILL = 1.9f;
    private final Rpg g;
    private final City city;
    private record Step(double at, Runnable what) {}
    private final List<Step> steps = new ArrayList<>();
    private Actor drew;
    private String owedTo; private boolean owedCard;
    /** How many went over by hand. */
    public int notes, cards, counted;

    Paying(Rpg g, City city) { this.g = g; this.city = city; }

    /** Settled up. The player's waits till the screen's away, however many things they bought on it. */
    public void settled(Actor buyer, String seller, boolean card) {
        if (city.smart.instant || buyer == null) return;
        if (buyer == g.player) { owedTo = seller; owedCard = card; } else hand(buyer, seller, card);
    }

    /** Notes out of a machine: nobody pockets them without a look first. */
    public void drew(Actor who) {
        if (city.smart.instant || who == null) return;
        if (who == g.player) drew = who; else steps.add(new Step(g.time + 2.3, () -> count(who)));
    }
    private void count(Actor who) {
        if (!who.alive || who.reacting || who.cs.busy() || who.main() != null && !who.sheathed || who instanceof Npc n && n.fightTarget != 0) return;
        who.use(g.time, Actor.Use.COUNT, 2.1f, who.x - (float) Math.sin(who.yaw) * .35f, who.y + who.height * .62f, who.z - (float) Math.cos(who.yaw) * .35f);
        counted++;
    }

    void update(boolean screenUp) {
        if (drew != null && !screenUp) { drew = null; steps.add(new Step(g.time + .5, () -> count(g.player))); }
        if (owedTo != null && !screenUp) { String to = owedTo; owedTo = null; hand(g.player, to, owedCard); }
        if (steps.isEmpty()) return;
        List<Step> due = new ArrayList<>();
        steps.removeIf(s -> g.time >= s.at && due.add(s));
        for (Step s : due) s.what.run();
    }

    private boolean free(Npc n) { return n.alive && n.loaded && !n.reacting && n.fightTarget == 0 && !g.law.inCustody(n) && !city.recovery.isDowned(n) && city.events.of(n) == null; }

    private void hand(Actor buyer, String seller, boolean card) {
        if (city.smart.exchange.on(buyer)) return;   // they're already at it, properly
        Stores.Store shop = null;
        for (Stores.Store s : city.stores.stores.values()) if (s.account.equals(seller) && !s.machine()) shop = s;
        if (shop == null || !buyer.alive || buyer.main() != null && !buyer.sheathed) return;
        Npc clerk = null; float near = ACROSS;
        for (long id : city.staffOf(shop)) if (g.actor(id) instanceof Npc n && n != buyer && free(n) && n.distTo(buyer) < near) { near = n.distTo(buyer); clerk = n; }
        if (clerk == null) return;
        final Npc who = clerk; final Stores.Store s = shop;
        final Furniture till = city.services.tillOf(shop.id);
        float x = (buyer.x + who.x) * .5f, z = (buyer.z + who.z) * .5f, y = (buyer.chestY() + who.chestY()) * .5f - .16f;
        float yaw = (float) Math.atan2(buyer.x - who.x, buyer.z - who.z);
        if (buyer instanceof Npc b) b.wantYaw = yaw; else if (Math.hypot(buyer.vx, buyer.vz) < .3) buyer.yaw = yaw;
        who.wantYaw = (float) Math.atan2(who.x - buyer.x, who.z - buyer.z);
        boolean atTill = till != null && who.distTo(till.x, till.z) < TILL && !s.drawerOpen;
        if (card) {
            cards++;
            buyer.use(g.time, Actor.Use.CARD, 1.1f, x, buyer.y + Furniture.COUNTER_TOP + .2f, z);
            if (g.sfx != null) g.sfx.play("metal.light", x, y, z, .25f);
            return;
        }
        notes++;
        // let them turn round first
        steps.add(new Step(g.time + .3, () -> { if (buyer.alive && !buyer.reacting) buyer.reach(g.time, Actor.Reach.CASH, x, y, z); }));
        steps.add(new Step(g.time + .36, () -> { if (free(who)) who.reach(g.time, Actor.Reach.CASH, x, y, z); }));
        if (!atTill) return;
        steps.add(new Step(g.time + 1.1, () -> { if (free(who) && !s.drawerOpen) city.services.till(who, till, s, "openTill"); }));
        steps.add(new Step(g.time + 2.0, () -> { if (free(who) && s.drawerOpen) city.services.till(who, till, s, "closeTill"); }));
    }
}
