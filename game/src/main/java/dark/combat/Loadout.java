package dark.combat;

import dark.City;
import dark.Data;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Player;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.Container;

/**
 * The carried firearms: a hard limit of two concealed handguns and two long guns, held in the resident's
 * holster (a carried container nobody can see into) or in the hand when drawn - never in the ordinary pack. Every gun
 * keeps its serial (origin), its owner and where it is registered: a gun bought is the buyer's, registered to the
 * Gunstore Locker; a gun picked up from someone else stays theirs. Guns beyond the four live in a locker. Role-issued guns
 * are the organisation's and are recalled when the role ends.
 */
public final class Loadout {
    /** The condition of the body armour worn (0-100; 0 with none): the vest itself keeps it (armour is an item). */
    public float armor() { var v = city.wardrobe.armour(g.player); return v == null ? 0 : v.condition; }

    private final Rpg g;
    private final City city;
    public final int handguns, longGuns;
    /** serial -> where the gun is registered ("gunstore" or "personal"), for the guns the player owns. */
    public final Map<Long, String> registry = new LinkedHashMap<>();
    /** serial -> the role that issued it (police duty pistols). */
    public final Map<Long, String> issued = new LinkedHashMap<>();
    public int selected = -1;
    public long refusals;

    public Loadout(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("loadout");
        handguns = (int) Data.lng(m, "handguns", 2); longGuns = (int) Data.lng(m, "longGuns", 2);
    }

    /** The resident's holster: a carried container (kind vault: never drawn, never looted from the world). */
    public Container holster() {
        Container c = existingHolster();
        if (c != null) return c;
        c = g.objects.add(new Container(g.state.newEntityId(), "holster", "Holster", "vault", 0, -40, 0, 40, city.me));
        c.locked = true;
        return held = c;
    }
    private Container held;
    /** The holster if it exists (remembered while it stays among the world's objects - a load replaces them). */
    Container existingHolster() {
        if (held != null && g.objects.get(held.id) == held) return held;
        held = null;
        for (var o : g.objects.all()) if (o instanceof Container c && "holster".equals(c.def) && c.owner == city.me) return held = c;
        return null;
    }
    /** The long guns slung on the player's back: carried in the holster, not in the hand (a long gun can't be hidden). */
    public List<ItemDef> slung(rpg.actor.Actor a) {
        if (a != g.player || !a.alive) return List.of();
        Container h = existingHolster();
        if (h == null) return List.of();
        List<ItemDef> l = new ArrayList<>(2);
        for (ItemStack s : h.contents.stacks()) if (s != a.stowing(g.time) && CityItems.gunClass(s.def) == CityItems.Gun.LONG_GUN) l.add(dark.item.Guns.visual(s));
        return l;
    }
    /** Top up the registered locker without changing the four carried slots. */
    public int devStock() {
        var grid = gunstoreLocker().contents;
        Map<ItemDef,Integer> lines = new LinkedHashMap<>();
        for (var model : dark.item.Guns.MODELS.values()) {
            lines.put(rpg.item.Items.find(model.id()), 1);
            lines.merge(model.ammo(), Math.max(120, model.magazine()*6), Integer::max);
        }
        for (ItemDef d : List.of(CityItems.KNIFE, CityItems.BAT, CityItems.POOL_CUE, CityItems.AXE,
                CityItems.NIGHTSTICK, CityItems.GRENADE, CityItems.STICKY_BOMB)) lines.put(d, 1);
        int added = 0;
        for (var line : lines.entrySet()) {
            ItemDef d = line.getKey();
            boolean gun = CityItems.firearm(d);
            int missing = line.getValue() - grid.count(d);
            if (gun) {
                for (var s : grid.stacks()) if (s.def == d) s.charges = d.maxCharges;
                if (carried().stream().anyMatch(s -> s.def == d && owns(city.me,s))) continue;
            }
            if (missing <= 0) continue;
            var grant = new ItemStack(d, missing, city.me, false, gun ? g.state.newEntityId() : 0);
            if (gun) grant.charges = d.maxCharges;
            for (int k = 0; k < 4 && !grid.canAdd(grant); k++) grid.growRows(grid.h + 5);
            if (!grid.add(grant)) throw new IllegalStateException("Locker cannot fit " + d.id);
            if (gun) registry.put(grant.origin, "gunstore");
            g.state.mint(d, missing);
            added++;
        }
        return added;
    }

    public static final int LOCKERS = 3;
    /** Number one's the one every old save already has, stuff and all. */
    public Container gunstoreLocker() { return gunstoreLocker(1); }
    public Container gunstoreLocker(int k) { Container c = locker(k == 1 ? "gunlocker" : "gunlocker" + k, "Gun Locker " + k, "gunstore"); c.y = -40; return c; }   // under the map. Up here it was a ghost box askin' you to pick your own lock
    /** Which locker it's filed under. */
    private String fileUnder(Container c) { for (int k = 1; k <= LOCKERS; k++) if (c.def.equals(k == 1 ? "gunlocker" : "gunlocker" + k)) return k == 1 ? "gunstore" : "gunstore" + k; return "personal"; }
    private Container filed(String r) {
        Container p = personalLocker();
        if ("personal".equals(r) && p != null) return p;
        for (int k = 2; k <= LOCKERS; k++) if (("gunstore" + k).equals(r)) return gunstoreLocker(k);
        return gunstoreLocker();
    }
    Container locker(String def, String name, String place) {
        for (var o : g.objects.all()) if (o instanceof Container c && def.equals(c.def) && c.owner == city.me) return c;
        float[] at = DevCity.place(place).point("locker");
        Container c = g.objects.add(new Container(g.state.newEntityId(), def, name, "vault", at[0], DevCity.FLOOR, at[2], 100, city.me));
        c.locked = true;
        return c;
    }
    /** The personal storage locker of the resident's home (null without one). */
    public Container personalLocker() { var u = city.leases.home(city.me); return u == null ? null : u.locker; }

    /** Every firearm the player carries: in the holster and in the hand. Four at most. */
    public List<ItemStack> carried() {
        List<ItemStack> l = new ArrayList<>();
        for (ItemStack s : holster().contents.stacks()) if (CityItems.firearm(s.def)) l.add(s);
        ItemStack hand = g.player.eq.get(ItemDef.Slot.MAIN);
        if (hand != null && CityItems.firearm(hand.def)) l.add(hand);
        return l;
    }
    public int count(CityItems.Gun kind) { int n = 0; for (ItemStack s : carried()) if (CityItems.gunClass(s.def) == kind) n++; return n; }
    /** Null when one more of this gun can be carried, else why not (the third of a class, the fifth gun). */
    public String room(ItemDef d) {
        CityItems.Gun k = CityItems.gunClass(d);
        if (k == null) return null;
        if (carried().size() >= handguns + longGuns) return "Four guns already";
        if (k == CityItems.Gun.HANDGUN && count(k) >= handguns) return "Only " + handguns + " handguns";
        if (k == CityItems.Gun.LONG_GUN && count(k) >= longGuns) return "Only " + longGuns + " long guns";
        return null;
    }
    /** Takes a gun into the holster, enforcing the limit; false (and nothing moved) if there is no room. */
    public boolean carry(ItemStack s) {
        String why = room(s.def);
        if (why != null) { refusals++; city.notices.refuse(why); return false; }
        if (!holster().keep(s)) { refusals++; return false; }
        return true;
    }
    public boolean owns(long who, ItemStack s) { return s != null && s.owner == who && registry.containsKey(s.origin) && !issued.containsKey(s.origin); }

    // ------------------------------------------------------------------ in the field: a suppressor or a light, nothing else
    /** The light's on. Off again after a load, so nobody walks out of a save lit up like a Christmas tree. */
    public boolean lit;
    /** The switch, with the gun up. */
    public void lamp() {
        var s = drawn(); if (s == null || g.player.sheathed || !dark.item.Guns.hasLight(s)) { if (lit) lit = false; return; }
        if (!g.controller.aimHeld) return; lit = !lit; if (g.sfx != null) g.sfx.play("gun.dry", g.player.x, g.player.chestY(), g.player.z, .25f);
    }
    private boolean packs(ItemDef d) { var t = new rpg.item.Inventory(g.player.inv.w, g.player.inv.h); for (var st : g.player.inv.stacks()) t.add(st.copy(st.amount)); return t.add(new ItemStack(d, 1)); }
    public boolean fitted(ItemStack gun, String part) { return part.equals(dark.item.Guns.mod(gun, dark.item.Guns.PARTS.get(part).slot())); }
    /** Chris: no swapping kit with rounds coming in. Null: go on then. */
    public String why(ItemStack gun, String part) {
        var m = dark.item.Guns.model(gun.def); var p = dark.item.Guns.PARTS.get(part); if (m == null || !dark.item.Guns.compatible(m, p)) return "Doesn't fit";
        if (!owns(city.me, gun)) return "Not yours";
        if (city.firearms.firedWithin(6) || g.time - g.player.cs.lastHurt < 6 || g.player.cs.busy() || g.player.cs.reload > 0) return "Not now";
        var item = dark.item.Guns.partItem(part); if (fitted(gun, part)) return packs(item) ? null : "No room";
        if (dark.item.Guns.mod(gun, p.slot()) != null) return "Muzzle's taken";
        var need = dark.item.Guns.missing(m, dark.item.Guns.mods(gun), p); if (!need.isEmpty()) return "Needs " + need.getFirst().name().toLowerCase(java.util.Locale.ROOT);
        return g.player.has(item, 1) ? null : "Not on you";
    }
    /** On if it's off, off if it's on. The part comes out of the pack and goes back in it. */
    public String field(ItemStack gun, String part) {
        String no = why(gun, part); if (no != null) return no; var p = dark.item.Guns.PARTS.get(part); boolean off = fitted(gun, part);
        if (off) { dark.item.Guns.setMod(gun, p.slot(), null); g.give(g.player, dark.item.Guns.partItem(part), 1); if (part.equals("flashlight")) lit = false; } else { g.player.takeItems(dark.item.Guns.partItem(part), 1); g.state.burn(dark.item.Guns.partItem(part), 1); dark.item.Guns.setMod(gun, p.slot(), part); }
        g.player.use(g.time, rpg.actor.Actor.Use.TYPE, 1.1f, g.player.x - (float) Math.sin(g.player.yaw) * .4f, g.player.chestY() - .15f, g.player.z - (float) Math.cos(g.player.yaw) * .4f);
        if (g.sfx != null) g.sfx.play("gun.draw", g.player.x, g.player.chestY(), g.player.z, .4f);
        g.state.commit("GunModified", city.me, gun.origin, dark.world.DevCity.CITY, 0, gun.def.name + ": " + p.name() + (off ? " off" : " on") + ", in the field"); return null;
    }

    /** A gun bought at the licensed counter: owned, given a serial, registered to the Gunstore Locker; carried if there is room. */
    public ItemStack bought(ItemDef d) {
        long serial = g.state.newEntityId();
        ItemStack s = new ItemStack(d, 1, city.me, false, serial);
        s.charges = CityItems.GUNS.get(d.id).magazine();
        g.state.mint(d, 1);
        registry.put(serial, "gunstore");
        if (room(d) == null && holster().keep(s)) return s;
        gunstoreLocker().keep(s);
        city.notices.post(d.name + ": sent to your locker");
        return s;
    }

    // ------------------------------------------------------------------ guns go to their slot, never the pack
    /**
     * A gun that lands in the pack (picked up, looted, handed over, bought) goes straight to its place on the weapon
     * wheel: a free slot of its class if there is one, otherwise it takes the place of a gun of that class - the one in
     * hand if it is that class, else the last of them - and the gun it replaces is dropped at the resident's feet as a
     * physical item (keeping its owner and serial, so it can be picked up again).
     */
    public void update(float dt) {
        dropTick();
        if (g.player.rack == null) { var p = g.player; p.rack = (s, test) -> { if (!CityItems.firearm(s.def) || !p.alive || g.law.inCustody(p)) return false; if (!test) slot(s); return true; }; }   // full pockets don't stop him pickin' up a gun. It was never goin' in there
        if (!g.player.alive || g.law.inCustody(g.player)) return;
        for (var grid : g.player.grids())
            for (int i = 0; i < grid.size(); i++) {
                ItemStack s = grid.get(i);
                if (s == null || !CityItems.firearm(s.def)) continue;
                grid.set(i, null);
                slot(s);
            }
    }
    /** Puts a gun in its wheel slot, swapping out (and dropping) a gun of the same class when the class is full. */
    public void slot(ItemStack s) {
        if (room(s.def) == null && holster().keep(s)) { city.notices.post("New weapon: " + s.def.name); return; }
        CityItems.Gun kind = CityItems.gunClass(s.def);
        ItemStack out = drawn() != null && CityItems.gunClass(drawn().def) == kind ? drawn() : null;
        if (out == null) for (ItemStack c : slots()) if (c != null && CityItems.gunClass(c.def) == kind) out = c;
        if (out == null) { g.objects.drop(s, g.player.x, g.player.y + 0.6f, g.player.z); return; }
        boolean inHand = out == drawn();
        if (inHand) g.player.eq.set(ItemDef.Slot.MAIN, null);
        else { int at = indexIn(holster(), out); if (at >= 0) holster().contents.set(at, null); }
        float fx = (float) -Math.sin(g.player.yaw), fz = (float) -Math.cos(g.player.yaw);
        g.objects.drop(out, g.player.x + fx * 0.7f, g.player.y + 0.6f, g.player.z + fz * 0.7f);
        g.state.commit("GunDropped", city.me, out.origin, DevCity.CITY, 0, out.def.name + " replaced by " + s.def.name);
        if (inHand) g.player.eq.set(ItemDef.Slot.MAIN, s); else holster().keep(s);
        city.notices.post("Swapped: " + out.def.name + " for " + s.def.name);
    }

    // ------------------------------------------------------------------ drawing and the four-slot selector
    public List<ItemStack> slots() {
        List<ItemStack> l = new ArrayList<>(java.util.Collections.nCopies(4, (ItemStack) null));
        int h = 0, lg = 2;
        // by serial within each class: a gun keeps its slot whether it is in the holster or in the hand
        List<ItemStack> guns = carried();
        guns.sort(java.util.Comparator.comparingLong(s -> s.origin));
        for (ItemStack s : guns) { if (CityItems.gunClass(s.def) == CityItems.Gun.HANDGUN && h < 2) l.set(h++, s); else if (lg < 4) l.set(lg++, s); }
        return l;
    }
    /** Draws a carried gun into the hand (what was there goes back to the holster or the pack). */
    public String draw(ItemStack s) {
        if (s == null) return "Empty slot";
        if (g.law.inCustody(g.player)) return "In custody";
        if (!g.player.alive || g.player.reacting) return "Not now";
        ItemStack hand = g.player.eq.get(ItemDef.Slot.MAIN);
        if (hand == s) return null;
        boolean wasOut = g.player.inHand(g.time);
        int i = indexIn(holster(), s);
        if (i < 0) return "Not holstered";
        holster().contents.set(i, null);
        if (hand != null) { g.player.eq.set(ItemDef.Slot.MAIN, null); if (CityItems.firearm(hand.def) ? !holster().keep(hand) : !g.player.store(hand)) g.objects.drop(hand, g.player.x, g.player.y, g.player.z); }
        g.player.eq.set(ItemDef.Slot.MAIN, s);
        // (gamefixes) a gun is aimed with both hands: whatever was in the off hand goes back into the pack, and stays there
        stowOffHand(g.player);
        g.player.stowingGun = null;
        lastDrawnOrigin = s.origin;
        boolean traded = hand != null && wasOut;
        // drawn from the selector: out in the hand now (the draw is quick; a recent holstering never leaves it put away)
        if (traded) { g.player.swapTo(g.time, hand); g.ai.arms.shown(g.player, rpg.ai.Arms.Kind.DRAW); }
        else if (g.player.sheathed && !g.combat.sheathe(g.player, false)) { g.player.sheathed = false; g.player.sheatheAt = g.time; g.ai.arms.shown(g.player, rpg.ai.Arms.Kind.DRAW); }
        if (g.sfx != null) g.sfx.play("gun.draw", g.player.x, g.player.eyeY(), g.player.z, 0.5f, 1f, 12);
        g.state.commit("GunDrawn", city.me, s.origin, DevCity.CITY, 0, s.def.name);
        return null;
    }
    /**
     * Puts the gun in hand away into the holster (gamefixes): the hands are then bare fists, relaxed - a punch is one press
     * away and the aim button targets people (KLASP) instead of drawing. A reload under way stops where it is.
     */
    public void holsterHand() {
        Player p = g.player;
        ItemStack hand = p.eq.get(ItemDef.Slot.MAIN);
        if (hand == null || !CityItems.firearm(hand.def)) return;
        city.firearms.interruptReload(p);
        p.eq.set(ItemDef.Slot.MAIN, null);
        p.stowingGun = holster().keep(hand) ? hand : null;
        if (p.stowingGun == null) g.objects.drop(hand, p.x, p.y, p.z);
        p.sheathed = true; p.sheatheAt = g.time; p.cs.aim = 0; p.cs.draw = 0;
        if (g.sfx != null) g.sfx.play("sheathe", p.x, p.y + 1.0f, p.z, 0.45f);
        g.state.commit("GunHolstered", city.me, hand.origin, DevCity.CITY, 0, hand.def.name);
    }
    /**
     * The holster key: a gun in hand goes to the holster (fists); otherwise a melee weapon is put away or taken out, and
     * bare fists come up or relax.
     */
    public void holsterKey() {
        Player p = g.player;
        if (!p.alive || g.law.inCustody(p)) return;
        if (drawn() != null) { holsterHand(); return; }
        if (p.sheathable()) { unwield(p); return; }
        g.combat.sheathe(p, !p.sheathed);
    }
    /**
     * Puts a melee weapon (and anything in the off hand) away into the pack (an active melee item is in an
     * equipment slot; put away, its place is the inventory grid again): the hands are then bare, relaxed fists.
     */
    public void unwield(Player p) {
        if (p.cs.phase != rpg.actor.Actor.Combat.Phase.IDLE || p.reacting) return;
        ItemStack hand = p.eq.get(ItemDef.Slot.MAIN);
        String name = hand != null ? hand.def.name : null;
        if (hand != null && !hand.def.natural && !CityItems.firearm(hand.def)) {
            p.eq.set(ItemDef.Slot.MAIN, null);
            boolean out = p.inHand(g.time);
            if (!p.store(hand)) { g.objects.drop(hand, p.x, p.y, p.z); p.stowingGun = null; }
            else p.stowingGun = out ? hand : null;
        }
        String off = stowOffHand(p);
        if (name == null) name = off;
        p.cs.blocking = false; p.cs.aim = 0; p.cs.draw = 0; p.cs.charge = 0;
        p.sheathed = true; p.sheatheAt = g.time;
        if (g.sfx != null) g.sfx.play("sheathe", p.x, p.y + 1.0f, p.z, 0.45f);
        if (name != null) g.state.commit("MeleeStowed", city.me, 0, DevCity.CITY, 0, name);
    }
    /** Empties the off hand into the pack (dropped at the feet if the pack is full); the item's name, or null. */
    String stowOffHand(Player p) {
        ItemStack off = p.eq.get(ItemDef.Slot.OFF);
        if (off == null || off.def.natural) return null;
        p.eq.set(ItemDef.Slot.OFF, null);
        if (!p.store(off)) g.objects.drop(off, p.x, p.y, p.z);
        return off.def.name;
    }
    static int indexIn(Container c, ItemStack s) { for (int i = 0; i < c.contents.size(); i++) if (c.contents.get(i) == s) return i; return -1; }
    /** Choose the next explicit draw without showing a weapon to the clerk. */
    public void selectHolstered(ItemStack gun) {
        if (indexIn(holster(), gun) >= 0) lastDrawnOrigin = gun.origin;
    }

    /** The gun last drawn, if it is still carried in the holster (what an explicit draw from social focus brings out). */
    public ItemStack lastDrawn() {
        for (ItemStack s : holster().contents.stacks()) if (s != null && s.origin == lastDrawnOrigin) return s;
        return null;
    }
    private long lastDrawnOrigin = -1;
    public ItemStack drawn() { ItemStack h = g.player.eq.get(ItemDef.Slot.MAIN); return h != null && CityItems.firearm(h.def) ? h : null; }

    // ------------------------------------------------------------------ lockers
    /** Moves a carried gun into a locker (where the player stands at one). */
    public String store(ItemStack s, Container locker) {
        if (s == drawn()) holsterHand();
        int i = indexIn(holster(), s);
        if (i < 0) return "Not carried";
        if (!locker.contents.canAdd(s)) return "Locker full";
        holster().contents.set(i, null);
        locker.keep(s);
        if (owns(city.me, s)) registry.put(s.origin, fileUnder(locker));
        return null;
    }
    public String retrieve(ItemStack s, Container locker) {
        String why = room(s.def);
        if (why != null) return why;
        int i = indexIn(locker, s);
        if (i < 0) return "Not in here";
        locker.contents.set(i, null);
        holster().keep(s);
        return null;
    }
    /** Where a gun the player owns goes back to (its registered locker; the Gunstore Locker if the home locker is gone). */
    public Container registeredLocker(ItemStack s) {
        return filed(registry.getOrDefault(s.origin, "gunstore"));
    }

    // ------------------------------------------------------------------ issue, recall, arrest, death
    /** Role-issued equipment (the police's duty pistol): the organisation's, never the player's, recalled on leaving. */
    public void issue(long who, dark.role.Roles.Role role) {
        if (who != city.me || role != dark.role.Roles.Role.LAW_ENFORCEMENT) return;
        if (room(CityItems.PISTOL) != null) { city.notices.post("Duty pistol: held at the station, holster's full"); return; }
        long serial = g.state.newEntityId();
        ItemStack s = new ItemStack(CityItems.PISTOL, 1, 0, false, serial);
        s.charges = 12;
        g.state.mint(CityItems.PISTOL, 1);
        issued.put(serial, role.name());
        holster().keep(s);
        city.notices.post("Issued: duty pistol");
        // the nightstick: the department's too, carried in the pack
        long baton = g.state.newEntityId();
        ItemStack n = new ItemStack(CityItems.NIGHTSTICK, 1, 0, false, baton);
        if (g.player.inv.add(n)) { g.state.mint(CityItems.NIGHTSTICK, 1); issued.put(baton, role.name()); }
    }
    public void recall(long who, dark.role.Roles.Role role) {
        if (who != city.me) return;
        for (var e : new ArrayList<>(issued.entrySet())) {
            if (!e.getValue().equals(role.name())) continue;
            if (removeSerial(e.getKey())) issued.remove(e.getKey());
        }
    }
    boolean removeSerial(long serial) {
        ItemStack hand = g.player.eq.get(ItemDef.Slot.MAIN);
        if (hand != null && hand.origin == serial) { g.player.eq.set(ItemDef.Slot.MAIN, null); g.state.burn(hand.def, 1); return true; }
        for (int i = 0; i < g.player.inv.size(); i++) { ItemStack s = g.player.inv.get(i); if (s != null && s.origin == serial) { g.player.inv.set(i, null); g.state.burn(s.def, 1); return true; } }
        for (var o : g.objects.all()) if (o instanceof Container c) for (int i = 0; i < c.contents.size(); i++) { ItemStack s = c.contents.get(i); if (s != null && s.origin == serial && CityItems.firearm(s.def)) { c.contents.set(i, null); g.state.burn(s.def, 1); return true; } }
        return false;
    }
    /** At an arrest: owned guns the arrested carried go back to their registered locker (unowned ones are seized as evidence). */
    public int secureFrom(Container escrow) {
        int n = 0;
        // the holster's guns were not in the pack the arrest took: take them now
        Container h = holster();
        for (int i = 0; i < h.contents.size(); i++) { ItemStack s = h.contents.get(i); if (s == null) continue; h.contents.set(i, null); if (!escrow.keep(s)) g.state.burn(s.def, s.amount); }
        for (int i = 0; i < escrow.contents.size(); i++) {
            ItemStack s = escrow.contents.get(i);
            if (s == null || !CityItems.firearm(s.def)) continue;
            if (issued.containsKey(s.origin)) { escrow.contents.set(i, null); g.state.burn(s.def, 1); issued.remove(s.origin); continue; }
            if (!owns(city.me, s)) continue;
            escrow.contents.set(i, null);
            registeredLocker(s).keep(s);
            n++;
        }
        return n;
    }
    /** At a death: owned guns to their lockers; unowned and issued guns lost; carried stash bags lost. Returns {owned, lost, bags}. */
    public int[] onDeath() {
        int owned = 0, lost = 0, bags = 0;
        List<ItemStack> guns = new ArrayList<>(carried());
        ItemStack hand = drawn();
        if (hand != null) g.player.eq.set(ItemDef.Slot.MAIN, null);
        Container h = holster();
        for (ItemStack s : guns) {
            int i = indexIn(h, s);
            if (i >= 0) h.contents.set(i, null);
            if (owns(city.me, s)) { registeredLocker(s).keep(s); owned++; }
            else { g.state.burn(s.def, 1); issued.remove(s.origin); lost++; }
        }
        for (var grid : g.player.grids()) for (int i = 0; i < grid.size(); i++) {
            ItemStack s = grid.get(i);
            if (s != null && s.def == CityItems.STASH_BAG) {
                grid.set(i, null);
                if (s.inner != null) for (ItemStack in : s.inner.stacks()) g.state.burn(in.def, in.amount);
                g.state.burn(s.def, s.amount); bags++;
            }
        }
        for (var bag : new ItemDef.Slot[]{ItemDef.Slot.BACK, ItemDef.Slot.DUFFEL}) { ItemStack s = g.player.eq.get(bag); if (s != null) { g.player.eq.set(bag, null); g.state.burnWhole(s); bags++; } }
        return new int[]{owned, lost, bags};
    }

    // ------------------------------------------------------------------ dropping from the selector
    /** An owned gun left in the world: where it was dropped (a last-known marker, never live tracking). */
    public record Dropped(long origin, String name, float x, float z, double at) {}
    /** The owned guns the player has dropped and not yet reclaimed, by serial. */
    public final Map<Long, Dropped> dropped = new LinkedHashMap<>();
    /** The drop under way: the gun, and when its animation commits the transfer (-1: none). */
    private ItemStack dropping; private double dropAt = -1;
    static final float DRAW_FOR_DROP = 0.45f, DROP_ANIM = 0.4f;

    /**
     * The Drop key over a carried gun in the selector: a stowed gun is drawn first (its draw), then let go (the drop
     * animation); on the animation's commit the same instance - its rounds, modifications and condition - goes to the
     * ground. Cancelled before the commit (death, custody, the gun no longer in hand), nothing has moved.
     */
    public String dropFromWheel(ItemStack s) {
        Player p = g.player;
        if (s == null) return "Empty slot";
        if (!p.alive || g.law.inCustody(p)) return "Not now";
        if (p.reacting) return "Not now";
        if (dropping != null) return null;
        if (s != drawn()) {
            String why = draw(s);
            if (why != null) return why;
            dropAt = g.time + DRAW_FOR_DROP + DROP_ANIM;
        } else dropAt = g.time + DROP_ANIM;
        dropping = s;
        return null;
    }
    /** Whether a drop is under way (the arm lowers the gun). */
    public float dropping() { return dropping == null ? 0 : (float) Math.max(0, Math.min(1, 1 - (dropAt - g.time) / DROP_ANIM)); }
    /** The gun in hand knocked out of it (an officer's take-down): it falls where the player stands, as a drop does. */
    public void knockedFromHand(String why) {
        ItemStack s = drawn();
        if (s == null) return;
        Player p = g.player;
        city.firearms.interruptReload(p);
        dropping = null; dropAt = -1;
        p.eq.set(ItemDef.Slot.MAIN, null);
        p.sheathed = true; p.sheatheAt = g.time; p.cs.aim = 0; p.cs.draw = 0;
        var fell = g.objects.dropFrom(p, s, 1.8f);
        float x = fell.x, z = fell.z;
        if (g.sfx != null) g.sfx.play("gun.drop", x, p.y + 0.2f, z, 0.6f, 1f, 14);
        if (owns(city.me, s)) dropped.put(s.origin, new Dropped(s.origin, s.def.name, x, z, g.time));
        g.state.commit("GunDropped", city.me, s.origin, DevCity.CITY, 0, s.def.name + " knocked away: " + why);
        city.policeArms.weaponDown(p,false);
        city.notices.post("Disarmed: " + s.def.name);
    }
    private void dropTick() {
        g.player.gunDrop = dropping();
        if (g.player.stowingGun != null && g.player.stowing(g.time) == null) g.player.stowingGun = null;
        if (dropping == null) return;
        Player p = g.player;
        if (!p.alive || g.law.inCustody(p) || drawn() != dropping) { dropping = null; dropAt = -1; return; }
        if (g.time < dropAt) return;
        ItemStack s = dropping; dropping = null; dropAt = -1;
        city.firearms.interruptReload(p);
        p.eq.set(ItemDef.Slot.MAIN, null);
        p.sheathed = true; p.sheatheAt = g.time; p.cs.aim = 0; p.cs.draw = 0;
        var fell = g.objects.dropFrom(p, s, 0.5f);
        float x = fell.x, z = fell.z;
        if (g.sfx != null) g.sfx.play("gun.drop", x, p.y + 0.2f, z, 0.6f, 1f, 14);
        if (owns(city.me, s)) dropped.put(s.origin, new Dropped(s.origin, s.def.name, x, z, g.time));
        g.state.commit("GunDropped", city.me, s.origin, DevCity.CITY, 0, s.def.name + " dropped from the selector");
        city.policeArms.weaponDown(p,true);
        city.notices.post("Dropped: " + s.def.name);
    }
    /**
     * Opening the registered weapons locker reclaims the owned guns dropped in the world: the same instance, still lying
     * where it was left (unclaimed, not held, not seized), moves into the locker and its marker goes. One no longer there
     * is reported unavailable - nothing is recreated.
     */
    public int reclaim(Container locker) {
        int n = 0;
        for (var it = dropped.values().iterator(); it.hasNext(); ) {
            Dropped d = it.next();
            rpg.objects.GroundItem lying = null;
            for (var o : g.objects.all()) if (o instanceof rpg.objects.GroundItem gi && gi.exists() && gi.stack.origin == d.origin() && gi.stack.owner == city.me) { lying = gi; break; }
            if (lying == null) { it.remove(); city.notices.post("Gone: " + d.name()); continue; }
            String home = registry.get(d.origin());
            Container target = filed(home);
            if (target != locker || !locker.contents.canAdd(lying.stack)) continue;
            ItemStack s = lying.stack;
            lying.vanish(g);
            locker.keep(s);
            it.remove(); n++;
            g.state.commit("GunReclaimed", city.me, s.origin, DevCity.CITY, 0, s.def.name);
        }
        return n;
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> r = new LinkedHashMap<>(); registry.forEach((k, v) -> r.put(String.valueOf(k), v));
        Map<String, Object> is = new LinkedHashMap<>(); issued.forEach((k, v) -> is.put(String.valueOf(k), v));
        m.put("registry", r); m.put("issued", is);
        List<Object> dr = new ArrayList<>();
        for (Dropped d : dropped.values()) dr.add(List.of(String.valueOf(d.origin()), d.name(), (double) d.x(), (double) d.z(), d.at()));
        m.put("dropped", dr);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        registry.clear(); issued.clear();
        ((Map<String, Object>) m.getOrDefault("registry", Map.of())).forEach((k, v) -> registry.put(Long.parseLong(k), String.valueOf(v)));
        ((Map<String, Object>) m.getOrDefault("issued", Map.of())).forEach((k, v) -> issued.put(Long.parseLong(k), String.valueOf(v)));
        dropped.clear(); dropping = null; dropAt = -1; lit = false;
        for (Object o : (List<Object>) m.getOrDefault("dropped", List.of())) { List<Object> v = (List<Object>) o; long id = Long.parseLong(String.valueOf(v.get(0)));
            dropped.put(id, new Dropped(id, String.valueOf(v.get(1)), ((Number) v.get(2)).floatValue(), ((Number) v.get(3)).floatValue(), ((Number) v.get(4)).doubleValue())); }
    }
}
