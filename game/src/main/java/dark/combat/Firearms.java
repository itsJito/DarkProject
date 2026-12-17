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
    public long shots, hits;
    /** Rounds fired, by who fired them (an actor id). */
    public final java.util.Map<Long, Long> firedBy = new java.util.HashMap<>();
    /**
     * Crossfire discipline for trained shooters (police, SWAT, soldiers): the first person of no quarrel inside the
     * shot's danger zone, or null when it is clear. The zone is the gun's cone of fire plus a body's width, from the
     * muzzle to the target and on past it as the backstop (a miss or a through-and-through keeps going), as officers
     * are trained to check what is behind the target before they fire.
     */
    public Actor unsafeShot(Actor shooter, Actor target) {
        ItemStack gun = shooter.eq.get(ItemDef.Slot.MAIN);
        if (gun == null || !CityItems.firearm(gun.def)) return null;
        float spread = Guns.spread(gun, true) * (1 + 1.5f * shooter.hurtArms());
        float ox = shooter.x, oz = shooter.z, dx = target.x - ox, dz = target.z - oz;
        float len = (float) Math.hypot(dx, dz);
        if (len < 0.5f) return null;
        dx /= len; dz /= len;
        Actor worst = null; float nearest = Float.MAX_VALUE;
        for (Actor v : g.actors()) {
            if (v == shooter || v == target || !v.alive || v instanceof rpg.ai.Npc n && (!n.loaded || g.ai.hostile(shooter, n))) continue;   // the wounded on the ground are still in the way (a downed bystander by the gunman)
            if (v == g.player && g.ai.hostile(shooter, v)) continue;
            if (Math.abs(v.y - target.y) > 2.5f) continue;
            // where they stand, and where they will be by the time the round is away (someone running for cover crosses
            // the line in the moment between the decision and the trigger)
            float along = Float.NaN;
            for (float ahead : LEAD) {
                float px = v.x + v.vx * ahead, pz = v.z + v.vz * ahead;
                float a = (px - ox) * dx + (pz - oz) * dz;
                if (a < 0.4f || a > len + BACKSTOP) continue;
                float across = Math.abs((px - ox) * dz - (pz - oz) * dx);
                if (across > BODY + a * (float) Math.tan(Math.min(0.2f, spread))) continue;
                // behind the target, a body hidden by a wall is out of harm's way
                if (a > len && !g.vox.sight(target.x, target.chestY(), target.z, px, v.chestY(), pz)) continue;
                along = a; break;
            }
            if (Float.isNaN(along)) continue;
            if (along < nearest) { nearest = along; worst = v; }
        }
        return worst;
    }
    /** How far past the target the backstop is checked (m), and the half-width of a body in the line (m). */
    static final float BACKSTOP = 15, BODY = 0.55f;
    /** The moments ahead (s) a moving body is checked at: now, and where it will be as the trigger is pulled. */
    static final float[] LEAD = {0, 0.25f, 0.5f};
    /** The latest hits, shooter and who was struck (actor ids): the after-action record of a shooting. */
    public final java.util.List<long[]> hitLog = new java.util.ArrayList<>();
    private double reloadUntil = -1, shownAt = -99, dryAt = -99;

    public Firearms(Rpg g, City city) { this.g = g; this.city = city; }

    /** Rounds still to come of a burst (the burst rifle): fired as the gun's cycle allows, along the same aim. */
    private int burstLeft; private float burstYaw, burstPitch; private Actor burstBy;
    /** A shotgun being loaded shell by shell (interrupted by firing); a box is opened at the start and fills it. */
    private ItemStack loadingShells; private double nextShell;
    /** Damage taken by breakable blocks (wooden cover) per cell, and the hits each kind of block stands. */
    private final java.util.Map<Long, Integer> blockHits = new java.util.HashMap<>();
    public static final int WOOD_HITS = 6;
    public long blocksBroken, panesBroken, woodHits;

    /** Fires the gun in the actor's hand along the aim (CombatSystem.shootCrossbow hands guns here). */
    public boolean fire(Actor a, float yaw, float pitch) {
        ItemStack gun = a.eq.get(ItemDef.Slot.MAIN);
        if (gun == null || !CityItems.firearm(gun.def)) return false;
        var stats = CityItems.GUNS.get(gun.def.id);
        var model = Guns.model(gun.def);
        if (a == g.player && loadingShells == gun) { loadingShells = null; }        // firing interrupts loading shells
        else if (g.time < reloadUntil && reloadingBy == a) return false;
        if (a.cs.reload > 0) return false;
        if (gun.charges <= 0) {
            // an empty gun clicks (once per pull), then reloads if there is anything to load
            if (g.sfx != null && g.time - dryAt > 0.35) { dryAt = g.time; g.sfx.play("gun.dry", a.x, a.eyeY(), a.z, 0.5f, 1f, 10); }
            a.cs.reload = 0.25f;
            reload(a, gun, stats); return false;
        }
        gun.charges--;
        a.cs.reload = stats.interval();
        city.policeArms.fired(a);
        city.forensics.fired(a, model);
        shots++;
        firedBy.merge(a.id, 1L, Long::sum);
        if (a == g.player) lastShot = g.time;
        if (model.mode() == Guns.Mode.BURST && burstLeft == 0) { burstLeft = 2; burstYaw = yaw; burstPitch = pitch; burstBy = a; }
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
        boolean aimed = a == g.player ? g.controller.aimHeld : a.cs.aim >= 0.85f;
        // a hurt arm shakes the aim
        float spread = Guns.spread(gun, aimed) * (a == g.player ? city.cover.spread() : 1) * (1 + 1.5f * a.hurtArms());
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
        if (g.fx != null) { g.fx.shotBloom(mx, my, mz, "suppressor".equals(Guns.mod(gun, "muzzle")) ? 1 : 4); }
        flashUntil = g.time + 0.05; flashX = mx; flashY = my; flashZ = mz;
        float radius = Guns.noise(gun);
        if (g.sfx != null) {
            boolean suppressed = "suppressor".equals(Guns.mod(gun, "muzzle"));
            g.sfx.play(Guns.sound(gun), mx, my, mz, suppressed ? .58f : 1f,
                    .985f + .03f * (float) g.roll(g.state.tick, shots), radius * 1.5f);
        }
        g.noise(a, mx, my, mz, radius, 1f);
        if (model.mode() == Guns.Mode.PUMP || model.mode() == Guns.Mode.BOLT) { cycleAt = g.time + 0.35; cycleBy = a; cycleSound = cycleSound(model); }
        g.ai.arms.shown(a, rpg.ai.Arms.Kind.SHOT);
        g.state.commit("ShotFired", a.id, first == null ? 0 : first.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, gun.def.name + (first == null ? " (missed)" : " hit " + first.name));
        // recoil: the player's view kicks up (and a little sideways) by the gun's recoil, less when aimed
        if (a == g.player) { float kick = model.recoil() * (aimed ? 0.7f : 1f); g.controller.camPitch = Math.min(1.35f, g.controller.camPitch + kick); g.controller.camYaw += kick * 0.3f * (float) (g.roll(g.state.tick, 99) - 0.5); }
        if (gun.charges <= 0) reload(a, gun, stats);
        return true;
    }
    /** A pump or bolt worked after the shot (its sound, a moment later). */
    private double cycleAt = -1; private Actor cycleBy; private String cycleSound = "gun.pump";
    public double flashUntil = -1; public float flashX, flashY, flashZ;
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
                if (g.glass != null) { g.glass.shatter(wall.bx, wall.by, wall.bz, wall.x, wall.y, wall.z, dx, dy, dz, 1.2f, a); panesBroken++; }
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
            g.wreckage.strike(fu, (int) furn[2], hx, hy, hz, damage * 1.6f, dx, dy, dz, ItemDef.DamageType.PIERCE, a);
            furnitureHits++;
            return null;
        }
        float px = ex + dx * bestT, py = ey + dy * bestT, pz = ez + dz * bestT;
        recent.addLast(new ShotLine(a.id, ex, ey, ez, dx, dy, dz, bestT, g.time));
        while (recent.size() > 48 || !recent.isEmpty() && g.time - recent.peekFirst().at() > 2) recent.pollFirst();
        gunfire.addLast(new double[]{ex, ez, g.time});
        while (gunfire.size() > 64 || !gunfire.isEmpty() && g.time - gunfire.peekFirst()[2] > 120) gunfire.pollFirst();
        if (best != null && !best.alive && best instanceof rpg.ai.Npc body) {
            // a body on the ground takes the round as a body does: a wound, a push, and a limb shot away in time
            corpseHits++;
            float dist = (float) Math.hypot(best.x - a.x, best.z - a.z);
            float share = Guns.damage(gun) * Ballistics.SHARE_PER_DAMAGE * Ballistics.falloff(model, Guns.range(gun), dist);
            if (g.gore != null) g.gore.corpseHit(a, body, share, ItemDef.DamageType.PIERCE, Ballistics.tear(model, dist), px, py, pz, dx, dz);
            return best;
        }
        if (best != null) {
            hits++;
            if (hitLog.size() > 4000) hitLog.remove(0);
            hitLog.add(new long[]{a.id, best.id});
            city.forensics.struck(best, model);
            CombatSystem.Projectile p = new CombatSystem.Projectile();
            p.owner = a; p.x = px; p.y = py; p.z = pz; p.vx = dx * 300; p.vy = dy * 300; p.vz = dz * 300;
            p.type = ItemDef.DamageType.PIERCE; p.skill = rpg.skill.Skill.ARCHERY;
            p.potential = damage;
            p.weapon = gun;
            p.tear = Ballistics.tear(model, (float) Math.hypot(best.x - a.x, best.z - a.z));
            p.impact = model.cls().carry == CityItems.Gun.LONG_GUN ? 40 : 18;
            g.combat.resolve(a, best, p.potential, p.impact, p.type, p, px, py, pz, gun.def.name, false);
            return best;
        }
        if (wall != null && wall.hit) impact(a, wall, dx, dy, dz);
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
    /** A round striking the world: its mark by material; wooden blocks take damage and break after enough hits. */
    void impact(Actor a, rpg.world.Voxels.Hit h, float dx, float dy, float dz) {
        var mat = rpg.world.Blocks.material(h.block);
        float x = h.x - dx * 0.04f, y = h.y - dy * 0.04f, z = h.z - dz * 0.04f;
        if (g.fx != null) switch (mat) {
            case STONE, METAL -> { g.fx.sparks(x, y, z, 5); g.fx.chips(x, y, z, 3); }
            case WOOD -> g.fx.chips(x, y, z, 6);
            case EARTH, SAND, FOLIAGE -> g.fx.puff(x, y, z);
            default -> g.fx.chips(x, y, z, 2);
        }
        if (g.sfx != null) g.sfx.play(mat == rpg.world.Blocks.Material.METAL ? "bullet.metal" : mat == rpg.world.Blocks.Material.WOOD ? "bullet.wood" : "bullet.hard", x, y, z, 0.7f, 1f, 30);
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
    /** How many rounds have struck a block (wooden cover keeps count until it breaks). */
    public int struck(int x, int y, int z) { return blockHits.getOrDefault(rpg.world.Voxels.cellKey(x, y, z), 0); }
    /** Wooden blocks at body height that are not part of a building's structure (crates, barricades, fences, planks). */
    public boolean breakable(int x, int y, int z) {
        int b = g.vox.block(x, y, z);
        return b == rpg.world.Blocks.PLANKS || b == rpg.world.Blocks.FENCE || b == rpg.world.Blocks.TARRED_PLANKS || b == rpg.world.Blocks.CRATE;
    }

    /** Fills the gun from a box of rounds in the pack: a magazine swapped, a revolver's cylinder emptied and refilled, or shells loaded one at a time. */
    /**
     * A reload under way: the rounds move when the magazine seats (or the cylinder closes), not when the key is
     * pressed. Interrupted before that point - the gun put away, swapped, dropped, the shooter downed - nothing moves and no
     * box is opened; after it, what was loaded stays loaded.
     */
    record Pending(Actor by, ItemStack gun, int charges, ItemDef box, double commitAt) {}
    private Pending pending;
    void reload(Actor a, ItemStack gun, CityItems.GunStats stats) {
        if (a.sheathed || a.eq.get(ItemDef.Slot.MAIN) != gun) return;   // a gun that is put away is not reloaded
        ItemDef box = stats.ammo();
        if (a != g.player) { npcReload(a, gun, stats, box); return; }
        if (box == null || !a.has(box, 1)) { if (a == g.player && g.time - shownAt > 1.5) { shownAt = g.time; city.notices.post("Out of rounds. Buy " + (box == null ? "ammunition" : box.name.toLowerCase()) + " at the Gunstore."); } return; }
        var model = Guns.model(gun.def);
        reloadingBy = a;
        float slow = 1 + 0.6f * a.hurtArms();   // a hurt arm fumbles the reload
        double t;
        switch (model.cls().reload) {
            case SHELLS -> {
                // shell by shell: a box is opened for the first shell, and each one goes in on its own beat
                a.takeItems(box, 1); g.state.burn(box, 1);
                loadingShells = gun; nextShell = g.time + model.reload() * slow; t = model.reload() * slow * (stats.magazine() - gun.charges);
            }
            case CYLINDER -> {
                // the empties ejected together and the cylinder refilled: longer the more chambers are spent
                int spent = stats.magazine() - gun.charges;
                t = (0.8 + model.reload() * spent / stats.magazine()) * slow;
                pending = new Pending(a, gun, stats.magazine(), box, g.time + t * 0.85);
            }
            default -> { t = model.reload() * slow; pending = new Pending(a, gun, stats.magazine(), box, g.time + t * 0.72); }
        }
        reloadUntil = g.time + t;
        a.gunReloadStart = g.time; a.gunReloadTime = (float) t; a.gunReloadBeat = model.cls().reload == Guns.Reload.SHELLS ? model.reload() * slow : 0;
        if (a == g.player) city.say("Reloading...");
        if (g.sfx != null) g.sfx.play(reloadSound(model), a.x, a.eyeY(), a.z, 0.65f, reloadRate(model, t), 16);
    }
    /**
     * Anyone but the player reloads on their own clock: the gun cannot fire until the reload is done (the actor's own
     * recovery timer), one box spent for the magazine, or one per shell loaded. Nothing is shared with the player's reload.
     */
    private void npcReload(Actor a, ItemStack gun, CityItems.GunStats stats, ItemDef box) {
        if (box == null || !a.has(box, 1)) return;
        var model = Guns.model(gun.def);
        float slow = 1 + 0.6f * a.hurtArms();
        int spent = stats.magazine() - gun.charges;
        double t = switch (model.cls().reload) {
            case SHELLS -> model.reload() * slow * spent;
            case CYLINDER -> (0.8 + model.reload() * spent / stats.magazine()) * slow;
            default -> model.reload() * slow;
        };
        if (model.cls().reload == Guns.Reload.SHELLS) { int k = Math.min(spent, a.count(box)); a.takeItems(box, k); g.state.burn(box, k); gun.charges += k; }
        else { a.takeItems(box, 1); g.state.burn(box, 1); gun.charges = stats.magazine(); }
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
        if (gun.charges >= stats.magazine()) return;
        if (Guns.model(gun.def).cls().reload == Guns.Reload.CYLINDER && gun.charges > 0 && gun.charges >= stats.magazine() - 1) return;   // nothing worth ejecting
        reload(a, gun, stats);
    }
    private double lastShot = -99;
    /** A shot's line for the AI to hear and see: who fired, from where, which way, how far, when. */
    public record ShotLine(long shooter, float x, float y, float z, float dx, float dy, float dz, float length, double at) {}
    public final java.util.ArrayDeque<ShotLine> recent = new java.util.ArrayDeque<>();
    /** Where and when shots were fired in the last two minutes ({x, z, time}): how violent a place has lately been. */
    public final java.util.ArrayDeque<double[]> gunfire = new java.util.ArrayDeque<>();
    /** Shots fired within r of a point in the last given seconds. */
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
    public void update(float dt) {
        // a staged reload: interrupted before the magazine seats, nothing moves; at the seat the rounds go in
        if (pending != null) {
            Actor by = pending.by();
            if (!by.alive || by.sheathed || by.eq.get(ItemDef.Slot.MAIN) != pending.gun()) interruptReload(by);
            else if (g.time >= pending.commitAt()) {
                if (by.has(pending.box(), 1)) { by.takeItems(pending.box(), 1); g.state.burn(pending.box(), 1); pending.gun().charges = pending.charges(); }
                pending = null;
            }
        }
        if (loadingShells != null && (g.player.sheathed || g.player.eq.get(ItemDef.Slot.MAIN) != loadingShells)) interruptReload(g.player);
        // shells go in one at a time; a burst's remaining rounds follow at the gun's cycle
        if (loadingShells != null && g.time >= nextShell) {
            var st = CityItems.GUNS.get(loadingShells.def.id);
            if (st == null || g.player.eq.get(ItemDef.Slot.MAIN) != loadingShells) loadingShells = null;
            else { loadingShells.charges++; if (g.sfx != null) g.sfx.play("gun.shell", g.player.x, g.player.eyeY(), g.player.z, 0.5f); nextShell = g.time + Guns.model(loadingShells.def).reload() * (1 + 0.6f * (reloadingBy == null ? 0 : reloadingBy.hurtArms())); if (loadingShells.charges >= st.magazine()) { loadingShells = null; reloadUntil = g.time; } }
        }
        if (burstLeft > 0 && burstBy != null && burstBy.cs.reload <= 0) { burstLeft--; Actor by = burstBy; if (burstLeft == 0) burstBy = null; if (!fire(by, burstYaw, burstPitch)) burstLeft = 0; else if (burstLeft == 0) by.cs.reload = 0.35f; }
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
