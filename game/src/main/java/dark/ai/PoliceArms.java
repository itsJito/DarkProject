package dark.ai;

import dark.City;
import dark.item.CityItems;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * What the police carry, and which of it is in hand (gamefixes, no automatic lethal force).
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
        give(g, n, "pistol",true);
        String lg = longGun(key);
        if (lg != null) give(g, n, lg,true);
    }
    /** a member without one is issued one, with spare rounds. */
    public static void arm(Rpg g, Npc n) {
        for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (s.def.id.equals("pistol")) return;
        ItemStack held = n.eq.get(ItemDef.Slot.MAIN);
        if (held != null && held.def.id.equals("pistol")) return;
        give(g, n, "pistol",false);
    }
    private static void give(Rpg g, Npc n, String id, boolean service) {
        ItemDef d = rpg.item.Items.find(id);
        var st = d == null ? null : CityItems.GUNS.get(d.id);
        if (st == null) return;
        ItemStack gun = new ItemStack(d, 1);
        if(service) dark.item.Guns.setMod(gun,"light","flashlight");
        gun.charges = st.magazine();
        gun.origin = g.state.newEntityId();
        if (n.store(gun)) g.state.mint(d, 1);
        ItemDef box = st.ammo();
        if (box != null) for (int i = 0; i < SPARE_BOXES; i++) if (n.store(new ItemStack(box, box.box))) g.state.mint(box, box.box);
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
    public void weaponDown(Actor suspect, boolean voluntary) {
        if(suspect==null || suspect.main()!=null && !suspect.sheathed) return;
        Npc lead=null;
        for(Npc n:g.npcs) {
            if(!n.watch() || !n.loaded || !n.alive || n.asleep() || n.distTo(suspect)>COVER_RANGE) continue;
            if(n.fightTarget!=suspect.id && n.watchTarget!=suspect.id &&
                    !(suspect==g.player && (city.standoff.member(n) || city.enforcement.activelyPursued()))) continue;
            if(!g.ai.canSee(n,suspect)) continue;
            if(lead==null || n.distTo(suspect)<lead.distTo(suspect)) lead=n;
        }
        if(lead==null) return;
        // De-escalate force without removing any incident, witness, charge or arrest.
        forget(suspect.id);
        for(Npc n:g.npcs) if(n.watch() && n.loaded && n.alive &&
                (n.fightTarget==suspect.id || n==lead || n.watchTarget==suspect.id) &&
                (n.fightTarget==0 || n.fightTarget==suspect.id)) {
            ready(n,suspect);
            n.nextThink=0;
        }
        if(voluntary) {
            lead.speechUntil=g.time-1;
            g.ai.say(lead,"Good. Leave it there. Hands up!");
        }
        g.state.commit("WeaponDown",lead.id,suspect.id,dark.world.DevCity.jurisdiction(suspect.x,suspect.z),0,voluntary?"Dropped":"Disarmed");
    }

    private void collectWeapon(Npc n) {
        if(n.fightTarget!=0 || n.reacting || n.restraint!=0 || n.carryBody!=0 || n.cs.staggered>0 || n.duty!=null &&
                n.duty.kind!=rpg.ai.Duty.Kind.SCENE) return;
        for(var object:g.objects.near(n.x,n.z,1.65f)) {
            if(!(object instanceof rpg.objects.GroundItem item) || !item.exists() ||
                    !CityItems.firearm(item.stack.def) || Math.abs(item.y-n.y)>1.15f ||
                    Math.hypot(item.x-n.x,item.z-n.z)>1.65 || g.time-item.rigidSince<1.4 ||
                    !g.vox.clear(n.x,n.eyeY(),n.z,item.x,item.y+.12f,item.z)) continue;
            var locker=dark.law.Evidence.locker(g);
            if(!locker.contents.canAdd(item.stack)) locker.contents.growRows(locker.contents.h+4);
            if(!locker.contents.add(item.stack)) continue;
            city.raids.secured(item.stack,n);
            n.lift(g.time,item);
            item.vanish(g);
            fetching.remove(item.stack.origin);
            if(n.duty!=null && n.duty.incident==0 && n.duty.kind==rpg.ai.Duty.Kind.SCENE) { n.duty=null; n.nextThink=0; }
            city.loadout.dropped.remove(item.stack.origin);
            g.state.commit("WeaponSecured",n.id,item.stack.origin,dark.world.DevCity.jurisdiction(item.x,item.z),locker.id,item.stack.def.name);
            if(g.time-n.lastSaid("Weapon secured.")>10) g.ai.say(n,"Weapon secured.");
            return;
        }
        // nothing at their feet: a loose gun they can see from where they stand gets walked over to and bagged, crime or
        // no crime. a cop strolling past a pistol on the pavement was a fucking joke
        if(n.duty!=null || n.goal==rpg.ai.Brain.Goal.FIGHT || n.hunt!=null || g.law.inCustody(n) || city.raids.oneDown(n)) return;
        for(var object:g.objects.near(n.x,n.z,SPOT_GUN)) {
            if(!(object instanceof rpg.objects.GroundItem item) || !item.exists() || !CityItems.firearm(item.stack.def)
                    || Math.abs(item.y-n.y)>2.5f || Math.hypot(item.x-n.x,item.z-n.z)>SPOT_GUN) continue;
            Long by=fetching.get(item.stack.origin);
            if(by!=null && by!=n.id && g.actor(by) instanceof Npc other && other.alive && other.duty!=null) continue;
            if(!g.vox.sight(n.x,n.eyeY(),n.z,item.x,item.y+.12f,item.z)) continue;
            fetching.put(item.stack.origin,n.id);
            n.duty=new rpg.ai.Duty(rpg.ai.Duty.Kind.SCENE,0,item.x,item.z,0,false,g.time+25,"securing a loose firearm");
            n.nextThink=0;
            if(g.time-n.lastSaid("Gun on the ground. I've got it.")>20) g.ai.say(n,"Gun on the ground. I've got it.");
            return;
        }
    }
    /** How far an officer spots a gun lying about (m), and who is already on their way to which. */
    static final float SPOT_GUN = 15;
    private final java.util.Map<Long,Long> fetching = new java.util.HashMap<>();

    /** Hands on the way to letting a gun go: who, and when it falls. */
    private final java.util.Map<Long,Double> letting = new java.util.HashMap<>();
    public static final float LET_GO = 0.55f;
    /** Lowers the gun and lets it drop. False when there's nothing in the hand to drop. */
    public boolean letGo(Npc n) {
        ItemStack in = n.eq.get(ItemDef.Slot.MAIN);
        if (letting.containsKey(n.id)) return true;
        if (in == null || in.def.natural || n.sheathed || !n.alive || n.reacting) return false;
        letting.put(n.id, g.time + LET_GO);
        return true;
    }
    private void tick() {
        for (var it = letting.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (!(g.actor(e.getKey()) instanceof Npc n)) { it.remove(); continue; }
            ItemStack in = n.eq.get(ItemDef.Slot.MAIN);
            if (!n.alive || !n.loaded || n.reacting || in == null) { n.gunDrop = 0; it.remove(); continue; }
            n.cs.aim = Math.max(0, n.cs.aim - 0.08f);
            n.gunDrop = (float) Math.max(0, Math.min(1, 1 - (e.getValue() - g.time) / LET_GO));
            if (g.time < e.getValue()) continue;
            it.remove();
            n.eq.set(ItemDef.Slot.MAIN, null);
            var fell = g.objects.dropFrom(n, in, 0.6f);
            n.sheathed = true; n.sheatheAt = -99; n.stowingGun = null; n.gunDrop = 0; n.cs.aim = 0; n.cs.draw = 0;
            if (g.sfx != null) g.sfx.play("gun.drop", fell.x, n.y + 0.2f, fell.z, 0.6f, 1f, 14);
            g.state.commit("GunDropped", n.id, in.origin, dark.world.DevCity.jurisdiction(n.x, n.z), 0, in.def.name + " dropped by " + n.name);
            if (CityItems.firearm(in.def)) weaponDown(n, true);
        }
        for (Npc n : g.npcs) if (n.stowingGun != null && n.stowing(g.time) == null) n.stowingGun = null;
    }
    /** Back in the bag (on the floor if there's no room), seen going. */
    private void putAway(Npc n, ItemStack in) {
        boolean out = n.inHand(g.time);
        n.eq.set(ItemDef.Slot.MAIN, null);
        if (!n.store(in)) { g.objects.dropFrom(n, in, 0.3f); n.stow(g.time, null); }
        else if (out) n.stow(g.time, in);
        else { n.sheathed = true; n.stowingGun = null; }
    }
    /** Told to keep it out whatever happens (the checks). */
    public final java.util.Set<Long> keepOut = new java.util.HashSet<>();
    /** Gun out and staying out, whether or not there's anyone to point it at yet. */
    public void shoulder(Npc n) {
        if (midDraw(n) || n.fightTarget != 0) return;
        ItemStack in = n.eq.get(ItemDef.Slot.MAIN), best = in != null && CityItems.firearm(in.def) ? in : null;
        for (var grid : n.grids()) for (ItemStack s : grid.stacks())
            if (CityItems.firearm(s.def) && (s.charges > 0 || hasAmmo(n, s)) && (best == null || CityItems.gunClass(s.def) == CityItems.Gun.LONG_GUN && CityItems.gunClass(best.def) != CityItems.Gun.LONG_GUN)) best = s;
        if (best == null) return;
        if (best == in) unholster(n, in); else { swap(n, best); draws++; }
    }
    /** Hands free for something else: whatever's out goes on the back or the hip, still theirs. */
    public void stowFor(Npc n) {
        if (n.main() == null || n.main().natural || n.sheathed) return;
        n.sheathed = true; n.sheatheAt = g.time; n.cs.aim = 0; n.cs.draw = 0;
    }
    /** The shotgun out, for a door. False if they haven't got one. */
    public boolean shotgun(Npc n) {
        ItemStack in = n.eq.get(ItemDef.Slot.MAIN);
        if (in != null && in.def.id.contains("shotgun")) { unholster(n, in); return in.charges > 0; }
        for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (s.def.id.contains("shotgun") && CityItems.firearm(s.def) && s.charges > 0) { swap(n, s); draws++; return true; }
        return false;
    }
    /** Hands already busy with one: finish that first, or they flap between stick and gun like an idiot. */
    private boolean midDraw(Npc n) { return n.reacting || city.breaches.handsFull(n) || n.lifting(g.time) || letting.containsKey(n.id) || g.time - n.sheatheAt < n.sheatheTime(); }

    public void update() {
        tick();
        if (g.time - tidyAt < 0.5) return;
        tidyAt = g.time; look();
        var p = g.player;
        boolean armed = p.alive && lethal(p);
        // (while they are only being told to put it away, ArmsWatch does the talking; gunpoint is for a wanted suspect)
        boolean reason = city.enforcement.hud()[0] > 0;
        Double shot = shotAt.get(p.id);
        boolean shooting = shot != null && g.time - shot < SHOOTING_NOW;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || !n.watch() || n.asleep()) continue;
            if(!city.standoff.member(n)) collectWeapon(n);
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
            boolean hunting = n.squadPlay == rpg.ai.SquadPlan.Play.MANHUNT && g.time - n.squadAt < 1.5 && n.main() != null && CityItems.firearm(n.main());   // he had a gun when he ran
            if (city.raids.armed(n) || keepOut.contains(n.id) || hunting) { shoulder(n); continue; }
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

    private static boolean carriesGun(Actor a) {
        if (CityItems.firearm(a.main())) return true;
        for (var st : a.inv.stacks()) if (CityItems.firearm(st.def)) return true;
        return false;
    }
    /** Nothing in their hands and either giving up or legging it. Whatever their mates are doing, you don't shoot them for it. */
    public boolean harmless(Actor t) {
        if (!(t instanceof rpg.ai.Npc n)) return false;
        if (n.restraint != 0) return true;
        // Todd: on his arse with a bad leg. Gun on him and shout, till he actually gets his own up at somebody
        if (n.floored(g.time) && !(n.floorWant == rpg.ai.Npc.FloorWant.SHOOT && n.floorAimed)) return true;
        double quit = city.apprehension.quitAt(n.id);
        if (quit >= 0) return !(armed(n) && upAgain(n, quit));
        // legging it with nothing in his hands is a chase. Go by his feet, not by what his head's calling it
        return !armed(n) && (n.goal == rpg.ai.Brain.Goal.FLEE || Math.hypot(n.vx, n.vz) > RUNNING && n.cs.lastAttack < g.time - 2);
    }
    private static final float RUNNING = 2.2f;
    /** Something in his hand right now. Not in his waistband, not in his bag: in his hand. */
    private static boolean armed(Actor t) { return t.main() != null && !t.main().natural && !t.sheathed; }
    /** Said he was done and then thought better of it: fired, or got it up again. A gun on its way to the floor is neither. */
    private boolean upAgain(Npc n, double quit) {
        if (n.gunShotAt > quit) return true;
        if (letting.containsKey(n.id) || n.gunDrop > 0 || n.reacting) return false;
        return g.time - quit > 1 && (n.cs.aim > .5f || n.sheatheAt > quit);
    }
    /** Each copper's own idea of who's had a gun out, and when: what he saw, or what somebody close by shouted. */
    private final java.util.Map<Long, java.util.Map<Long, Double>> seenArmed = new java.util.HashMap<>();
    private static final float SHOUT = 18;
    static final double SEEN_GUN = 6;
    /** By this officer, or by anybody at all when it's nobody's in particular. */
    private boolean seenArmed(Npc by, Actor t) {
        var who = seenArmed.get(t.id); if (who == null) return false;
        if (by != null && by.watch()) { Double s = who.get(by.id); return s != null && g.time - s < SEEN_GUN; }
        for (double s : who.values()) if (g.time - s < SEEN_GUN) return true;
        return false;
    }
    private void look() {
        for (Npc t : g.npcs) {
            if (!t.alive || !t.loaded || t.watch() || t.soldier || !armed(t) || !CityItems.firearm(t.main())) continue;
            java.util.List<Npc> saw = null;
            for (Npc o : g.npcs) if (o.alive && o.loaded && o.watch() && !o.asleep() && o.distTo(t) < 40 && g.ai.canSee(o, t)) { if (saw == null) saw = new java.util.ArrayList<>(); saw.add(o); }
            if (saw == null) continue;
            var who = seenArmed.computeIfAbsent(t.id, k -> new java.util.HashMap<>());
            for (Npc o : g.npcs) if (o.alive && o.loaded && o.watch()) for (Npc s : saw) if (o == s || o.distTo(s) < SHOUT) { who.put(o.id, g.time); break; }
        }
        seenArmed.values().removeIf(m -> { m.values().removeIf(s -> g.time - s > SEEN_GUN); return m.isEmpty(); });
    }
    /** Whether someone poses a lethal threat an officer may answer with a firearm. */
    public boolean lethal(Actor t) { return lethal(null, t); }
    /**
     * Todd: whether he pulls the trigger, which isn't what he's holding. Shouted at, hasn't fired, gun pointing at the floor: thinking, running,
     * whatever, that's a shout and a chase, not two in the back. The second it comes up he's fair game. This was in lethal() for a day and the
     * whole team put their guns away for a stick in front of a woman with a pistol
     */
    public boolean mayFire(Npc by, Actor t) {
        if (!lethal(by, t)) return false;
        if (!(t instanceof Npc n) || city.apprehension.cases.get(n.id) == null && !city.raids.wanted(n)) return true;   // no case yet isn't open season. Simone had hers pointed at the floor
        // it's left his hand, or he's on his way down: whoever's still squeezing stops
        if (!armed(n) || n.gunDrop > 0 || letting.containsKey(n.id)) return false;
        if (city.melee.grapple.of(n) != null) return false;   // somebody's got her
        // half a second after her own shot, gun still up. Two seconds later behind a box with it down isn't "just fired"
        return g.time - n.gunShotAt < .5 && n.cs.aim > .35f && !n.reacting || onSomebody(n);
    }
    /** Up, and there's a person on the end of it. Halfway up and pointing at the wall isn't that. */
    private boolean onSomebody(Npc n) {
        if (n.cs.aim < .5f) return false;
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && o.distTo(n) < 20 && !rpg.ai.Squads.crew(n, o)
                && Math.abs(Math.IEEEremainder(n.yaw - Math.atan2(-(o.x - n.x), -(o.z - n.z)), Math.PI * 2)) < .35) return true;
        var p = g.player; return p.alive && p.distTo(n) < 20 && Math.abs(Math.IEEEremainder(n.yaw - Math.atan2(-(p.x - n.x), -(p.z - n.z)), Math.PI * 2)) < .35;
    }
    /** Who each copper last had good reason to shoot at, and when. He can drop it while the round's in the air. */
    private final java.util.Map<Long, double[]> clear = new java.util.HashMap<>();
    public void cleared(Npc by, Actor t) { clear.put(by.id, new double[]{t.id, g.time}); }
    static final double JUST = 5;
    /** Whether that bullet was all right: he's a killer, he's just fired, or he's laying into somebody with something in his hand. */
    public boolean shotAllowed(Npc by, Actor t) {
        double[] ok = clear.get(by.id); if (ok != null && ok[0] == t.id && g.time - ok[1] <= 1) return true;
        if (t instanceof Npc n && (n.restraint != 0 || city.apprehension.surrendered(n.id) && !armed(n))) return false;
        Double s = shotAt.get(t.id);
        return lethal(t) || s != null && g.time - s < JUST || deadlyAssault(by, t) || armed(t) && g.time - t.cs.lastAttack < 3 && g.law.attacking(t);
    }
    /** As far as this officer knows. */
    public boolean lethal(Npc by, Actor t) {
        if (t == null || !t.alive || harmless(t)) return false;
        if (t instanceof Npc n) {
            if (armed(n)) return CityItems.firearm(n.main()) || n.main().id.equals("grenade") || n.main().id.equals("sticky_bomb");
            // empty hands. He may have been shooting ten seconds ago: he gets covered and shouted at, not shot. The one
            // exception is a crew that's still at it and he's only this second put his away
            if (!seenArmed(by, n) || !carriesGun(n)) return false;
            for (var e : shotAt.entrySet())
                if (g.time - e.getValue() < SEEN_GUN && e.getKey() != n.id && g.actor(e.getKey()) instanceof Npc sh && sh.alive && armed(sh) && sh.distTo(n) < 25 && rpg.ai.Squads.crew(sh, n)) return true;
            return false;
        }
        Double s = shotAt.get(t.id);
        if (s != null && g.time - s < SHOT_MEMORY) return true;
        ItemDef m = t.sheathed ? null : t.main();
        if (m == null) return false;
        if (CityItems.firearm(m)) return true;
        return m.id.equals("grenade") || m.id.equals("sticky_bomb");
    }

    /**
     * Deadly force against this officer: someone with a blade out who has cut or stabbed them in the last few seconds and
     * left them badly hurt. The baton is no answer to a knife that is winning; the gun is (proportion, not a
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
        if (midDraw(n)) return;
        if (!n.watch()) { readyMember(n, target); return; }
        ItemStack in = n.eq.get(ItemDef.Slot.MAIN);
        boolean gunIn = in != null && CityItems.firearm(in.def);
        // (dark.law.Standoff) an officer going in to subdue carries the baton, not the gun
        if ((lethal(n, target) || deadlyAssault(n, target) || hot(n, target)) && !city.standoff.subduing(n)) {
            if (gunIn && (in.charges > 0 || hasAmmo(n, in))) { unholster(n, in); return; }
            ItemStack best = null;
            for (var grid : n.grids()) for (ItemStack s : grid.stacks()) {
                if (!CityItems.firearm(s.def) || s.charges <= 0 && !hasAmmo(n, s)) continue;
                boolean longer = CityItems.gunClass(s.def) == CityItems.Gun.LONG_GUN;
                if (best == null || longer && CityItems.gunClass(best.def) != CityItems.Gun.LONG_GUN) best = s;
            }
            if (best != null) { swap(n, best); draws++; }
        } else if (gunIn && target == null && !city.standoff.subduing(n) && (g.time - n.gunShotAt < 15 || city.firearms.shotsNear(n.x, n.z, 45, 12) > 0)) {
            // lost sight of them for a second: that's no time to go digging for a stick
        } else if (gunIn || in == null && target != null) {
            ItemStack club = null;
            for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (s.def == CityItems.NIGHTSTICK) club = s;
            if (club != null) swap(n, club);
            else if (in != null) { putAway(n, in); }
            if (gunIn) holsters++;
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
            if (target == null && n.soldier) { if (gunIn) { putAway(n, in); holsters++; } return; }
            if (gunIn && (in.charges > 0 || hasAmmo(n, in)) && (!n.soldier || CityItems.gunClass(in.def) == CityItems.Gun.LONG_GUN)) return;
            ItemStack best = null;
            for (var grid : n.grids()) for (ItemStack s : grid.stacks()) {
                if (!CityItems.firearm(s.def) || s.charges <= 0 && !hasAmmo(n, s)) continue;
                if (best == null || CityItems.gunClass(s.def) == CityItems.Gun.LONG_GUN && CityItems.gunClass(best.def) != CityItems.Gun.LONG_GUN) best = s;
            }
            if (best != null) { swap(n, best); draws++; }
            return;
        }
        // (anyone on a crew's books, or anyone else who's walking about with a gun: a hustler shot at with a pistol in his
        // bag used to put his fists up)
        if (city.roles.crew(n.id) == null && !carriesGun(n)) return;
        // (they've been shooting: the gun stays out, whoever just lost theirs)
        boolean serious = lethal(target) || g.time - n.gunShotAt < 15 || target != null && n.cs.lastAttacker == target.id && g.time - n.cs.lastHurt < 15;
        if (serious) {
            if (gunIn && (in.charges > 0 || hasAmmo(n, in))) { unholster(n, in); return; }
            for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (CityItems.firearm(s.def) && (s.charges > 0 || hasAmmo(n, s))) { swap(n, s); draws++; return; }
        } else if (gunIn && !city.raids.standing(n)) { putAway(n, in); holsters++; }
    }
    /** Rounds going off round here and this one's carrying: nobody swaps to a stick because he hasn't fired yet. */
    private boolean hot(Npc n, Actor target) {
        return target instanceof Npc t && t.alive && (armed(t) && CityItems.firearm(t.main()) || seenArmed(n, t)) && city.firearms.shotsNear(n.x, n.z, 45, 12) > 0;
    }
    /** Already on them: out it comes, before they go running at a man with a shotgun. */
    private void unholster(Npc n, ItemStack gun) {
        if (!n.sheathed) return;
        n.sheathed = false; n.sheatheAt = g.time; n.cs.draw = 0; n.cs.aim = 0; draws++;
        if (g.sfx != null) g.sfx.play("gun.draw", n.x, n.eyeY(), n.z, 0.5f, 1f, 12);
    }
    private boolean hasAmmo(Npc n, ItemStack gun) {
        var st = CityItems.GUNS.get(gun.def.id);
        return st != null && st.ammo() != null && n.has(st.ammo(), 1);
    }

    /** The stack in hand goes to the pack and the given one (taken from the pack) comes into the hand. */
    private void swap(Npc n, ItemStack want) {
        ItemStack cur = n.eq.get(ItemDef.Slot.MAIN);
        boolean out = cur != null && n.inHand(g.time);
        outer:
        for (var grid : n.grids()) for (int i = 0; i < grid.size(); i++) if (grid.get(i) == want) { grid.set(i, null); break outer; }
        n.eq.set(ItemDef.Slot.MAIN, want);
        if (cur != null && !n.store(cur)) { g.objects.dropFrom(n, cur, 0.3f); out = false; }
        n.swapTo(g.time, out ? cur : null);
        if (g.sfx != null && CityItems.firearm(want.def)) g.sfx.play("gun.draw", n.x, n.eyeY(), n.z, 0.5f, 1f, 12);
    }
}
