package dark.combat;

import dark.City;
import dark.item.CityItems;
import dark.item.Guns;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.combat.CombatSystem;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * Shooting: a firearm in the hand is shouldered and fired as the inherited crossbow is (its aim and stance), but
 * the round flies at once along the sight line - the first body or wall in its path within the gun's range takes it. The
 * hit goes through the combat system's own resolution, so witnesses, the law, conduct and the downed state all follow from
 * it as from any blow. The magazine empties a round at a time and reloads from a box of rounds carried. A gun drawn in the
 * street is seen: residents nearby grow wary, the police watch, and a long gun drawn is worse.
 */
public final class Firearms {
    private final Rpg g;
    private final City city;
    public long shots, hits, heldFire;
    /** Rounds fired, by who fired them (an actor id). */
    public final java.util.Map<Long, Long> firedBy = new java.util.HashMap<>();
    /** Who each of them meant to hit with the last one. */
    public final java.util.Map<Long, Long> aimedAt = new java.util.HashMap<>();
    /**
     * Crossfire discipline for trained shooters (police, SWAT, soldiers): the first person of no quarrel inside the
     * shot's danger zone, or null when it is clear. The zone is the gun's cone of fire plus a body's width, from the
     * muzzle to the target and on past it as the backstop (a miss or a through-and-through keeps going), as officers
     * are trained to check what is behind the target before they fire.
     */
    public Actor unsafeShot(Actor shooter, Actor target) {
        ItemStack gun = shooter.eq.get(ItemDef.Slot.MAIN);
        if (gun == null || !CityItems.firearm(gun.def)) return null;
        float spread = cone(shooter, gun);
        float dx = target.x - shooter.x, dz = target.z - shooter.z;
        float len = (float) Math.hypot(dx, dz);
        if (len < 0.5f) return null;
        return inDanger(shooter, target, dx / len, dz / len, len, spread);
    }
    /** Same check down the barrel's real line, which a wobble or a runner can pull well off the target. */
    /**
     * Someone with a gun out pointed at this shooter or at the police: part of the fight, not a bystander. Five gunmen
     * shoulder to shoulder used to shield each other completely - every officer's line crossed one who "wasn't the target".
     */
    public boolean armedThreat(Actor shooter, Actor o) {
        if (o instanceof rpg.ai.Npc cuffed && held(cuffed)) return false;
        if (!(o instanceof rpg.ai.Npc n) || !n.alive || n.sheathed || n.fightTarget == 0 || !CityItems.firearm(n.main())) return false;
        if (shooter instanceof rpg.ai.Npc own && rpg.ai.Squads.crew(own, n)) return false;   // he's aiming at the same bastards you are
        if (shooter instanceof rpg.ai.Npc badge && (badge.watch() || badge.soldier) && (n.watch() || n.soldier)) return false;   // next town's deputy is still a deputy
        Actor at = g.actor(n.fightTarget);
        return at == shooter || at instanceof rpg.ai.Npc p && (p.watch() || p.soldier);
    }
    /** In cuffs he's nobody's target, whatever he was doing a minute ago. */
    private boolean held(rpg.ai.Npc n) { return n.restraint != 0 || g.law.inCustody(n); }
    private Actor unsafeLine(Actor shooter, Actor target, float yaw) {
        ItemStack gun = shooter.eq.get(ItemDef.Slot.MAIN);
        float len = (float) Math.hypot(target.x - shooter.x, target.z - shooter.z);
        return len < 0.5f ? null : inDanger(shooter, target, (float) -Math.sin(yaw), (float) -Math.cos(yaw), len, cone(shooter, gun));
    }
    /** How far off the line a round can really go: up on the sights or not, their nerve, their bad arm. The safety check and the shot use the same number. */
    private float cone(Actor a, ItemStack gun) {
        boolean aimed = a == g.player ? g.controller.aimHeld : a.cs.aim >= 0.85f;
        return Guns.spread(gun, aimed) * (a == g.player ? city.cover.spread() * steady() : FightStyle.spread(g, a)) * (1 + 1.5f * a.hurtArms()) * a.drug(dark.life.Habits.Stat.SPREAD);
    }
    /** What the last few rounds did to his aim. The first one goes where it's pointed, and it's gone half a second after he lets up. */
    public float bloom; private static final float BLOOM = 1.2f;
    /** Chris: feet, knees and trigger finger. Stood still is 1, a flat run about twice that, on a knee a bit better. */
    public float steady() {
        var p = g.player; float pace = (float) Math.min(6, Math.hypot(p.vx, p.vz));
        return (1 + .17f * pace) * (p.sneaking && pace < 2.5f ? .8f : 1) * (p.grounded ? 1 : 1.8f) * (1 + bloom);
    }
    /** How wide the player's next one could go (radians), for the crosshair. */
    public float cone() { var gun = city.loadout.drawn(); return gun == null ? 0 : cone(g.player, gun); }
    private Actor inDanger(Actor shooter, Actor target, float dx, float dz, float len, float spread) {
        float ox = shooter.x, oz = shooter.z;
        ItemStack gun = shooter.eq.get(ItemDef.Slot.MAIN);
        float reach = gun == null ? len : Math.min(len + FAR_BACKSTOP, Guns.range(gun));   // past that it's just litter
        Actor worst = null; float nearest = Float.MAX_VALUE;
        for (Actor v : g.actors()) {
            if (v == shooter || v == target || !v.alive || v instanceof rpg.ai.Npc n && (!n.loaded || !held(n) && (g.ai.hostile(shooter, n) || armedThreat(shooter, n)))) continue;   // the wounded on the ground are still in the way (a downed bystander by the gunman)
            if (v == g.player && g.ai.hostile(shooter, v)) continue;
            if (Math.abs(v.y - (target == null ? shooter : target).y) > 2.5f) continue;
            // where they stand, and where they will be by the time the round is away (someone running for cover crosses
            // the line in the moment between the decision and the trigger)
            float along = Float.NaN;
            for (float ahead : LEAD) {
                float px = v.x + v.vx * ahead, pz = v.z + v.vz * ahead;
                float a = (px - ox) * dx + (pz - oz) * dz;
                if (a < 0.4f || a > Math.max(len, reach)) continue;
                float across = Math.abs((px - ox) * dz - (pz - oz) * dx);
                if (across > BODY + a * (float) Math.tan(Math.min(0.2f, spread)) ) continue;   // anywhere the pattern spreads: a shell doesn't care who it was meant for
                // behind the target, a body hidden by a wall is out of harm's way
                if (a > len && !(target == null ? g.vox.sight(ox, shooter.chestY(), oz, px, v.chestY(), pz) : g.vox.sight(target.x, target.chestY(), target.z, px, v.chestY(), pz))) continue;
                along = a; break;
            }
            if (Float.isNaN(along)) continue;
            if (along < nearest) { nearest = along; worst = v; }
        }
        if (worst != null && nearest > len + 15) heldFar++;
        return worst;
    }
    /** How far past the target the backstop is checked (m), and the half-width of a body in the line (m). */
    /** Lines refused only because of somebody well behind the target (for the checks). */
    public long heldFar;
    static final float FAR_BACKSTOP = 70, BODY = 0.55f;
    /** The moments ahead (s) a moving body is checked at: now, and where it will be as the trigger is pulled. */
    static final float[] LEAD = {0, 0.25f, 0.5f};
    /** The latest hits: shooter, struck, who the shooter was after (actor ids), when (ms), how far (cm), and whether the struck was an armed threat or hostile to them. */
    public final java.util.List<long[]> hitLog = new java.util.ArrayList<>();
    private double reloadUntil = -1, shownAt = -99, dryAt = -99;

    public Firearms(Rpg g, City city) { this.g = g; this.city = city; }

    /** Rounds still to come of a burst (the burst rifle): fired as the gun's cycle allows, along the same aim. */
    private int burstLeft; private boolean bursting; private float burstYaw, burstPitch; private Actor burstBy;
    /** A shotgun being loaded shell by shell (interrupted by firing); a box is opened at the start and fills it. */
    private ItemStack loadingShells; private double nextShell;
    /** Damage taken by breakable blocks (wooden cover) per cell, and the hits each kind of block stands. */
    private final java.util.Map<Long, Integer> blockHits = new java.util.HashMap<>();
    public static final int WOOD_HITS = 6;
    public long blocksBroken, panesBroken, woodHits;

    private final java.util.Map<Long, Double> lettingOff = new java.util.HashMap<>();
    /** Letting one off in the street is a matter for the police whether it hits anybody or not. The range is what the range is for. */
    private void inPublic(Actor a) {
        if (a instanceof rpg.ai.Npc n && (n.watch() || n.soldier) || a.cs.lastAttacker != 0 && g.time - a.cs.lastHurt < 15) return;
        Double last = lettingOff.get(a.id);
        if (last != null && last <= g.time && g.time - last < 30) return;
        if (rpg.world.Places.OUTSIDE.equals(rpg.world.Places.jurisdiction(a.x, a.z))) return;
        var at = dark.world.DevCity.placeAt(a.x, a.z);
        if (at != null && at.id.equals("range")) return;
        lettingOff.put(a.id, g.time);
        g.law.crime(a, "GUNFIRE", 0, 0, null, g.state.newRequestId());
    }

    /** Fires the gun in the actor's hand along the aim (CombatSystem.shootCrossbow hands guns here). */
    public boolean fire(Actor a, float yaw, float pitch) {
        ItemStack gun = a.eq.get(ItemDef.Slot.MAIN);
        if (gun == null || !CityItems.firearm(gun.def)) return false;
        var stats = CityItems.GUNS.get(gun.def.id);
        var model = Guns.model(gun.def);
        if (a == g.player && loadingShells == gun) { loadingShells = null; }        // firing interrupts loading shells
        else if (g.time < reloadUntil && reloadingBy == a) return false;
        if (a.cs.reload > 0) return false;
        if (a instanceof rpg.ai.Npc && city.melee.grapple.of(a) != null) return false;   // somebody's got hold of that arm
        if (a instanceof rpg.ai.Npc && !a.inHand(g.time)) return false;   // halfway into the holster doesn't count
        if (gun.charges <= 0) {
            // an empty gun clicks (once per pull), then reloads if there is anything to load
            if (g.sfx != null && g.time - dryAt > 0.35) { dryAt = g.time; g.sfx.play(Guns.model(gun.def).cls() == Guns.GunClass.REVOLVER && g.sfx.has("gun.dry.revolver") ? "gun.dry.revolver" : "gun.dry", a.x, a.eyeY(), a.z, 0.5f, 1f, 10); }
            a.cs.reload = 0.25f;
            reload(a, gun, stats); return false;
        }
        // hands up, or running with nothing in them: the shot he'd made his mind up to doesn't get taken
        if (a instanceof rpg.ai.Npc badge && badge.watch() && g.actor(badge.fightTarget) instanceof Actor done && done.alive && (done != g.player || !city.raids.on(badge))) {
            if (!city.policeArms.mayFire(badge, done) && !city.policeArms.deadlyAssault(badge, done)) { heldFire++; return false; }
            city.policeArms.cleared(badge, done);
        }
        // last look before the trigger: whoever wandered in since the decision to shoot is still a person
        if (a instanceof rpg.ai.Npc cop && (cop.watch() || cop.soldier) && g.actor(cop.fightTarget) instanceof Actor mark && mark.alive && unsafeLine(a, mark, yaw) != null) { heldFire++; return false; }
        // he dropped, or got away, with the trigger half pulled: the round still goes somewhere
        if (a instanceof rpg.ai.Npc cop && (cop.watch() || cop.soldier) && !(g.actor(cop.fightTarget) instanceof Actor still && still.alive)
                && inDanger(a, null, (float) -Math.sin(yaw), (float) -Math.cos(yaw), 0, cone(a, gun)) != null) { heldFire++; return false; }
        // no badge needed to not shoot your own mate in the back of the head, or some poor bastard running past. The
        // hotheads only notice who's running past about half the time
        if (a instanceof rpg.ai.Npc own && !own.watch() && !own.soldier && !own.berserk && g.actor(own.fightTarget) instanceof Actor mark && mark.alive
                && unsafeLine(a, mark, yaw) instanceof Actor near
                && near.distTo(a) < mark.distTo(a) + 5   // grappling range behind him counts: rounds miss, rounds go through
                && (near instanceof rpg.ai.Npc mate && rpg.ai.Squads.crew(own, mate) || (dark.social.Temperament.of(own).fight < .5f || FightStyle.roll(g, own, .5f, 13)))) { heldFire++; return false; }
        gun.charges--;
        a.gunShotAt = g.time; if (a instanceof rpg.ai.Npc by) aimedAt.put(a.id, by.fightTarget);
        // the spent case: out the port with the shot on a self-loader, on the stroke for a pump or a bolt; a revolver keeps its empties
        if (model.cls() != Guns.GunClass.REVOLVER) {
            var hold = rpg.render.GunHolds.of(gun.def);
            ejects.addLast(new double[]{model.mode() == Guns.Mode.PUMP || model.mode() == Guns.Mode.BOLT ? g.time + 0.08 + hold.cycleTime() * 0.5 : g.time + 0.02, a.id, model.cls() == Guns.GunClass.SHOTGUN ? 1 : 0});
            while (ejects.size() > 32) ejects.pollFirst();
        }
        a.cs.reload = Guns.profile(gun).interval();   // a competition trigger or a heavy bolt changes the cycle
        city.policeArms.fired(a);
        city.forensics.fired(a, model);
        shots++;
        firedBy.merge(a.id, 1L, Long::sum);
        if (a == g.player) lastShot = g.time;
        inPublic(a);
        if (model.mode() == Guns.Mode.BURST && burstLeft == 0 && !bursting) { burstLeft = 2; burstYaw = yaw; burstPitch = pitch; burstBy = a; }
        // the line: from the eye along the aim (the camera's line for the player)
        float ex = a.x, ey = a.eyeY(), ez = a.z;
        float dx = (float) (-Math.sin(yaw) * Math.cos(pitch)), dy = (float) Math.sin(pitch), dz = (float) (-Math.cos(yaw) * Math.cos(pitch));
        if (a == g.player) {
            // the player aims down the camera's line, but the round leaves from the body, not from the camera behind it:
            // it starts where that line passes the shooter (so nothing between the camera and the player stops it)
            var c = g.controller; float l = (float) Math.sqrt(c.fx * c.fx + c.fy * c.fy + c.fz * c.fz);
            if (l > 1e-4f) { dx = c.fx / l; dy = c.fy / l; dz = c.fz / l; }
            float t = Math.max(0, (a.x - c.cx) * dx + (a.y + 1.2f - c.cy) * dy + (a.z - c.cz) * dz);
            ex = c.cx + dx * t; ey = c.cy + dy * t; ez = c.cz + dz * t;
            float[] m = city.cover.muzzle(g.player);
            if (m != null) {
                // from cover the gun is over the top or round the edge: aim from there at the point the camera looks at
                // (the look is measured from beyond the cover itself, which the camera's line may graze)
                float skip = t + 1.6f;
                var aimHit = g.vox.ray(c.cx + dx * skip, c.cy + dy * skip, c.cz + dz * skip, dx, dy, dz, 120, false);
                float far = skip + (aimHit.hit ? aimHit.dist : 120);
                // (gamefixes: aimed fire over low cover went past the man in the crosshair) a body on the look is what is
                // aimed at, not the ground behind it: from the muzzle, beside the camera, a far point misses a near target
                if (nearest(a, c.cx + dx * skip, c.cy + dy * skip, c.cz + dz * skip, dx, dy, dz, far - skip) != null) far = skip + lastT;
                float tx = c.cx + dx * far - m[0], ty = c.cy + dy * far - m[1], tz = c.cz + dz * far - m[2], tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                ex = m[0]; ey = m[1]; ez = m[2];
                if (tl > 0.5f) { dx = tx / tl; dy = ty / tl; dz = tz / tl; }
            }
        }
        float spread = cone(a, gun);
        float range = Guns.range(gun), damage = Guns.damage(gun);
        Actor first = null;
        for (int k = 0; k < model.pellets(); k++) {
            // a cone of fire: each round or pellet off the line by up to the spread
            double r1 = g.roll(g.state.tick * 31 + k, a.id ^ shots), r2 = g.roll(g.state.tick * 17 + k, a.id + shots * 7);
            float off = (float) (Math.sqrt(r1) * spread), ang = (float) (r2 * Math.PI * 2);
            float[] d = deflect(dx, dy, dz, off, ang);
            Actor hit = round(a, gun, ex, ey, ez, d[0], d[1], d[2], range, damage, model);
            if (first == null) first = hit;
        }
        // muzzle flash and smoke at the gun's end, the sound, the noise (a suppressor quietens it, never silences it)
        float mx = a.x + dx * 0.9f, my = a.chestY() + 0.15f + dy * 0.9f, mz = a.z + dz * 0.9f;
        // the guess is for people nobody's drawn. Everyone else gets it out the hole at the end like a normal gun
        if (g.time - a.muzzleAt < .15 && a.muzzle[3] * dx + a.muzzle[4] * dy + a.muzzle[5] * dz > .75f) { mx = a.muzzle[0]; my = a.muzzle[1]; mz = a.muzzle[2]; }
        if (g.fx != null) {
            float heat = switch (model.cls()) { case PISTOL, REVOLVER -> 1f; case SMG -> 1.1f; case SHOTGUN -> 1.7f; case SNIPER_RIFLE, MACHINE_GUN -> 1.6f; default -> 1.4f; };
            g.fx.shotBloom(mx, my, mz, dx, dy, dz, heat, "suppressor".equals(Guns.mod(gun, "muzzle")) ? 1 : 4);
        }
        // the flash lights the world: a pulse at the muzzle, its reach and heat by the gun - a rifle lights the alley, a
        // snub nose a doorway, a suppressor next to nothing - flickering shot to shot
        if (g.fx != null) {
            boolean can = "suppressor".equals(Guns.mod(gun, "muzzle"));
            float reach = switch (model.cls()) { case PISTOL, REVOLVER -> 6.5f; case SMG -> 7f; case SHOTGUN -> 9.5f; case SNIPER_RIFLE -> 10.5f; case MACHINE_GUN -> 10f; default -> 9f; };
            float flick = 0.8f + 0.4f * (float) g.roll(g.state.tick * 13, a.id + shots);
            float peak = (can ? 0.18f : 1f) * flick * (model.cls() == Guns.GunClass.SHOTGUN ? 1.3f : 1f);
            g.fx.lights.add(mx, my, mz, can ? reach * 0.45f : reach, 10f, 7.4f, 3.6f, g.time, 0.07f, peak);
        }
        float radius = Guns.noise(gun);
        if (city.life != null && !"suppressor".equals(Guns.mod(gun, "muzzle"))) city.life.onlookers.shot(mx, mz);
        if (g.sfx != null) {
            // automatic fire: each round chokes the boom of the one before (a quick fade, not a click), so a burst is a
            // string of cracks over one room tail rather than a mud of stacked booms. The reverb send keeps the space
            long[] prev = lastReport.get(a.id);
            if (prev != null && g.time - lastReportAt.getOrDefault(a.id, -9.0) < 0.35) for (long v : prev) if (v != 0) g.sfx.cut(v, 0.085f);
            lastReport.put(a.id, bang(gun, model, mx, my, mz, radius * 1.5f, .985f + .03f * (float) g.roll(g.state.tick, shots))); lastReportAt.put(a.id, g.time);
            if (a != g.player) past(a, gun);
            if (lastReport.size() > 256) { lastReport.clear(); lastReportAt.clear(); }
        }
        g.noise(a, mx, my, mz, radius, 1f); if (city.life != null && !Guns.suppressed(gun)) city.life.reactions.farShot(a, mx, my, mz, radius);
        if (model.mode() == Guns.Mode.PUMP || model.mode() == Guns.Mode.BOLT) { cycleAt = g.time + 0.35; cycleBy = a; cycleSound = cycleSound(model); }
        g.ai.arms.shown(a, rpg.ai.Arms.Kind.SHOT);
        g.state.commit("ShotFired", a.id, first == null ? 0 : first.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, gun.def.name + (first == null ? " (missed)" : " hit " + first.name));
        // recoil: the player's view kicks up (and a little sideways) by the gun's recoil, less when aimed
        if (a == g.player) { float kick = Guns.profile(gun).recoil() * (g.controller.aimHeld ? 0.7f : 1f); float was = g.controller.camPitch; g.controller.camPitch = Math.min(1.35f, was + kick); g.controller.climb += (g.controller.camPitch - was) * .75f; bloom = Math.min(BLOOM, bloom + switch (model.mode()) { case AUTO, BURST -> .14f; case SEMI -> .22f; default -> 0; }); g.controller.camYaw += kick * 0.3f * (float) (g.roll(g.state.tick, 99) - 0.5); }
        if (gun.charges <= 0) reload(a, gun, stats);
        return true;
    }
    /** Up close it's the gun. Past thirty metres the tape of one down the block comes up under it, and by ninety that's all there is. */
    private long[] bang(ItemStack gun, Guns.Model model, float x, float y, float z, float reach, float pitch) {
        String near = Guns.sound(gun), far = "gun.far." + switch (model.cls()) { case PISTOL, REVOLVER, SMG -> "pistol"; case SHOTGUN -> "shotgun"; default -> "rifle"; };
        if (g.sfx.has(near + ".in") && roof(x, y, z)) near += ".in";
        float[] ear = ear(); float off = (float) Math.sqrt((x - ear[0]) * (x - ear[0]) + (y - ear[1]) * (y - ear[1]) + (z - ear[2]) * (z - ear[2]));
        float t = Guns.suppressed(gun) || !g.sfx.has(far) ? 0 : Math.max(0, Math.min(1, (off - 30) / 60));
        return new long[]{t < 1 ? g.sfx.voiceOf(near, x, y, z, (float) Math.cos(t * Math.PI / 2), pitch, reach) : 0, t > 0 ? g.sfx.voiceOf(far, x, y, z, (float) Math.sin(t * Math.PI / 2), pitch, reach * 4 /* a rifle was dead silent past ninety metres. People still only react as far as they did */) : 0};
    }
    private boolean roof(float x, float y, float z) { for (int k = 1; k < 9; k++) if (g.vox.solid((int) Math.floor(x), (int) Math.floor(y) + k, (int) Math.floor(z))) return true; return false; }
    private float[] ear() { return g.reviewCam != null ? g.reviewCam : new float[]{g.controller.cx, g.controller.cy, g.controller.cz}; }
    /** One went by your head. Supersonic ones snap, the rest just hiss, and either way you hear it before the bang. */
    private void past(Actor a, ItemStack gun) {
        ShotLine l = recent.peekLast(); if (l == null || l.shooter() != a.id) return;
        float[] e = ear(); float t = (e[0] - l.x()) * l.dx() + (e[1] - l.y()) * l.dy() + (e[2] - l.z()) * l.dz();
        if (t < 4 || t > l.length()) return;   // never got as far as you
        float x = l.x() + l.dx() * t, y = l.y() + l.dy() * t, z = l.z() + l.dz() * t, off = (float) Math.sqrt((x - e[0]) * (x - e[0]) + (y - e[1]) * (y - e[1]) + (z - e[2]) * (z - e[2]));
        if (off > 8) return;
        passed++;
        g.sfx.play(rpg.audio.Sfx.fast(Guns.sound(gun)) && g.sfx.has("bullet.crack") ? "bullet.crack" : "bullet.pass", x, y, z, .85f * (1 - off / 10), 1f, 24);
    }
    /** Rounds that went by the player's ear. */
    public int passed;

    /** One into the lock from a foot away. It's a breaching round: it stops at the door. */
    public void breachShot(Actor a, float x, float y, float z) {
        ItemStack gun = a.eq.get(ItemDef.Slot.MAIN);
        if (gun == null || !CityItems.firearm(gun.def) || gun.charges <= 0) return;
        gun.charges--; a.gunShotAt = g.time; a.cs.reload = Guns.profile(gun).interval();
        float dx = x - a.x, dz = z - a.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)), mx = a.x + dx / l * .62f, mz = a.z + dz / l * .62f;
        if (g.fx != null) { g.fx.shotBloom(mx, y, mz, dx / l, 0, dz / l, 1.7f, 4); g.fx.lights.add(mx, y, mz, 9.5f, 10f, 7.4f, 3.6f, g.time, .07f, 1.3f); }
        if (g.sfx != null) g.sfx.voiceOf(Guns.sound(gun), mx, y, mz, 1f, 1f, Guns.noise(gun) * 1.5f);
        g.noise(a, mx, y, mz, Guns.noise(gun), 1f);
        cycleAt = g.time + .35; cycleBy = a; cycleSound = "gun.pump";
    }
    /** A pump or bolt worked after the shot (its sound, a moment later). */
    private double cycleAt = -1; private Actor cycleBy; private String cycleSound = "gun.pump";
    private Actor reloadingBy;

    /** A direction turned off a line by an angle, around it at a given bearing. */
    static float[] deflect(float dx, float dy, float dz, float off, float around) {
        if (off <= 0) return new float[]{dx, dy, dz};
        float ux = Math.abs(dy) < 0.9f ? 0 : 1, uy = Math.abs(dy) < 0.9f ? 1 : 0, uz = 0;
        float px = dy * uz - dz * uy, py = dz * ux - dx * uz, pz = dx * uy - dy * ux;
        float pl = (float) Math.sqrt(px * px + py * py + pz * pz); px /= pl; py /= pl; pz /= pl;
        float qx = dy * pz - dz * py, qy = dz * px - dx * pz, qz = dx * py - dy * px;
        float c = (float) Math.cos(around), s = (float) Math.sin(around), t = (float) Math.tan(off);
        float rx = dx + (px * c + qx * s) * t, ry = dy + (py * c + qy * s) * t, rz = dz + (pz * c + qz * s) * t;
        float l = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        return new float[]{rx / l, ry / l, rz / l};
    }

    /**
     * One round or pellet along a line: glass in its way shatters and the round flies on; the first body takes it through
     * the combat system's own resolution; otherwise the surface it strikes shows it (sparks off stone and metal, splinters
     * off wood, dust off earth), and wooden cover struck often enough breaks (destructible cover).
     */
    public Actor round(Actor a, ItemStack gun, float ex, float ey, float ez, float dx, float dy, float dz, float range, float damage, Guns.Model model) {
        float travelled = 0, ox = ex, oy = ey, oz = ez;
        rpg.world.Voxels.Hit wall = null;
        for (int pass = 0; pass < 4; pass++) {
            wall = g.vox.ray(ox, oy, oz, dx, dy, dz, range - travelled, false);
            if (wall.hit && rpg.world.Blocks.glass(wall.block)) {
                // does a body stand before the pane?
                Actor before = nearest(a, ex, ey, ez, dx, dy, dz, travelled + wall.dist);
                if (before != null) break;
                // a fresh pane stops a light round and webs (impact() lays it); a webbed one, or a heavy round, goes through
                // it - the glass comes down in physical shards and the round flies on
                if (!astratto.fx.Strikes.shatters(damage, crackedPanes.contains(rpg.world.Voxels.cellKey(wall.bx, wall.by, wall.bz)))) break;
                breakGlass(a, wall, dx, dy, dz);
                panesBroken++;
                travelled += wall.dist + 0.05f;
                ox = ex + dx * travelled; oy = ey + dy * travelled; oz = ez + dz * travelled;
                continue;
            }
            break;
        }
        float limit = wall != null && wall.hit ? travelled + wall.dist : range;
        Actor best = nearest(a, ex, ey, ez, dx, dy, dz, limit);
        float bestT = best == null ? limit : lastT;
        // (gamefixes: fists broke crates and boxes but rounds passed through them) a breakable before the body or the wall
        // takes the round where it lands, chewed by it as a blow would; a round that bursts it flies on through what is left
        Object[] crate = g.breakables == null || g.breakables.all.isEmpty() ? null : g.breakables.ray(ex, ey, ez, dx, dy, dz, bestT);
        if (crate != null && crate[0] instanceof rpg.objects.Breakable b) {
            float t = (Float) crate[1];
            float hx = ex + dx * t, hy = ey + dy * t, hz = ez + dz * t;
            if (g.fx != null) g.fx.chips(hx, hy, hz, 6);
            if (g.sfx != null) g.sfx.play("bullet.wood", hx, hy, hz, 0.7f, 1f, 30);
            g.breakables.strike(b, (int) crate[2], (int) crate[3], (int) crate[4], damage * 1.6f, dx, dy, dz, ItemDef.DamageType.PIERCE, model.cls().carry == CityItems.Gun.LONG_GUN ? 60 : 30, a);
            breakableHits++;
            if (!b.broken) { recent.addLast(new ShotLine(a.id, ex, ey, ez, dx, dy, dz, t, g.time)); return null; }
        }
        // furniture before the body or the wall takes the round (a camera shot out, a shelf splintered)
        Object[] furn = g.wreckage == null ? null : g.wreckage.ray(ex, ey, ez, dx, dy, dz, bestT);
        if (furn != null && furn[0] instanceof rpg.objects.Furniture fu) {
            float t = (Float) furn[1];
            float hx = ex + dx * t, hy = ey + dy * t, hz = ez + dz * t;
            recent.addLast(new ShotLine(a.id, ex, ey, ez, dx, dy, dz, t, g.time));
            if (g.fx != null) { g.fx.chips(hx, hy, hz, 5); if (fu.kind == rpg.objects.Furniture.Kind.CCTV_CAMERA || fu.kind == rpg.objects.Furniture.Kind.ALARM_PANEL) g.fx.sparks(hx, hy, hz, 6); }
            if (g.sfx != null) g.sfx.play(fu.kind == rpg.objects.Furniture.Kind.CCTV_CAMERA ? "bullet.metal" : "bullet.wood", hx, hy, hz, 0.7f, 1f, 30);
            bang(a, ex, ez);
            g.wreckage.strike(fu, (int) furn[2], hx, hy, hz, damage * 1.6f, dx, dy, dz, ItemDef.DamageType.PIERCE, a);
            furnitureHits++;
            return null;
        }
        float px = ex + dx * bestT, py = ey + dy * bestT, pz = ez + dz * bestT;
        recent.addLast(new ShotLine(a.id, ex, ey, ez, dx, dy, dz, bestT, g.time));
        while (recent.size() > 48 || !recent.isEmpty() && g.time - recent.peekFirst().at() > 2) recent.pollFirst();
        bang(a, ex, ez);
        if (best != null && !best.alive && best instanceof rpg.ai.Npc body) {
            // a body on the ground takes the round as a body does: a wound, a push, and a limb shot away in time
            corpseHits++;
            float dist = (float) Math.hypot(best.x - a.x, best.z - a.z);
            float share = Guns.damage(gun) * Ballistics.SHARE_PER_DAMAGE * Ballistics.falloff(model, Guns.range(gun), dist);
            if (g.gore != null) g.gore.corpseHit(a, body, share, ItemDef.DamageType.PIERCE, Ballistics.tear(model, dist), px, py, pz, dx, dz, pellet(model, dist, px, py, pz, dx, dy, dz));
            return best;
        }
        if (best != null) {
            hits++;
            if (hitLog.size() > 4000) hitLog.remove(0);
            hitLog.add(new long[]{a.id, best.id, a instanceof rpg.ai.Npc who ? who.fightTarget : 0, (long) (g.time * 1000), (long) (best.distTo(a) * 100), best instanceof rpg.ai.Npc n && armedThreat(a, n) ? 1 : 0, g.ai.hostile(a, best) ? 1 : 0});
            city.forensics.struck(best, model);
            CombatSystem.Projectile p = new CombatSystem.Projectile();
            p.owner = a; p.x = px; p.y = py; p.z = pz; p.vx = dx * 300; p.vy = dy * 300; p.vz = dz * 300;
            p.type = ItemDef.DamageType.PIERCE; p.skill = rpg.skill.Skill.ARCHERY;
            p.potential = damage;
            p.weapon = gun;
            p.tear = Ballistics.tear(model, (float) Math.hypot(best.x - a.x, best.z - a.z));
            p.pellet = pellet(model, bestT, px, py, pz, dx, dy, dz);
            p.impact = model.cls().carry == CityItems.Gun.LONG_GUN ? 40 : 18;
            g.combat.resolve(a, best, p.potential, p.impact, p.type, p, px, py, pz, gun.def.name, false);
            return best;
        }
        if (wall != null && wall.hit) impact(a, wall, dx, dy, dz, damage);
        return null;
    }
    private float lastT;
    public long furnitureHits, breakableHits, corpseHits;
    private Actor nearest(Actor a, float ex, float ey, float ez, float dx, float dy, float dz, float limit) {
        Actor best = null; float bestT = limit;
        for (Actor v : g.actors()) {
            if (v == a || !v.alive) continue;
            float t = CombatSystem.rayHit(g, v, ex, ey, ez, dx, dy, dz, bestT, 0.08f);
            if (t >= 0 && t < bestT) { bestT = t; best = v; }
        }
        // the dead lying in the line of fire stop a round as the living do (gamefixes: bodies could not be shot)
        for (rpg.ai.Npc v : g.npcs) {
            if (v.alive || !v.loaded || v.corpse == 0 || v.ragdoll == 0) continue;
            float t = rpg.combat.HitVolumes.ray(g, v, ex, ey, ez, dx, dy, dz, bestT, 0.04f);
            if (Float.isFinite(t) && t < bestT) { bestT = t; best = v; }
        }
        lastT = bestT;
        return best;
    }
    /** The recording a round makes hitting this surface: its own recorded bank when there is one, else the nearest. */
    String strikeBank(rpg.world.Blocks.Material mat) {
        String own = switch (mat) {
            case STONE, COAL -> "impact.concrete"; case EARTH, SAND -> "impact.dirt"; case GLASS, ICE -> "impact.glass"; case WATER -> "impact.water";
            case FOLIAGE, CLOTH, STRAW -> "impact.soft"; case METAL -> "impact.metal"; case WOOD -> "impact.wood"; default -> null;
        };
        if (own != null && g.sfx.has(own)) return own;
        return mat == rpg.world.Blocks.Material.METAL ? "bullet.metal" : mat == rpg.world.Blocks.Material.WOOD ? "bullet.wood" : "bullet.hard";
    }
    /** A round striking the world: its mark by material; wooden blocks take damage and break after enough hits. */
    void impact(Actor a, rpg.world.Voxels.Hit h, float dx, float dy, float dz, float energy) {
        var mat = rpg.world.Blocks.material(h.block);
        float x = h.x - dx * 0.04f, y = h.y - dy * 0.04f, z = h.z - dz * 0.04f;
        // what the round does to what it went into is the engine's call (astratto.fx.Strikes): the layered marks, the
        // debris and its direction, the sparks, whether a pane gives way; here it's only laid and thrown
        var surface = switch (mat) {
            case STONE, COAL -> astratto.fx.Strikes.Surface.MASONRY; case METAL -> astratto.fx.Strikes.Surface.METAL; case WOOD -> astratto.fx.Strikes.Surface.WOOD;
            case GLASS, ICE -> astratto.fx.Strikes.Surface.GLASS; case EARTH, SAND -> astratto.fx.Strikes.Surface.EARTH; case WATER -> astratto.fx.Strikes.Surface.WATER;
            default -> astratto.fx.Strikes.Surface.SOFT;
        };
        long cell = rpg.world.Voxels.cellKey(h.bx, h.by, h.bz);
        boolean pane = mat == rpg.world.Blocks.Material.GLASS && glassBreaks(h.block);
        var strike = astratto.fx.Strikes.of(surface, dx, dy, dz, h.nx, h.ny, h.nz, energy, crackedPanes.contains(cell), (long) (g.time * 1000) ^ cell);
        // a pane that gets here took a round it survived (round() puts the rest through): it carries the web from now on
        if (pane) crackedPanes.add(cell);
        if (g.fx != null) {
            for (var sp : strike.sprays()) g.fx.spray(x, y, z, sp.dx(), sp.dy(), sp.dz(), sp.spread(), sp.count(), sp.speed(), sp.rgb(), sp.size(), sp.dust());
            if (strike.sparks() > 0) g.fx.sparks(x, y, z, strike.sparks());
            // sparks off steel light the face they came off, for a heartbeat
            if (surface == astratto.fx.Strikes.Surface.METAL) g.fx.lights.add(x + h.nx * 0.1f, y + h.ny * 0.1f, z + h.nz * 0.1f, 2.4f, 5f, 2.6f, 0.7f, g.time, 0.09f, 1f);
            if (mat == rpg.world.Blocks.Material.WATER) g.fx.splash(x, h.y, z, 0.4f + energy * 0.03f, 0.12f);
        }
        // the marks sit a hair off the face, each layer a touch further out than the one under it
        if (g.gore != null) { float lift = 0; for (var st : strike.stamps()) { lift += 0.002f; g.gore.mark(st.kind(), h.x + h.nx * lift, h.y + h.ny * lift, h.z + h.nz * lift, h.nx, h.ny, h.nz, st.size(), st.rot(), st.tint(), st.alpha(), st.life()); } }
        if (g.sfx != null) {
            g.sfx.play(strikeBank(mat), x, y, z, 0.7f, 1f, 30);
            // a glancing round off stone or steel whines away
            float glance = Math.abs(dx * h.nx + dy * h.ny + dz * h.nz);
            if ((mat == rpg.world.Blocks.Material.STONE || mat == rpg.world.Blocks.Material.METAL) && glance < 0.35f && g.sfx.has("impact.ricochet")) g.sfx.play("impact.ricochet", x, y, z, 0.6f, 1f, 34);
        }
        if (a == g.player) city.range.struck(h.bx, h.by, h.bz, h.x, h.y, h.z);
        if (mat == rpg.world.Blocks.Material.WOOD && breakable(h.bx, h.by, h.bz)) {
            long key = rpg.world.Voxels.cellKey(h.bx, h.by, h.bz);
            int n = blockHits.merge(key, 1, Integer::sum); woodHits++;
            if (n >= WOOD_HITS) { blockHits.remove(key); breakBlock(a, h.bx, h.by, h.bz, h.block); }
        }
    }
    /** A breakable block destroyed (by gunfire or a blast): gone, remembered for mending, debris thrown, cover re-checked. */
    public void breakBlock(Actor by, int x, int y, int z, int was) {
        g.setBlock(x, y, z, rpg.world.Blocks.AIR);
        if (g.repairs != null) g.repairs.broken(x, y, z, was, "gunfire");
        if (g.fx != null) g.fx.rockBreak(x + 0.5f, y + 0.5f, z + 0.5f, 0x8A6A44);
        blocksBroken++;
        g.state.commit("CoverDestroyed", by == null ? 0 : by.id, 0, rpg.world.Places.jurisdiction(x, z), 0, "a wooden block at " + x + ", " + y + ", " + z);
        city.cover.geometryChanged();
    }
    /** Window glass (not ice, not a glass floor): one round puts it through. */
    boolean glassBreaks(int block) {
        return rpg.world.Blocks.glass(block);
    }
    /** A window shot out: the pane gone (remembered, so the city glazes it again), the crash of it, sight lines opened. */
    public void breakGlass(Actor by, rpg.world.Voxels.Hit w, float dx, float dy, float dz) {
        int x = w.bx, y = w.by, z = w.bz;
        crackedPanes.remove(rpg.world.Voxels.cellKey(x, y, z));
        // the physical shards (glass.shatter: hulls that tumble and clink, the crime of it) and, over them, a sheet of
        // glitter falling through the whole frame - the pane comes down, it doesn't puff at the hole
        if (g.glass != null) g.glass.shatter(x, y, z, w.x, w.y, w.z, dx, dy, dz, 1.2f, by);
        else { int was = g.vox.block(x, y, z); g.setBlock(x, y, z, rpg.world.Blocks.AIR); if (g.repairs != null) g.repairs.broken(x, y, z, was, "gunfire"); }
        if (g.fx != null) for (int i = 0; i < 4; i++) g.fx.spray(x + 0.5f, y + 0.2f + i * 0.2f, z + 0.5f, dx * 0.4f, -0.3f, dz * 0.4f, 0.9f, 8, 1.4f, 0xCFE6F0, 0.04f, false);
        if (g.sfx != null && g.sfx.has("impact.glass")) { g.sfx.play("impact.glass", x + 0.5f, y + 0.5f, z + 0.5f, 1f, 0.85f, 34); g.sfx.play("impact.glass", x + 0.5f, y + 0.3f, z + 0.5f, 0.7f, 1.1f, 30); }
        windowsBroken++;
        // (glass.shatter commits the break and the crime: only the bare fallback needs saying here)
        if (g.glass == null) g.state.commit("WindowShot", by == null ? 0 : by.id, 0, rpg.world.Places.jurisdiction(x, z), 0, "a window at " + x + ", " + y + ", " + z);
        city.cover.geometryChanged();
    }
    public int windowsBroken;
    /** Each shooter's last report and when (auto fire chokes it). */
    private final java.util.Map<Long, long[]> lastReport = new java.util.HashMap<>();
    private final java.util.Map<Long, Double> lastReportAt = new java.util.HashMap<>();
    /** Panes carrying a web from a round they survived: the next one puts them through. */
    private final java.util.Set<Long> crackedPanes = new java.util.HashSet<>();
    // Divide one shell's momentum across the entire spread, including pellets hitting after death.
    private static CombatSystem.Pellet pellet(Guns.Model model, float distance, float x, float y, float z, float dx, float dy, float dz) {
        if (model.pellets() <= 1) return null;
        float impulse = 14f * Ballistics.falloff(model, model.range(), distance) / model.pellets();
        return new CombatSystem.Pellet(x, y, z, dx, dy, dz, impulse);
    }

    /** How many rounds have struck a block (wooden cover keeps count until it breaks). */
    public int struck(int x, int y, int z) { return blockHits.getOrDefault(rpg.world.Voxels.cellKey(x, y, z), 0); }
    /** Wooden blocks at body height that are not part of a building's structure (crates, barricades, fences, planks). */
    public boolean breakable(int x, int y, int z) {
        int b = g.vox.block(x, y, z);
        return b == rpg.world.Blocks.PLANKS || b == rpg.world.Blocks.FENCE || b == rpg.world.Blocks.TARRED_PLANKS || b == rpg.world.Blocks.CRATE;
    }

    /** Puts in what's missin', no more, and only what's in his pockets. Three rounds left means three rounds loaded. */
    private void load(Actor a, ItemStack gun, ItemDef round, int most) {
        int k = Math.min(Math.min(most, Guns.magazine(gun) - gun.charges), a.count(round));
        if (k <= 0) return;
        a.takeItems(round, k); g.state.burn(round, k); gun.charges += k;
    }
    /**
     * A reload under way: the rounds move when the magazine seats (or the cylinder closes), not when the key is
     * pressed. Interrupted before that point - the gun put away, swapped, dropped, the shooter downed - nothing
     * moves; after it, what was loaded stays loaded.
     */
    record Pending(Actor by, ItemStack gun, ItemDef box, double commitAt) {}
    private Pending pending;
    void reload(Actor a, ItemStack gun, CityItems.GunStats stats) {
        if (a.sheathed || a.eq.get(ItemDef.Slot.MAIN) != gun) return;   // a gun that is put away is not reloaded
        ItemDef box = stats.ammo();
        if (a != g.player) { npcReload(a, gun, stats, box); return; }
        if (box == null || !a.has(box, 1)) { if (a == g.player && g.time - shownAt > 1.5) { shownAt = g.time; city.notices.outOfRounds(box==null?"ammunition":box.name.toLowerCase(java.util.Locale.ROOT)); } return; }
        var model = Guns.model(gun.def);
        reloadingBy = a;
        float slow = (1 + 0.6f * a.hurtArms()) * Guns.profile(gun).handling();   // a hurt arm fumbles the reload; a saddle or a magwell speeds it
        double t;
        switch (model.cls().reload) {
            case SHELLS -> {
                // shell by shell, each on its own beat, till it's full or his pocket's empty
                loadingShells = gun; nextShell = g.time + model.reload() * slow; t = model.reload() * slow * Math.min(Guns.magazine(gun) - gun.charges, a.count(box));
            }
            case CYLINDER -> {
                // the empties ejected together and the cylinder refilled: longer the more chambers are spent
                int spent = Guns.magazine(gun) - gun.charges;
                t = (0.8 + model.reload() * spent / Guns.magazine(gun)) * slow;
                pending = new Pending(a, gun, box, g.time + t * 0.85);
            }
            default -> { t = model.reload() * slow; pending = new Pending(a, gun, box, g.time + t * 0.72); }
        }
        reloadUntil = g.time + t;
        a.gunReloadStart = g.time; a.gunReloadTime = (float) t; a.gunReloadBeat = model.cls().reload == Guns.Reload.SHELLS ? model.reload() * slow : 0;
        if (a == g.player) city.say("Reloading...");
        if (g.sfx != null) g.sfx.play(reloadSound(model), a.x, a.eyeY(), a.z, 0.65f, reloadRate(model, t), 16);
    }
    /**
     * Anyone but the player reloads on their own clock: the gun cannot fire until the reload is done (the actor's own
     * recovery timer), the rounds he puts in come off him. Nothing is shared with the player's reload.
     */
    private void npcReload(Actor a, ItemStack gun, CityItems.GunStats stats, ItemDef box) {
        if (box == null || !a.has(box, 1)) return;
        var model = Guns.model(gun.def);
        float slow = (1 + 0.6f * a.hurtArms()) * Guns.profile(gun).handling();
        int spent = Guns.magazine(gun) - gun.charges;
        double t = switch (model.cls().reload) {
            case SHELLS -> model.reload() * slow * spent;
            case CYLINDER -> (0.8 + model.reload() * spent / Guns.magazine(gun)) * slow;
            default -> model.reload() * slow;
        };
        load(a, gun, box, 999);
        a.cs.reload = (float) t;
        a.gunReloadStart = g.time; a.gunReloadTime = (float) t; a.gunReloadBeat = model.cls().reload == Guns.Reload.SHELLS ? model.reload() * slow : 0;
        if (g.sfx != null) g.sfx.play(reloadSound(model), a.x, a.eyeY(), a.z, 0.65f, reloadRate(model, t), 16);
    }
    /** Each reload recording's length (s): the recording is played faster or slower so it ends as the reload does. */
    public static final java.util.Map<String, Float> RELOAD_SECONDS = java.util.Map.of("gun.reload.pistol", 1.58f, "gun.reload.smg", 1.45f,
            "gun.reload.rifle", 1.86f, "gun.reload.revolver", 2.22f, "gun.reload.mg", 4.04f, "gun.reload.shell", 0.6f);
    /** The playback rate that fits the reload recording to this reload's time (a shell's is per shell, played as it is). */
    public static float reloadRate(Guns.Model model, double t) {
        if (model.cls().reload == Guns.Reload.SHELLS || t <= 0) return 1f;
        float len = RELOAD_SECONDS.getOrDefault(reloadSound(model), (float) t);
        return Math.max(0.85f, Math.min(1.45f, len / (float) t));
    }
    /** The sound of the action cycling after a shot: a pump's slide, a bolt worked, a lever thrown. */
    public static String cycleSound(Guns.Model model) {
        if (model.mode() == Guns.Mode.BOLT) return "gun.bolt";
        if (model.cls() == Guns.GunClass.SHOTGUN) return "gun.pump";
        return "gun.lever";
    }
    /** The reload recording that matches the gun's mechanism. */
    public static String reloadSound(Guns.Model model) {
        return switch (model.cls().reload) {
            case SHELLS -> "gun.reload.shell";
            case CYLINDER -> "gun.reload.revolver";
            default -> model.cls() == Guns.GunClass.MACHINE_GUN ? "gun.reload.mg" : model.cls() == Guns.GunClass.SMG ? "gun.reload.smg" : model.cls().carry == CityItems.Gun.LONG_GUN ? "gun.reload.rifle" : "gun.reload.pistol";
        };
    }
    /** A reload stops where it is: put away, swapped, dropped or the shooter down - before the magazine seats nothing moved. */
    public void interruptReload(Actor a) {
        if (reloadingBy != a) return;
        if (pending != null && pending.by() == a) pending = null;
        if (loadingShells != null && a == g.player) loadingShells = null;
        reloadUntil = Math.min(reloadUntil, g.time);
        a.gunReloadTime = 0;
    }

    /** R: reload the gun in hand now (tactical reload), if it is not full and rounds are carried. */
    public void reloadRequest(Actor a) {
        ItemStack gun = a.eq.get(ItemDef.Slot.MAIN);
        if (gun == null || !CityItems.firearm(gun.def) || g.time < reloadUntil || a.sheathed) return;
        var stats = CityItems.GUNS.get(gun.def.id);
        if (gun.charges >= Guns.magazine(gun)) return;
        if (Guns.model(gun.def).cls().reload == Guns.Reload.CYLINDER && gun.charges > 0 && gun.charges >= Guns.magazine(gun) - 1) return;   // nothing worth ejecting
        reload(a, gun, stats);
    }
    private double lastShot = -99;
    /** A shot's line for the AI to hear and see: who fired, from where, which way, how far, when. */
    public record ShotLine(long shooter, float x, float y, float z, float dx, float dy, float dz, float length, double at) {}
    public final java.util.ArrayDeque<ShotLine> recent = new java.util.ArrayDeque<>();
    /** Where and when shots were fired in the last two minutes ({x, z, time}): how violent a place has lately been. */
    public final java.util.ArrayDeque<double[]> gunfire = new java.util.ArrayDeque<>();
    /** Shots fired within r of a point in the last given seconds. */
    /** A shot's a shot, whether it hit somebody or the furniture. */
    private void bang(Actor a, float x, float z) {
        var gun = a.eq.get(rpg.item.ItemDef.Slot.MAIN);
        gunfire.addLast(new double[]{x, z, g.time, a.id, gun == null ? 65 : dark.item.Guns.noise(gun)});
        while (gunfire.size() > 64 || !gunfire.isEmpty() && g.time - gunfire.peekFirst()[2] > 120) gunfire.pollFirst();
    }
    /** The last shot in earshot that no copper fired, as {x, z, when, who}; null if it's been quiet. */
    public double[] lastShot(float x, float z, float r, double seconds) {
        for (var it = gunfire.descendingIterator(); it.hasNext(); ) {
            double[] s = it.next();
            if (g.time - s[2] > seconds) return null;
            if (Math.hypot(s[0] - x, s[1] - z) <= r && !(s.length > 3 && g.actor((long) s[3]) instanceof rpg.ai.Npc n && (n.watch() || n.soldier))) return s;
        }
        return null;
    }
    public int shotsNear(float x, float z, float r, double seconds) {
        int n = 0;
        for (double[] s : gunfire) if (g.time - s[2] <= seconds && Math.hypot(s[0] - x, s[1] - z) <= r) n++;
        return n;
    }
    /** Whether a round passed within 2.5 m of this actor (or struck near them) in the last 1.5 seconds, fired by someone else. */
    public boolean shotNear(Actor n) {
        for (ShotLine l : recent) {
            if (l.shooter() == n.id || g.time - l.at() > 1.5) continue;
            float wx = n.x - l.x(), wy = n.chestY() - l.y(), wz = n.z - l.z();
            float t = Math.max(0, Math.min(l.length(), wx * l.dx() + wy * l.dy() + wz * l.dz()));
            float ox = wx - l.dx() * t, oy = wy - l.dy() * t, oz = wz - l.dz() * t;
            if (ox * ox + oy * oy + oz * oz < 2.5f * 2.5f) return true;
        }
        return false;
    }
    public boolean reloading() { return g.time < reloadUntil; }
    public boolean firedWithin(double seconds) { return g.time - lastShot < seconds; }

    /** A gun drawn where people can see it: the street reacts (more for a long gun, and the longer it stays out). */
    private final java.util.ArrayDeque<double[]> landing = new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<double[]> ejects = new java.util.ArrayDeque<>();
    public void update(float dt) {
        if (bloom > 0 && g.time - lastShot > .12) bloom = Math.max(0, bloom - dt * 2.4f);
        // half a second later the case hits the floor. Grass and carpet eat it, a shotgun hull's mostly plastic
        while (!landing.isEmpty() && landing.peekFirst()[0] <= g.time) {
            double[] e = landing.pollFirst(); int under = g.vox.block((int) Math.floor(e[1]), (int) Math.floor(e[2] - .1), (int) Math.floor(e[3]));
            float hard = switch (rpg.audio.Sfx.surface(under)) { case "stone", "metal", "glass", "ice" -> 1; case "wood" -> .6f; default -> 0; };
            if (hard > 0 && g.sfx != null && g.sfx.has("gun.case")) g.sfx.play("gun.case", (float) e[1], (float) e[2] + .05f, (float) e[3], (e[4] > 0 ? .12f : .3f) * hard, 1f, 12);
        }
        while (!ejects.isEmpty() && ejects.peekFirst()[0] <= g.time) {
            double[] e = ejects.pollFirst();
            if (g.fx != null && g.actor((long) e[1]) instanceof Actor s && s.alive) {
                float rx = (float) Math.cos(s.yaw), rz = -(float) Math.sin(s.yaw), fx = -(float) Math.sin(s.yaw), fz = -(float) Math.cos(s.yaw);
                g.fx.casing(s.x + rx * 0.22f + fx * 0.35f, s.eyeY() - 0.28f, s.z + rz * 0.22f + fz * 0.35f, rx, rz, e[2] > 0);
                landing.addLast(new double[]{g.time + .5, s.x + rx * .9, s.y, s.z + rz * .9, e[2]});
            }
        }
        // a staged reload: interrupted before the magazine seats, nothing moves; at the seat the rounds go in
        if (pending != null) {
            Actor by = pending.by();
            if (!by.alive || by.sheathed || by.eq.get(ItemDef.Slot.MAIN) != pending.gun()) interruptReload(by);
            else if (g.time >= pending.commitAt()) {
                load(by, pending.gun(), pending.box(), 999);
                pending = null;
            }
        }
        if (loadingShells != null && (g.player.sheathed || g.player.eq.get(ItemDef.Slot.MAIN) != loadingShells)) interruptReload(g.player);
        // shells go in one at a time; a burst's remaining rounds follow at the gun's cycle
        if (loadingShells != null && g.time >= nextShell) {
            var st = CityItems.GUNS.get(loadingShells.def.id);
            if (st == null || g.player.eq.get(ItemDef.Slot.MAIN) != loadingShells) loadingShells = null;
            else { load(g.player, loadingShells, st.ammo(), 1); if (g.sfx != null) g.sfx.play("gun.shell", g.player.x, g.player.eyeY(), g.player.z, 0.5f); nextShell = g.time + Guns.model(loadingShells.def).reload() * (1 + 0.6f * (reloadingBy == null ? 0 : reloadingBy.hurtArms())); if (loadingShells.charges >= Guns.magazine(loadingShells) || !g.player.has(st.ammo(), 1)) { loadingShells = null; reloadUntil = g.time; } }
        }
        if (burstLeft > 0 && burstBy != null && burstBy.cs.reload <= 0) { burstLeft--; Actor by = burstBy; if (burstLeft == 0) burstBy = null; bursting = true; boolean went = fire(by, burstYaw, burstPitch); bursting = false; if (!went) { burstLeft = 0; burstBy = null; } else if (burstLeft == 0) by.cs.reload = 0.35f; }
        if (cycleAt > 0 && g.time >= cycleAt) { cycleAt = -1; if (g.sfx != null && cycleBy != null) g.sfx.play(cycleSound, cycleBy.x, cycleBy.eyeY(), cycleBy.z, 0.55f, "gun.lever".equals(cycleSound) ? 1.15f : 1f, 20); }
        ItemStack gun = city.loadout.drawn();
        if (gun == null || g.player.sheathed || !g.player.alive) return;
        boolean town = dark.world.DevCity.inCity(g.player.x, g.player.z);
        double every = CityItems.gunClass(gun.def) == CityItems.Gun.LONG_GUN ? 1.5 : 3.0;
        if (town && g.time - shownAt > every) {
            shownAt = g.time;
            // seen by passers-by (who may call an officer over); the police themselves answer it in dark.law.ArmsWatch
            g.ai.arms.shown(g.player, rpg.ai.Arms.Kind.DRAW);
        }
    }
}
