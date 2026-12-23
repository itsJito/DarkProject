package dark.combat;

import dark.City;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * Thrown explosives: a grenade is a simulated projectile with a fuse - thrown from the hand along the aim,
 * falling under gravity, bouncing off the world and rolling to a stop - that goes off when its fuse runs out, wherever it
 * lies. The blast hurts everyone within its radius who is not shielded from it by solid cover (less the further away),
 * through the combat system's own resolution so witnesses and the law follow; it shatters glass and breaks wooden cover
 * near it, throws up debris, a flash and smoke, and is heard far off. A sticky bomb is the same blast, but it stops dead on
 * the first surface it touches - or on the first person, and rides along with them - instead of bouncing.
 */
public final class Explosives {
    public static final float FUSE = 3.0f, RADIUS = 6f, DAMAGE = 9f, GRAVITY = 18f;
    /** One live grenade in the world. */
    public static final class Live {
        public float x, y, z, vx, vy, vz, fuse; public final long owner; public final ItemDef def; public boolean resting;
        /** A sticky bomb stuck to a person (0: none), and where on them. */
        public long stuckTo; float ox, oy, oz;
        boolean sticky() { return "sticky".equals(def.thrown); }
        Live(long owner, ItemDef def) { this.owner = owner; this.def = def; }
    }
    private final Rpg g;
    private final City city;
    public final List<Live> live = new ArrayList<>();
    public long thrown, exploded;
    public double blastUntil = -1; public float blastX, blastY, blastZ;
    /** How long the blast lights its surroundings (a white flash fading through orange). */
    public static final float BLAST_LIGHT = 0.45f;

    public Explosives(Rpg g, City city) { this.g = g; this.city = city; }

    public static boolean explosive(ItemDef d) { return d != null && ("grenade".equals(d.thrown) || "sticky".equals(d.thrown)); }

    /** Throws one grenade from the actor's hand (CombatSystem.throwOne hands grenades here). */
    public boolean throwGrenade(Actor a, float yaw, float pitch, float wind) {
        ItemStack held = a.eq.get(ItemDef.Slot.MAIN);
        if (held == null || !explosive(held.def) || g.time - a.throwAt < 0.6) return false;
        a.throwAt = g.time;
        held.amount--;
        if (held.amount <= 0) a.eq.set(ItemDef.Slot.MAIN, null);
        g.state.burn(held.def, 1);
        Live l = new Live(a.id, held.def);
        float speed = 9 + 9 * Math.max(0.3f, Math.min(1, wind));
        float p = pitch + 0.18f;
        l.x = a.x + (float) -Math.sin(yaw) * 0.5f; l.y = a.eyeY() - 0.1f; l.z = a.z + (float) -Math.cos(yaw) * 0.5f;
        l.vx = (float) (-Math.sin(yaw) * Math.cos(p)) * speed; l.vy = (float) Math.sin(p) * speed; l.vz = (float) (-Math.cos(yaw) * Math.cos(p)) * speed;
        l.fuse = FUSE;
        live.add(l);
        thrown++;
        if (g.sfx != null) g.sfx.play("throw", a.x, a.eyeY(), a.z, 0.6f);
        g.state.commit("GrenadeThrown", a.id, 0, rpg.world.Places.jurisdiction(a.x, a.z), 0, held.def.name);
        g.ai.arms.shown(a, rpg.ai.Arms.Kind.SHOT);
        return true;
    }

    public void update(float dt) {
        for (int i = live.size() - 1; i >= 0; i--) {
            Live l = live.get(i);
            l.fuse -= dt;
            if (l.stuckTo != 0) { Actor v = g.actor(l.stuckTo); if (v != null && v.alive) { l.x = v.x + l.ox; l.y = v.y + l.oy; l.z = v.z + l.oz; } else l.stuckTo = 0; }
            else if (!l.resting) step(l, dt);
            if (l.fuse <= 0) { live.remove(i); explode(l); }
        }
    }
    /** Moves a grenade: gravity, a bounce off whatever face it meets (losing most of its speed), rolling to rest. */
    void step(Live l, float dt) {
        int n = 4;
        float h = dt / n;
        for (int k = 0; k < n; k++) {
            l.vy -= GRAVITY * h;
            float nx = l.x + l.vx * h, ny = l.y + l.vy * h, nz = l.z + l.vz * h;
            if (l.sticky()) {
                for (Actor v : g.actors()) if (v.alive && v.id != l.owner && Math.abs(nx - v.x) < 0.45f && Math.abs(nz - v.z) < 0.45f && ny > v.y && ny < v.y + 1.9f) {
                    l.stuckTo = v.id; l.ox = nx - v.x; l.oy = ny - v.y; l.oz = nz - v.z; l.resting = true; l.vx = l.vy = l.vz = 0; return;
                }
                if (g.vox.solid((int) Math.floor(nx), (int) Math.floor(ny), (int) Math.floor(nz)) || g.vox.solid((int) Math.floor(nx), (int) Math.floor(ny - 0.08f), (int) Math.floor(nz))) {
                    l.resting = true; l.vx = l.vy = l.vz = 0; if (g.sfx != null) g.sfx.play("soft", l.x, l.y, l.z, 0.5f); return;
                }
                l.x = nx; l.y = ny; l.z = nz; continue;
            }
            if (g.vox.solid((int) Math.floor(nx), (int) Math.floor(l.y), (int) Math.floor(l.z))) { l.vx = -l.vx * 0.35f; nx = l.x; bounce(l); }
            if (g.vox.solid((int) Math.floor(l.x), (int) Math.floor(l.y), (int) Math.floor(nz))) { l.vz = -l.vz * 0.35f; nz = l.z; bounce(l); }
            if (g.vox.solid((int) Math.floor(nx), (int) Math.floor(ny - 0.08f), (int) Math.floor(nz))) {
                if (l.vy < 0) { ny = (float) Math.floor(ny - 0.08f) + 1.08f; if (Math.abs(l.vy) > 1.5f) bounce(l); l.vy = -l.vy * 0.3f; l.vx *= 0.6f; l.vz *= 0.6f; }
                else { l.vy = 0; ny = l.y; }
                if (Math.abs(l.vy) < 0.6f && Math.hypot(l.vx, l.vz) < 0.3f) { l.resting = true; l.vx = l.vy = l.vz = 0; }
            }
            l.x = nx; l.y = ny; l.z = nz;
            if (l.resting) break;
        }
    }
    private void bounce(Live l) { if (g.sfx != null) g.sfx.play("bullet.metal", l.x, l.y, l.z, 0.35f, 1.4f, 20); }

    /** A charge going off where it lies (a placed charge, a cooked grenade, a scripted check): the same blast as a thrown one. */
    public void detonate(long owner, ItemDef def, float x, float y, float z) {
        Live l = new Live(owner, def); l.x = x; l.y = y; l.z = z; l.resting = true;
        explode(l);
    }

    /** The blast. */
    void explode(Live l) {
        exploded++;
        Actor owner = g.actor(l.owner);
        blastUntil = g.time + BLAST_LIGHT; blastX = l.x; blastY = l.y + 0.5f; blastZ = l.z;
        if (g.fx != null) {
            int under = g.vox.block((int) Math.floor(l.x), (int) Math.floor(l.y - 0.2f), (int) Math.floor(l.z));
            var mat = rpg.world.Blocks.material(under);
            int ground = switch (mat) { case EARTH -> 0x5E4A34; case SAND -> 0xB8A47A; case FOLIAGE -> 0x4C5A30; case WOOD -> 0x7A5A38; case METAL -> 0x5C6066; default -> 0x77736C; };
            float cam = (float) Math.hypot(g.player.x - l.x, g.player.z - l.z);
            g.fx.explosion(l.x, l.y, l.z, RADIUS, ground, cam);
        }
        if (g.sfx != null) {
            g.sfx.play("explosion", l.x, l.y, l.z, 1f, 0.92f + (float) (exploded % 5) * 0.04f, 140);
            g.sfx.play("bullet.hard", l.x, l.y + 0.5f, l.z, 0.5f, 0.7f, 25);   // fragments striking what is near
        }
        if (owner != null && !(owner instanceof rpg.ai.Npc on && (on.watch() || on.soldier))) g.law.crime(owner, "EXPLOSION", 0, 0, null, g.state.newRequestId());
        g.noise(owner, l.x, l.y, l.z, 120, 1f);
        g.state.commit("Explosion", l.owner, 0, rpg.world.Places.jurisdiction(l.x, l.z), 0, l.def.name + String.format(" at (%.1f, %.1f)", l.x, l.z));
        // people: hurt unless solid cover stands between them and the blast; whoever lives through it close is thrown
        // down, and the dead lying near it are torn and thrown as well
        java.util.List<Actor> caught = new java.util.ArrayList<>(g.actors());
        for (rpg.ai.Npc n : g.npcs) if (!n.alive && n.loaded && n.ragdoll != 0 && n.corpse != 0) caught.add(n);
        for (Actor v : caught) {
            float d = (float) Math.sqrt((v.x - l.x) * (v.x - l.x) + (v.chestY() - l.y - 0.3f) * (v.chestY() - l.y - 0.3f) + (v.z - l.z) * (v.z - l.z));
            if (d > RADIUS) continue;
            if (!g.vox.clear(l.x, l.y + 0.3f, l.z, v.x, v.chestY(), v.z, false)) continue;
            float k = 1 - d / RADIUS;
            float ux = (v.x - l.x) / Math.max(0.1f, d), uz = (v.z - l.z) / Math.max(0.1f, d);
            // the share of health the blast takes at this distance: lethal within a couple of metres, a wound at its edge
            float dmg = 0.15f + 1.6f * k * k;
            float tear = k > 0.55f ? 1 + (k - 0.55f) * 1.5f : 0;
            // where it strikes: the part facing the blast at the height it went off (low blasts take legs, high the head)
            float hy = Math.max(v.y + 0.3f, Math.min(v.y + v.height - 0.1f, l.y + 0.35f + (1 - k) * 0.6f));
            float hx = v.x - ux * v.radius * 0.6f, hz = v.z - uz * v.radius * 0.6f;
            if (!v.alive) {
                if (g.gore != null && v instanceof rpg.ai.Npc body) g.gore.corpseHit(owner, body, dmg, ItemDef.DamageType.BLUNT, tear, hx, hy, hz, ux, uz);
                continue;
            }
            rpg.combat.CombatSystem.Projectile p = new rpg.combat.CombatSystem.Projectile();
            p.owner = owner; p.x = hx; p.y = hy; p.z = hz;
            p.vx = ux * 40; p.vy = 12; p.vz = uz * 40;
            p.type = ItemDef.DamageType.BLUNT; p.skill = rpg.skill.Skill.ARCHERY; p.impact = 60 * k + 20;
            p.potential = dmg; p.weapon = new rpg.item.ItemStack(l.def, 1); p.tear = tear;
            if (owner != null) g.combat.resolve(owner, v, dmg, p.impact, p.type, p, hx, hy, hz, l.def.name, false);
            else g.combat.environmentalDamage(v, Math.max(1, Math.round(dmg * v.maxHp())), "a " + l.def.name.toLowerCase());
            if (v.alive && k > 0.25f && g.reactions != null) g.reactions.knockDown(v, ux, uz, 90 + 160 * k, hx, hy, hz);
            if (v == g.player && g.fx != null) g.fx.shake = Math.max(g.fx.shake, 0.6f + k);
        }
        // the world: glass shatters and wooden cover breaks near the blast
        int r = (int) Math.ceil(RADIUS * 0.7f);
        for (int x = (int) l.x - r; x <= (int) l.x + r; x++) for (int y = (int) l.y - 1; y <= (int) l.y + 3; y++) for (int z = (int) l.z - r; z <= (int) l.z + r; z++) {
            float d = (float) Math.sqrt((x + 0.5f - l.x) * (x + 0.5f - l.x) + (y + 0.5f - l.y) * (y + 0.5f - l.y) + (z + 0.5f - l.z) * (z + 0.5f - l.z));
            if (d > RADIUS * 0.7f) continue;
            int b = g.vox.block(x, y, z);
            if (rpg.world.Blocks.glass(b) && g.glass != null) g.glass.shatter(x, y, z, x + 0.5f, y + 0.5f, z + 0.5f, x + 0.5f - l.x, y + 0.5f - l.y, z + 0.5f - l.z, 2f, owner);
            else if (d < RADIUS * 0.45f && city.firearms.breakable(x, y, z)) city.firearms.breakBlock(owner, x, y, z, b);
        }
    }
}
