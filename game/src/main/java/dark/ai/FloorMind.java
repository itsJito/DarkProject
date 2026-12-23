package dark.ai;

import dark.City;
import dark.item.CityItems;
import java.util.HashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.ai.Npc.FloorWant;
import rpg.combat.Gore;
import rpg.item.ItemDef;

/**
 * Hoodie: shot in the leg you're down, not dead, and not stupid either. Everybody the ragdoll held used to be switched off
 * upstairs until he stood up again. This is what goes through his head meanwhile: give up, get away, yell, or shoot back.
 * It only wants things. The body's Jon's: he reads floorWant and moves the limbs, and nothing in here may move anybody.
 */
public final class FloorMind {
    private final Rpg g;
    private final City city;
    private static final float SEES = 22;
    /** What he made up his mind to about the police, once a fall: he doesn't flip a coin every half second. */
    private record Mind(double fell, FloorWant police) {}
    private final Map<Long, Mind> minds = new HashMap<>();
    private final Map<Long, Double> next = new HashMap<>(), yelled = new HashMap<>();
    public int gaveUp, crawled, called, foughtOn;

    public FloorMind(Rpg g, City city) { this.g = g; this.city = city; }

    /** Instead of thinking, while the ragdoll has him. */
    public void tick(Npc n) {
        if (n.speech != null && g.time > n.speechUntil) n.speech = null;
        if (!n.alive || !n.wentDown || g.time - n.reactSince < 1 || g.time < n.unconsciousUntil || g.time < n.shockUntil || !crippled(n)) { n.floorWant = FloorWant.NONE; return; }
        if (g.time < next.getOrDefault(n.id, 0d)) return;
        next.put(n.id, g.time + .35 + Math.floorMod(n.id, 5) * .05);
        if (next.size() > 60) { next.values().removeIf(t -> g.time - t > 60); minds.values().removeIf(m -> g.time - m.fell() > 120); yelled.values().removeIf(t -> g.time - t > 60); }
        var foe = foe(n); Npc cop = n.watch() ? null : cop(n);
        if (cop != null) police(n, cop); else if (foe != null) under(n, foe); else call(n);
    }

    private boolean crippled(Npc n) { return g.gore != null && (g.gore.legShot(n) || g.gore.lost(n, Gore.Part.LEG_R) || g.gore.lost(n, Gore.Part.LEG_L)); }
    private boolean armed(Npc n) { return n.main() != null && CityItems.firearm(n.main()) && !n.sheathed; }
    private boolean sees(Npc n, rpg.actor.Actor o) { return Math.hypot(o.x - n.x, o.z - n.z) < SEES && Math.abs(o.y - n.y) < 3 && g.vox.sight(n.x, n.y + .5f, n.z, o.x, o.y + 1.4f, o.z); }

    /** Whoever put him there, if they're still about. */
    private rpg.actor.Actor foe(Npc n) {
        for (long id : new long[]{n.fightTarget, n.cs.lastAttacker}) { var a = id == 0 ? null : g.actor(id); if (a != null && a != n && a.alive && !(a instanceof Npc o && (o.restraint != 0 || o.reacting)) && sees(n, a)) return a; }
        return null;
    }
    /** The nearest officer who's here for him. A shopper who caught a stray one has nothing to give up for. */
    private Npc cop(Npc n) {
        boolean wanted = city.apprehension.cases.containsKey(n.id) || city.policeArms.firedRecently(n) || g.actor(n.fightTarget) instanceof Npc t && t.watch();
        if (!wanted) return null; Npc best = null; double near = 18;
        for (Npc o : g.npcs) { if (!o.watch() || !o.alive || !o.loaded || o.reacting) continue; double d = Math.hypot(o.x - n.x, o.z - n.z); if (d < near && sees(n, o)) { near = d; best = o; } }
        return best;
    }

    private void police(Npc n, Npc cop) {
        if (city.apprehension.surrendered(n.id)) { want(n, FloorWant.SURRENDER, 0, 0, 0); return; }
        Mind m = minds.get(n.id);
        if (m == null || m.fell() != n.reactSince) {
            var c = city.apprehension.cases.get(n.id); float[] o = c == null ? new float[]{.55f, .25f, .2f} : city.apprehension.odds(n, c);
            double r = g.roll(n.id ^ 0x5F10L, (long) (n.reactSince * 10));
            minds.put(n.id, m = new Mind(n.reactSince, r < o[0] ? FloorWant.SURRENDER : r < o[0] + o[1] ? FloorWant.CRAWL : FloorWant.SHOOT));
        }
        // nothing to shoot with, nearly bled out, or a gun in his face: that settles it
        boolean done = n.hp < n.maxHp() * .25f || Math.hypot(cop.x - n.x, cop.z - n.z) < 2.2;
        if (m.police() == FloorWant.SHOOT && armed(n) && !done) { foughtOn++; want(n, FloorWant.SHOOT, cop.x, cop.y + 1.2f, cop.z); return; }
        if (m.police() == FloorWant.CRAWL && !done) { away(n, cop); return; }
        gaveUp++; drop(n); city.apprehension.yield(n, cop, "gave up on the ground with a bullet in the leg");
        yell(n, "Okay! Okay! I'm done! Don't shoot!", "I'm down! I can't walk, man! I give up!", "Don't shoot! My leg! My leg's gone!"); want(n, FloorWant.SURRENDER, 0, 0, 0);
    }
    /** Somebody who isn't the law did this and he's still there. */
    private void under(Npc n, rpg.actor.Actor foe) {
        if (armed(n) && (n.combatant() || n.fightTarget == foe.id)) { foughtOn++; want(n, FloorWant.SHOOT, foe.x, foe.y + 1.2f, foe.z); return; }
        away(n, foe); yell(n, "Stay away from me!", "No, no, no... please!", "Somebody help me!", "What do you want? Leave me alone!");
    }
    private void away(Npc n, rpg.actor.Actor from) {
        float dx = n.x - from.x, dz = n.z - from.z, l = Math.max(.01f, (float) Math.hypot(dx, dz)); crawled++;
        // not into a wall: straight away from him if there's room, or whichever side has some
        for (float a : new float[]{0, .7f, -.7f, 1.4f, -1.4f}) {
            float c = (float) Math.cos(a), s = (float) Math.sin(a), x = (dx * c - dz * s) / l, z = (dx * s + dz * c) / l;
            if (g.vox.clear(n.x, n.y + .3f, n.z, n.x + x * 1.6f, n.y + .3f, n.z + z * 1.6f)) { want(n, FloorWant.CRAWL, x, 0, z); return; }
        }
        want(n, FloorWant.CALL, 0, 0, 0);
    }
    private void call(Npc n) {
        called++; want(n, FloorWant.CALL, 0, 0, 0);
        if (n.watch()) yell(n, "I'm hit! Officer down!", "I'm hit in the leg! Get me a medic!"); else yell(n, "Help! Somebody call an ambulance!", "My leg... oh God, my leg!", "I can't get up! Help me!", "I'm bleeding here! Anybody!");
    }
    private void want(Npc n, FloorWant w, float x, float y, float z) { n.floorWant = w; n.floorX = x; n.floorY = y; n.floorZ = z; n.floorWantAt = g.time; }
    private void yell(Npc n, String... lines) {
        if (g.time - yelled.getOrDefault(n.id, -99d) < 6 + Math.floorMod(n.id, 4)) return;
        String line = g.ai.fresh(n, lines); if (line == null) return; yelled.put(n.id, g.time); g.ai.say(n, line); n.voice = Npc.Voice.SHOUT;
    }
    /** PoliceArms.letGo wants a man on his feet. Down here it just comes out of his hand. */
    private void drop(Npc n) {
        var w = n.eq.get(ItemDef.Slot.MAIN); if (w == null || w.def.natural) return;
        n.eq.set(ItemDef.Slot.MAIN, null); var it = g.objects.drop(w, n.x, n.y + .15f, n.z); n.dropped = null;
        if (CityItems.firearm(w.def)) { n.lostGun = it; n.lostGunAt = g.time; }
    }
}
