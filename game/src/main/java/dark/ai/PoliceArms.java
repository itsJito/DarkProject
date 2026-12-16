package dark.ai;

import dark.City;
import dark.item.CityItems;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * What the police carry, and which of it is in hand (gamefixes, GDD 6.8: no automatic lethal force).
 *
 * <p>Every sworn officer carries a baton and a service pistol with spare magazines. A sergeant also has a pump shotgun,
 * and the tactical (SWAT) team carbines. All of it is real inventory: issued at fixture time, minted into the economy,
 * carried in the pack, and taken or dropped like anything else. In a fight the baton is in hand by default. The officer
 * draws a firearm only against a lethal threat: a suspect with a gun or an explosive out, or one who has fired a gun
 * lately. Against that threat SWAT and the sergeant use their long gun and everyone else the pistol. When the threat
 * ends the gun goes back to the pack and the baton comes out again.
 */
public final class PoliceArms {
    /** How long after a shot the shooter is still treated as a lethal threat (s). */
    public static final float SHOT_MEMORY = 30;
    /** Spare boxes of ammunition issued with each firearm. */
    public static final int SPARE_BOXES = 3;
    private final Rpg g;
    private final City city;
    /** Each actor's last shot (game time), the player's included. */
    private final java.util.Map<Long, Double> shotAt = new java.util.HashMap<>();
    public long draws, holsters;

    public PoliceArms(Rpg g, City city) { this.g = g; this.city = city; }

    /** The duty firearm an officer's role carries as their long gun (null: a pistol only). */
    public static String longGun(String key) {
        if (key.startsWith("tactical")) return "carbine_rifle";
        if (key.startsWith("sergeant")) return "pump_shotgun";
        return null;
    }
    /** Whether a resident's key is a sworn officer who carries firearms (prison staff carry a baton only). */
    public static boolean sworn(String key) {
        return key.startsWith("officer") || key.startsWith("townOfficer") || key.startsWith("sergeant") || key.startsWith("tactical") || key.startsWith("reserve");
    }

    /** Issues an officer's firearms and spare ammunition into their pack (fixture time). */
    public static void issue(Rpg g, Npc n, String key) {
        if (!sworn(key)) return;
        give(g, n, "pistol");
        String lg = longGun(key);
        if (lg != null) give(g, n, lg);
    }
    /** (gamefixes: every member of the Mafia carries a pistol) a member without one is issued one, with spare rounds. */
    public static void arm(Rpg g, Npc n) {
        for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (s.def.id.equals("pistol")) return;
        ItemStack held = n.eq.get(ItemDef.Slot.MAIN);
        if (held != null && held.def.id.equals("pistol")) return;
        give(g, n, "pistol");
    }
    private static void give(Rpg g, Npc n, String id) {
        ItemDef d = rpg.item.Items.find(id);
        var st = d == null ? null : CityItems.GUNS.get(d.id);
        if (st == null) return;
        ItemStack gun = new ItemStack(d, 1);
        gun.charges = st.magazine();
        gun.origin = g.state.newEntityId();
        if (n.store(gun)) g.state.mint(d, 1);
        ItemDef box = st.ammo();
        if (box != null) for (int i = 0; i < SPARE_BOXES; i++) if (n.store(new ItemStack(box, 1))) g.state.mint(box, 1);
    }

    private double tidyAt;
    /** How far an officer will hold an armed suspect at gunpoint (m), and how recent a shot counts as shooting now (s). */
    public static final float COVER_RANGE = 25, SHOOTING_NOW = 10;
    public long gunpoints, engagements;

    /**
     * Twice a second. An officer who can see the player with a gun out (once the police have a reason to be watching them:
     * wanted, being warned, or told to keep an eye on them) draws and holds them at gunpoint, facing them and ordering
     * them to drop it, but does not fire. A suspect who shoots, or points a gun at an officer, is engaged: the officer
     * fights them with the firearm. An officer with nothing to cover puts the gun away again.
     */
    public void update() {
        if (g.time - tidyAt < 0.5) return;
        tidyAt = g.time;
        var p = g.player;
        boolean armed = p.alive && lethal(p);
        // (while they are only being told to put it away, ArmsWatch does the talking; gunpoint is for a wanted suspect)
        boolean reason = city.enforcement.hud()[0] > 0;
        Double shot = shotAt.get(p.id);
        boolean shooting = shot != null && g.time - shot < SHOOTING_NOW;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || !n.watch() || n.asleep()) continue;
            boolean sees = armed && n.distTo(p) < COVER_RANGE && g.ai.canSee(n, p);
            boolean watching = reason || n.fightTarget == p.id;
            // (dark.law.Standoff) a gun turned on the police is talked down first: the standoff does the talking and
            // the timing, and says when it has come to shooting
            if (city.standoff.member(n) && !city.standoff.engaged(n) && !shooting) { if (!city.standoff.subduing(n)) ready(n, p); continue; }
            if (sees && watching && !g.law.inCustody(p)) {
                if (shooting || city.standoff.engaged(n)) {
                    // endangered: engaged with the firearm (a fight the fight logic carries through)
                    if (!n.provokedBy(p.id, g.time)) { g.ai.provoked(n, p); engagements++; }
                    else n.provokedUntil = Math.max(n.provokedUntil, g.time + 20);
                    // in sight again after a search: back to the fight at once
                    if (n.fightTarget != p.id || n.goal != rpg.ai.Brain.Goal.FIGHT) { n.fightTarget = p.id; n.goal = rpg.ai.Brain.Goal.FIGHT; n.hunt = null; n.nextThink = 0; }
                    ready(n, p);
                    continue;
                }
                // covered: the gun drawn and on them, the order given, no shot
                ItemStack in = n.eq.get(ItemDef.Slot.MAIN);
                if (in == null || !CityItems.firearm(in.def)) { ready(n, p); gunpoints++; }
                n.watchTarget = p.id; n.watchUntil = Math.max(n.watchUntil, g.time + 3);
                n.wantYaw = (float) Math.atan2(-(p.x - n.x), -(p.z - n.z));
                if (g.time - n.lastSaid("Drop the weapon!") > 12 && g.time - n.lastSaid("Drop it! Drop the gun!") > 12) {
                    n.speechUntil = Math.min(n.speechUntil, g.time - 1);
                    g.ai.say(n, (n.id & 1) == 0 ? "Drop the weapon!" : "Drop it! Drop the gun!");
                }
                continue;
            }
            if (n.goal == rpg.ai.Brain.Goal.FIGHT) continue;
            ItemStack in = n.eq.get(ItemDef.Slot.MAIN);
            if (in != null && CityItems.firearm(in.def)) ready(n, null);
        }
        shotAt.values().removeIf(t -> g.time - t > SHOT_MEMORY);
    }

    /** Someone taken into custody (or pardoned) is no longer remembered as having fired. */
    public void forget(long id) { shotAt.remove(id); }

    /** A shot was fired (Firearms): the shooter is a lethal threat for a while. */
    public void fired(Actor a) { shotAt.put(a.id, g.time); }

    /** Whether someone has fired a gun lately (a shooter is fought, not talked down). */
    public boolean firedRecently(Actor t) { Double s = t == null ? null : shotAt.get(t.id); return s != null && g.time - s < SHOT_MEMORY; }

    /** Whether someone poses a lethal threat an officer may answer with a firearm. */
    public boolean lethal(Actor t) {
        if (t == null || !t.alive) return false;
        Double s = shotAt.get(t.id);
        if (s != null && g.time - s < SHOT_MEMORY) return true;
        ItemDef m = t.sheathed ? null : t.main();
        if (m == null) return false;
        if (CityItems.firearm(m)) return true;
        return m.id.equals("grenade") || m.id.equals("sticky_bomb");
    }

    /**
     * Deadly force against this officer: someone with a blade out who has cut or stabbed them in the last few seconds and
     * left them badly hurt. The baton is no answer to a knife that is winning; the gun is (GDD 6.8: proportion, not a
     * fixed rule - a knife in a pocket is no lethal threat, a knife in the officer's side is).
     */
    public boolean deadlyAssault(Npc officer, Actor t) {
        if (t == null || !t.alive || t.sheathed) return false;
        ItemDef m = t.main();
        if (m == null || CityItems.firearm(m) || m.damageType != ItemDef.DamageType.SLASH && m.damageType != ItemDef.DamageType.PIERCE) return false;
        return officer.cs.lastAttacker == t.id && g.time - officer.cs.lastHurt < 8 && officer.hp < officer.maxHp() * 0.6f;
    }

    /**
     * Puts the right weapon in an officer's hand for the fight they are in (called by the fight logic each think): a
     * firearm against a lethal threat (the long gun first if they carry one), the baton otherwise.
     */
    public void ready(Npc n, Actor target) {
        if (!n.watch()) { readyMember(n, target); return; }
        ItemStack in = n.eq.get(ItemDef.Slot.MAIN);
        boolean gunIn = in != null && CityItems.firearm(in.def);
        // (dark.law.Standoff) an officer going in to subdue carries the baton, not the gun
        if ((lethal(target) || deadlyAssault(n, target)) && !city.standoff.subduing(n)) {
            if (gunIn && (in.charges > 0 || hasAmmo(n, in))) return;
            ItemStack best = null;
            for (var grid : n.grids()) for (ItemStack s : grid.stacks()) {
                if (!CityItems.firearm(s.def) || s.charges <= 0 && !hasAmmo(n, s)) continue;
                boolean longer = CityItems.gunClass(s.def) == CityItems.Gun.LONG_GUN;
                if (best == null || longer && CityItems.gunClass(best.def) != CityItems.Gun.LONG_GUN) best = s;
            }
            if (best != null) { swap(n, best); draws++; }
        } else if (gunIn) {
            ItemStack club = null;
            for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (s.def == CityItems.NIGHTSTICK) club = s;
            if (club != null) swap(n, club);
            else { n.eq.set(ItemDef.Slot.MAIN, null); if (!n.store(in)) g.objects.drop(in, n.x, n.y + 0.1f, n.z); }
            holsters++;
        }
    }

    /**
     * A Family member in a fight: the pistol comes out against an armed threat or on whoever has just hurt them (a fight
     * turned serious); a scuffle with nobody armed stays a fistfight, and the gun goes away again after.
     */
    void readyMember(Npc n, Actor target) {
        ItemStack in = n.eq.get(ItemDef.Slot.MAIN);
        boolean gunIn = in != null && CityItems.firearm(in.def);
        // a soldier facing anyone goes to the rifle (the long gun first); a gunman on a rampage never puts the gun away
        if (n.soldier || n.berserk) {
            if (target == null && n.soldier) { if (gunIn) { n.eq.set(ItemDef.Slot.MAIN, null); if (!n.store(in)) g.objects.drop(in, n.x, n.y + 0.1f, n.z); holsters++; } return; }
            if (gunIn && (in.charges > 0 || hasAmmo(n, in)) && (!n.soldier || CityItems.gunClass(in.def) == CityItems.Gun.LONG_GUN)) return;
            ItemStack best = null;
            for (var grid : n.grids()) for (ItemStack s : grid.stacks()) {
                if (!CityItems.firearm(s.def) || s.charges <= 0 && !hasAmmo(n, s)) continue;
                if (best == null || CityItems.gunClass(s.def) == CityItems.Gun.LONG_GUN && CityItems.gunClass(best.def) != CityItems.Gun.LONG_GUN) best = s;
            }
            if (best != null) { swap(n, best); draws++; }
            return;
        }
        if (city.roles.role(n.id) != dark.role.Roles.Role.MAFIA) return;
        boolean serious = lethal(target) || target != null && n.cs.lastAttacker == target.id && g.time - n.cs.lastHurt < 15;
        if (serious) {
            if (gunIn && (in.charges > 0 || hasAmmo(n, in))) return;
            for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (CityItems.firearm(s.def) && (s.charges > 0 || hasAmmo(n, s))) { swap(n, s); draws++; return; }
        } else if (gunIn) { n.eq.set(ItemDef.Slot.MAIN, null); if (!n.store(in)) g.objects.drop(in, n.x, n.y + 0.1f, n.z); holsters++; }
    }
    private boolean hasAmmo(Npc n, ItemStack gun) {
        var st = CityItems.GUNS.get(gun.def.id);
        return st != null && st.ammo() != null && n.has(st.ammo(), 1);
    }

    /** The stack in hand goes to the pack and the given one (taken from the pack) comes into the hand. */
    private void swap(Npc n, ItemStack want) {
        ItemStack cur = n.eq.get(ItemDef.Slot.MAIN);
        outer:
        for (var grid : n.grids()) for (int i = 0; i < grid.size(); i++) if (grid.get(i) == want) { grid.set(i, null); break outer; }
        n.eq.set(ItemDef.Slot.MAIN, want);
        if (cur != null && !n.store(cur)) g.objects.drop(cur, n.x, n.y + 0.1f, n.z);
        n.sheathed = false;
        n.cs.draw = 0; n.cs.aim = 0;
        if (g.sfx != null && CityItems.firearm(want.def)) g.sfx.play("gun.draw", n.x, n.eyeY(), n.z, 0.5f, 1f, 12);
    }
}
