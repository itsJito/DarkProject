package dark.smart;

import dark.City;
import dark.econ.Stores;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.objects.Furniture;

/** Chris: a shop's till. Same line as the bar and the cash machine, because I'm not writing a third way to stand behind somebody. */
final class Checkout implements Counters.Serving {
    /** Ringing it up (s). */
    private static final float RING = 2.6f;
    private final Rpg g; private final City city; final String shop; private final Furniture f;
    Checkout(Rpg g, City city, String shop, Furniture f) { this.g = g; this.city = city; this.shop = shop; this.f = f; }
    private Stores.Store s() { return city.stores.get(shop); }
    @Override public String shut() { return s() == null || !city.trade.open(shop) ? "Closed" : city.smart.wrecked(f) ? "Broken" : staff().isEmpty() ? "Nobody serving" : null; }
    @Override public List<Npc> staff() {
        var l = new ArrayList<Npc>(); var p = DevCity.placeOrNull(shop); if (p == null) return l;
        for (long id : city.staffOf(s())) if (g.actor(id) instanceof Npc n && n.alive && n.loaded && !n.reacting && n.ragdoll == 0 && n.restraint == 0 && n.fightTarget == 0 && n.fearOf == 0 && n.duty == null && !g.law.inCustody(n) && !city.roles.striking(id)
                && n.routine != null && n.routine.onShift(g.state.hourOfDay()) && p.inside(n.x, n.z)) l.add(n);
        return l;
    }
    @Override public float makes(Actor who) { return RING; }
    /** Goods over, money over. The sale's the ordinary one and it says no in the ordinary ways. */
    @Override public boolean serve(Npc n) { return city.life.settle(n); }
    @Override public float[] at() {
        float w = f.facing % 2 == 0 ? f.width() : f.depth(), d = f.facing % 2 == 0 ? f.depth() : f.width(), u = rpg.render.Props.registerX(w), v = rpg.render.Props.registerZ(d), c = (float) Math.cos(f.yaw()), s = (float) Math.sin(f.yaw());
        return new float[]{f.x + u * c + v * s, f.z - u * s + v * c};
    }
    @Override public List<rpg.item.ItemDef> goods(Actor who) { return city.smart.shelves.holding(who, shop); }
    @Override public String charge() { return city.smart.shelves.pay(shop); }
    @Override public void player() { String no = city.smart.shelves.pay(shop); if (no != null) city.notices.refuse(no); }
}
