package dark.ai;

import dark.City;
import dark.econ.Money;
import dark.social.Temperament;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Brain;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.objects.GroundItem;

/**
 * Simon: a couple of notes come out of somebody's pocket when they get walked into or leg it. Whoever sees it next is
 * either decent or they aren't. It's the owner's money the whole time, the ledger's got it on the pavement.
 */
public final class LostProperty {
    static final String FLOOR = "ext:pavement";
    public enum End { GIVEN_BACK, POCKETED, CAUGHT, PLAYER, PICKED_UP, LEFT }
    public static final class Lost {
        public final Npc owner; public final long amount; public final GroundItem item; public final double at; final float x, y, z;
        public Npc finder; public boolean honest, held; public End end; public Quarrels.Row row; double since; boolean called; final List<Long> passed = new ArrayList<>();
        Lost(Npc owner, long amount, GroundItem item, double at) { this.owner = owner; this.amount = amount; this.item = item; this.at = at; x = item.x; y = item.y; z = item.z; }
    }
    private static final String WHY = "money on the ground";
    private final Rpg g; private final City city;
    public final List<Lost> lying = new ArrayList<>(); private final java.util.Map<Long, Double> ran = new java.util.HashMap<>();
    private double nextLook; public static boolean trace; public int dropped, returned, kept;
    public final Armful armful;
    LostProperty(Rpg g, City city) { this.g = g; this.city = city; armful = new Armful(g, city); }
    /** A save was loaded: whoever was bending down for it isn't any more. What's on the floor comes back out of the save. */
    public void forget() { armful.forget(); lying.clear(); ran.clear(); nextLook = 0; }
    private List<Object> saved = List.of();
    /** On the floor: which notes and whose. Already in somebody's hand: whose hand. */
    public List<Object> save() {
        List<Object> l = new ArrayList<>(); for (Lost x : lying) if (x.end == null && x.row == null) l.add(List.of(x.item.id, x.owner.id, x.amount, x.held ? x.finder.id : 0L));
        return l;
    }
    @SuppressWarnings("unchecked") public void load(Object o) { saved = o instanceof List<?> l ? (List<Object>) l : List.of(); }
    /** Once the town's back on its feet, every note's matched to the floor it was on. */
    private void restore() {
        for (Object e : saved) if (e instanceof List<?> t && t.size() == 4) {
            long amount = ((Number) t.get(2)).longValue(), hand = ((Number) t.get(3)).longValue(), who = ((Number) t.get(1)).longValue();
            if (hand == 0 && g.objects.get(((Number) t.get(0)).longValue()) instanceof GroundItem it && it.exists() && g.actor(who) instanceof Npc n) lying.add(new Lost(n, amount, it, g.time));
            else give(Money.pocket(hand != 0 ? hand : who), amount, "picked up off the street");
        }
        saved = List.of();
    }

    /** Two people met harder than they meant to. */
    void jolt(Npc a, Npc b) { for (Npc n : List.of(a, b)) if (g.roll(n.id * 71, (long) g.time) < .04) { drop(n, "walked into"); return; } }
    public Lost drop(Npc n, String how) {
        long has = city.money.pocketOf(n.id); if (has < 10 || lying.size() > 5 || n.watch() || city.roles.tight(n.id)) return null;
        long amount = Math.max(5, Math.min(40, has / 3)); city.ledger.external(FLOOR, "Cash lying in the street");
        if (!city.ledger.transfer(Money.pocket(n.id), FLOOR, amount, "dropped in the street", city.ledger.newEvent())) return null;
        ItemStack s = new ItemStack(Items.COINS, (int) amount); s.owner = n.id; g.state.mint(Items.COINS, (int) amount); Lost l = new Lost(n, amount, g.objects.drop(s, n.x, n.y + .03f, n.z), g.time); l.item.owner = n.id; lying.add(l); dropped++;
        if (trace) System.out.printf(java.util.Locale.ROOT, "      (lost) %.1f %s drops $%d (%s) at %.1f,%.1f%n", g.time, n.name, amount, how, n.x, n.z);
        return l;
    }
    /** Runs on what they're like, whether they know whose it is, and how badly they need it themselves. */
    double honesty(Npc n, Npc owner) {
        Temperament t = Temperament.of(n); long means = city.events.stickup.means(n);
        return .45 + switch (t.objective) { case DEFUSE, DEFEND, REPORT, COMPLY -> .3; case CONFRONT -> -.25; case OWN_GOAL -> -.1; default -> 0; } + (t == Temperament.DUTIFUL ? .3 : 0) + .6 * city.relations.of(n.id, owner.id) - (means < 12 ? .45 : means < 60 ? .15 : 0) - .2 * Math.max(0, n.hunger - .5);
    }
    public void update() {
        if (!saved.isEmpty()) restore(); armful.update();
        if (g.time >= nextLook) { nextLook = g.time + .5; look(); }
        for (Lost l : new ArrayList<>(lying)) { step(l); if (l.end != null) { lying.remove(l); let(l.finder); if (trace) System.out.printf(java.util.Locale.ROOT, "      (lost) %.1f $%d: %s%s%n", g.time, l.amount, l.end, l.finder == null ? "" : " by " + l.finder.name + " (" + Temperament.of(l.finder) + ")"); } }
    }
    private void let(Npc n) { if (n != null && n.duty != null && WHY.equals(n.duty.why)) { n.duty = null; n.nextThink = 0; } }
    private void look() {
        // running for your life's hard on your pockets
        for (Npc n : g.npcs) if (n.loaded && n.alive && n.goal == Brain.Goal.FLEE && n.sprinting && !n.combatant() && g.time - ran.getOrDefault(n.id, -99.0) > 60) { ran.put(n.id, g.time); if (g.roll(n.id * 73, (long) g.time) < .06) drop(n, "running"); }
        if (ran.size() > 800) ran.values().removeIf(at -> g.time - at > 60);
        for (Lost l : lying) {
            if (l.finder != null || g.time - l.at < 1.2 || l.end != null) continue;
            Npc best = null; float near = 6;
            for (Npc n : g.npcs) {
                if (!n.loaded || n.distTo(l.x, l.z) > near || Math.abs(n.y - l.y) > 1 || l.passed.contains(n.id) || !city.life.quarrels.free(n) || !g.vox.sight(n.x, n.eyeY(), n.z, l.x, l.y + .15f, l.z)) continue;
                if (n != l.owner && Math.abs(Actor.wrap((float) Math.atan2(n.x - l.x, n.z - l.z) - n.yaw)) > 1.2 || n == l.owner && g.time - l.at < 8) continue;   // it's behind them
                if (g.roll(n.id * 79, l.item.id) > .7) { l.passed.add(n.id); continue; }   // on their phone, never saw it
                near = n.distTo(l.x, l.z); best = n;
            }
            if (best == null) continue;
            l.finder = best; l.since = g.time; l.honest = best != l.owner && g.roll(best.id * 83, l.item.id) < honesty(best, l.owner);
            city.life.scenarios.interrupt(best); go(best, l.x, l.z, .45f, false, 0);
            if (trace) System.out.printf(java.util.Locale.ROOT, "      (lost) %.1f %s (%s, honest to %.2f) sees it: %s%n", g.time, best.name, Temperament.of(best), honesty(best, l.owner), best == l.owner ? "it's theirs" : l.honest ? "going to give it back" : "going to keep it");
        }
    }
    private void go(Npc n, float x, float z, float within, boolean run, long target) {
        if (n.duty != null && WHY.equals(n.duty.why) && n.duty.run == run) { if (Math.hypot(n.duty.x - x, n.duty.z - z) > .5) { n.duty.x = x; n.duty.z = z; n.duty.arrivedAt = -1; } n.duty.target = target; return; }
        n.duty = new Duty(Duty.Kind.EVENT, 0, x, z, Float.NaN, run, g.time + 60, WHY); n.duty.within = within; n.duty.target = target; n.legs = null; n.hasGoalPos = false; n.nextThink = 0;
    }
    /** Off the floor: it's in somebody's pocket now, not lying about as a thing. */
    private void up(Lost l) { if (l.item.exists()) { l.item.vanish(g); g.state.burn(Items.COINS, (int) l.amount); } }
    /** For the checks: everybody gets theirs back and the floor's clean. */
    public void settle() { for (Lost l : lying) if (l.end == null) { up(l); give(Money.pocket(l.owner.id), l.amount, "picked up off the street"); let(l.finder); } lying.clear(); }
    private void give(String to, long amount, String why) { city.ledger.transfer(FLOOR, to, amount, why, city.ledger.newEvent()); }

    private void step(Lost l) {
        Npc n = l.finder, o = l.owner;
        if (!l.held && !l.item.exists()) {   // gone, and it wasn't one of ours: the player's got quick hands
            if (g.player.count(Items.COINS) >= l.amount) { g.player.takeItems(Items.COINS, (int) l.amount); g.state.burn(Items.COINS, (int) l.amount); give(city.ledger.has(Money.pocket(city.me)) ? Money.pocket(city.me) : "ext:street", l.amount, "picked up off the street"); }
            else give("ext:street", l.amount, "gone down a drain");
            l.end = End.PLAYER; return;
        }
        if (n == null) { if (g.time - l.at > 600) { up(l); give(Money.pocket(o.id), l.amount, "came back and found it"); l.end = End.LEFT; } return; }
        if (l.row != null) {
            if (l.row.step != Quarrels.Step.OVER) return;
            boolean folds = l.row.quit == n || l.row.end == Quarrels.End.MADE_UP || l.row.end == Quarrels.End.BROKEN_UP;
            if (folds) { city.money.hand(n.id, o.id, l.amount, "gave back what they'd pocketed", city.ledger.newEvent()); returned++; g.ai.calm(o); for (var k : o.memories) if (k.kind.equals("THEFT") && k.subject == n.id) k.reported = true;   /* got it back. Nobody rings the cops over that */ if (n.alive && n.speech == null) say(n, "Here. Take it. Take your money."); }
            l.end = End.CAUGHT; return;
        }
        if (!n.alive || !n.loaded || n.fightTarget != 0 || n.fearOf != 0 || n.ragdoll != 0 || n.duty == null || !WHY.equals(n.duty.why) || g.time - l.since > 50) {
            if (l.held) { give(Money.pocket(n.id), l.amount, "kept what they found"); kept++; l.end = End.POCKETED; } else { l.finder = null; l.passed.add(n.id); let(n); }
            return;
        }
        if (!l.held) {
            if (Math.hypot(n.x - l.x, n.z - l.z) > 1.0 || Math.hypot(n.vx, n.vz) > .4) return;
            n.wantYaw = (float) Math.atan2(n.x - l.x, n.z - l.z); n.lift(g.time, l.item); up(l); l.held = true; l.since = g.time;
            if (n == o) { give(Money.pocket(o.id), l.amount, "picked up what they dropped"); say(n, "That's mine. Nearly lost that."); l.end = End.PICKED_UP; return; }
            if (l.honest) { if (o.alive && o.loaded && o.distTo(n) < 45) return; l.honest = false; }   // nobody to give it to. Well then
            return;
        }
        if (g.time - l.since < .9) return;
        if (l.honest) {
            if (!o.alive || !o.loaded || o.distTo(n) > 60) { l.honest = false; return; }
            float dx = n.x - o.x, dz = n.z - o.z, d = Math.max(.1f, (float) Math.hypot(dx, dz)); go(n, o.x + dx / d * 1.15f, o.z + dz / d * 1.15f, .4f, d > 5, o.id);
            if (!l.called && d < 14) { l.called = true; say(n, "Hey! You dropped this!", "Excuse me! Your money!"); if (city.life.quarrels.free(o)) { city.life.scenarios.interrupt(o); o.duty = new Duty(Duty.Kind.EVENT, 0, o.x, o.z, Float.NaN, false, g.time + Math.min(9, 2 + d / 1.4), "being called after"); o.duty.target = n.id; o.duty.within = .9f; o.nextThink = 0; } }
            if (d > 1.7f) return;
            float mx = (n.x + o.x) / 2, mz = (n.z + o.z) / 2; n.reach(g.time, Actor.Reach.CASH, mx, n.y + 1.05f, mz); o.reach(g.time + .2, Actor.Reach.CASH, mx, n.y + 1.05f, mz);
            give(Money.pocket(o.id), l.amount, "handed back by " + n.name); returned++; city.relations.nudge(o.id, n.id, .25f, "gave back money they'd dropped"); city.relations.nudge(n.id, o.id, .05f, "was grateful");
            say(o, "Oh! I didn't even notice. Thank you.", "You could've kept that. Thank you."); o.reply = Npc.Reply.NOD; o.replyAt = g.time + .4; if (o.duty != null && o.duty.why.equals("being called after")) o.duty.until = g.time + 1.6;
            l.end = End.GIVEN_BACK; return;
        }
        // in the pocket and walk on like nothing happened
        give(Money.pocket(n.id), l.amount, "kept what they found"); kept++;   // twenty quid off the floor with nobody looking isn't a police matter. Somebody watching you do it is
        if (o.alive && o.loaded && o.distTo(n) < 9 && g.ai.canSee(o, n) && city.life.quarrels.free(o)) { let(n); g.law.crime(n, "THEFT", o.id, (int) l.amount, null, g.state.newRequestId()); city.relations.nudge(o.id, n.id, -.25f, "pocketed their money in front of them"); g.ai.calm(o); l.row = city.life.quarrels.start(o, n, Quarrels.Why.THEFT); return; }
        if (n.speech == null) say(n, "Well. That's lunch.", "Nobody's looking. Mine now."); l.end = End.POCKETED;
    }
    private void say(Npc n, String... lines) { String s = g.ai.fresh(n, lines); if (s != null) g.ai.reply(n, s); }
}
