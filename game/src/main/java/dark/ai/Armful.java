package dark.ai;

import dark.City;
import dark.social.Temperament;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Brain;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.GroundItem;

/**
 * Simon: the shopping gets carried home now. It used to go from the till to the cupboard by magic, so nobody in this town
 * ever had their hands full. Walk into one of these people and dinner's on the pavement, and it's one dinner less till they pick it up.
 */
public final class Armful {
    private static final class Load { final ItemDef def; int left; final double at; Load(ItemDef def, int left, double at) { this.def = def; this.left = left; this.at = at; } }
    public static final class Spill {
        public final Npc owner, by; public final GroundItem item; public final boolean sorry; final double at; boolean asked, bent; public Npc hands;
        Spill(Npc owner, Npc by, GroundItem item, boolean sorry, double at) { this.owner = owner; this.by = by; this.item = item; this.sorry = sorry; this.at = at; }
    }
    private static final String WHY = "picking up the shopping";
    private final Rpg g; private final City city; private final Map<Long, Load> loads = new LinkedHashMap<>(); public final List<Spill> spills = new ArrayList<>();
    public int carried, spilled, helped, pickedUp, home, gone; public static boolean trace;
    Armful(Rpg g, City city) { this.g = g; this.city = city; }
    /** A save was loaded. The cupboard already counts what's in the bag, so nobody loses a sandwich over it. */
    public void forget() { for (long id : loads.keySet()) if (g.actor(id) instanceof Npc n) n.shopping = null; loads.clear(); spills.clear(); }
    public boolean full(Npc n) { return loads.containsKey(n.id); }
    /** Paid for and out the door with it. */
    public void took(Npc n, String sku, int qty) { ItemDef d = rpg.item.Items.find(sku); if (d == null || !n.loaded || qty <= 0) return; loads.put(n.id, new Load(d, qty, g.time)); carried++; }

    /** Walked into. How hard it was's got more to do with it than luck. */
    boolean jolt(Npc a, Npc b, boolean sorry) {
        for (Npc n : List.of(a, b)) if (full(n)) { Npc by = n == a ? b : a; double hard = Math.hypot(a.vx - b.vx, a.vz - b.vz); if (g.roll(n.id * 89, (long) (g.time * 4)) < Math.min(.8, .1 + hard * .22)) return spill(n, by, sorry && by.fearOf == 0) != null; }
        return false;
    }
    public Spill spill(Npc n, Npc by, boolean sorry) {
        Load l = loads.get(n.id); if (l == null || l.left <= 0 || city.trade.larder(n) <= 0 || spills.size() > 5) return null;
        city.trade.stock(n, -1); if (--l.left == 0) { loads.remove(n.id); n.shopping = null; }
        ItemStack s = new ItemStack(l.def, 1); s.owner = n.id; g.state.mint(l.def, 1); GroundItem it = g.objects.dropFrom(n, s, .5f); it.owner = n.id;
        Spill x = new Spill(n, by, it, sorry, g.time); spills.add(x); spilled++; if (g.sfx != null) g.sfx.play("cloth", n.x, n.y + .2f, n.z, .5f);
        if (trace) System.out.printf(java.util.Locale.ROOT, "      (hands) %.1f %s drops a %s%s%n", g.time, n.name, l.def.name, by == null ? "" : ", " + by.name + (sorry ? " feels bad about it" : " couldn't care less"));
        return x;
    }
    public void update() {
        for (var it = loads.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next(); Load l = e.getValue(); if (!(g.actor(e.getKey()) instanceof Npc n) || !n.alive) { it.remove(); continue; }
            var p = n.home() == null ? null : dark.world.DevCity.placeOrNull(n.home());
            // home, or gone from sight, or it's been two hours and he's still wandering about with a sandwich
            if (!n.loaded || p != null && p.inside(n.x, n.z) || g.time - l.at > 600) { it.remove(); n.shopping = null; home++; continue; }
            boolean busy = n.fightTarget != 0 || n.restraint != 0 || n.phoneUp > .1f || n.seatFurniture != 0; n.shopping = busy ? null : l.def;
        }
        // Chris, running for your life with groceries: some of 'em let go
        for (long id : new ArrayList<>(loads.keySet())) if (g.actor(id) instanceof Npc n && n.goal == Brain.Goal.FLEE && n.sprinting && g.roll(n.id * 97, (long) g.time) < .004) spill(n, null, false);
        for (var it = spills.iterator(); it.hasNext(); ) if (step(it.next())) it.remove();
    }
    /** One dropped dinner. True once it's settled. */
    private boolean step(Spill s) {
        Npc n = s.owner; if (!s.item.exists()) { gone++; done(s); return true; }
        if (g.time - s.at > 40 || !n.alive || !n.loaded || n.fearOf != 0 || n.fightTarget != 0) { if (g.time - s.at > 240 || !n.loaded || !n.alive) { gone++; done(s); return true; } return false; }
        if (!s.asked) {
            if (g.time - s.at < .5) return false; s.asked = true; n.glance(g.time, s.item.x, s.item.z, 1.6f); if (s.by != null) s.by.glance(g.time + .2, s.item.x, s.item.z, 1.2f);
            // David, these are mine, throw 'em out when you've got better
            String l = city.banter.line("hands.dropped", n, s.by == null ? n : s.by, false); if (l == null) l = g.ai.fresh(n, "That was dinner!", "Oh, come on. My sandwich.", "I just bought that!"); if (l != null) g.ai.reply(n, l);
            s.hands = s.by != null && s.sorry && city.life.quarrels.free(s.by) && Temperament.of(s.by).flee < .5f ? s.by : n;
        }
        Npc h = s.hands; if (h != n && (!h.alive || !h.loaded || h.fearOf != 0 || g.time - s.at > 15)) { let(h); h = s.hands = n; }
        if (h.lifting(g.time)) return false;
        if (s.bent) {
            s.item.vanish(g); g.state.burn(s.item.stack.def, 1); city.trade.stock(n, 1); Load l = loads.get(n.id); if (l == null) loads.put(n.id, new Load(s.item.stack.def, 1, g.time)); else l.left++;
            if (h != n) { helped++; h.reach(g.time, rpg.actor.Actor.Reach.CASH, (h.x + n.x) / 2, n.y + 1.05f, (h.z + n.z) / 2); n.reach(g.time + .2, rpg.actor.Actor.Reach.CASH, (h.x + n.x) / 2, n.y + 1.05f, (h.z + n.z) / 2); n.reply = Npc.Reply.NOD; n.replyAt = g.time + .5; city.relations.nudge(n.id, h.id, .04f, "picked up my shopping"); } else pickedUp++;
            if (trace) System.out.printf(java.util.Locale.ROOT, "      (hands) %.1f %s picks it up%s%n", g.time, h.name, h == n ? "" : " for " + n.name); done(s); return true;
        }
        if (h != n && !(n.duty != null && WHY.equals(n.duty.why))) hold(n, n.x, n.z);
        if (h.distTo(s.item.x, s.item.z) > 1f || Math.hypot(h.vx, h.vz) > .4) { hold(h, s.item.x, s.item.z); return false; }
        h.wantYaw = (float) Math.atan2(h.x - s.item.x, h.z - s.item.z); h.lift(g.time, s.item); s.bent = true; return false;
    }
    private void hold(Npc n, float x, float z) {
        if (n.duty != null && WHY.equals(n.duty.why)) return; city.life.scenarios.interrupt(n);
        n.duty = new Duty(Duty.Kind.EVENT, 0, x, z, Float.NaN, false, g.time + 14, WHY); n.duty.within = .7f; n.legs = null; n.hasGoalPos = false; n.nextThink = 0;
    }
    private void let(Npc n) { if (n != null && n.duty != null && WHY.equals(n.duty.why)) { n.duty = null; n.nextThink = 0; } }
    private void done(Spill s) { let(s.owner); let(s.hands); let(s.by); }
}
