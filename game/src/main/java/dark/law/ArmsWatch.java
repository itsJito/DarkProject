package dark.law;

import dark.City;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.item.ItemDef;

/**
 * The police answer to a weapon out in the street. A weapon pointed at an officer is an immediate offence: the officer
 * calls it and the pursuit opens at one star. A weapon only carried drawn is talked down first. The nearest officer who
 * can see it tells the player to put it away, closes in to keep an eye on them and gives a last warning. If it is still
 * out after that, it becomes the same offence. Putting it away at any point settles it, and the officer says so.
 *
 * <p>Only what an officer actually sees counts (line of sight, range, the officer awake and on their feet). Civilians who
 * see a weapon out call the nearest officer over (rpg.ai.Arms); the officer then takes it from there.
 */
public final class ArmsWatch {
    /** How far an officer notices a drawn weapon (m), the seconds between the warning steps, and the cooldown after a call. */
    public static final float SIGHT = 22, STEP = 6, AIM_WIDTH = 0.75f, COOLDOWN = 30;
    private final Rpg g;
    private final City city;
    /** 0 none, 1 told to put it away, 2 last warning. */
    public int stage;
    /** The officer doing the talking (0 none), when the last warning step was given and when the last offence was called. */
    public long officer;
    public double stageAt = -999, calledAt = -999;
    private double checkAt;
    /** Totals, for the checks and the debug panel. */
    public long warnings, aimedCalls, heldCalls, settled;

    public ArmsWatch(Rpg g, City city) { this.g = g; this.city = city; }

    /** Whether the player has any weapon out (a gun drawn, or a melee weapon in hand). */
    boolean drawn() {
        var p = g.player;
        if (!p.alive || p.sheathed) return false;
        if (city.loadout.drawn() != null) return true;
        ItemDef m = p.main();
        return m != null && m.reach > 0 && g.combat.drawn(p);
    }

    boolean gun() { return city.loadout.drawn() != null && !g.player.sheathed; }

    /** The cached awareness sample can lag a just-drawn weapon; test the current sight line before issuing an order. */
    private boolean seesWeaponNow(Npc n) {
        var p = g.player;
        return g.ai.canSee(n,p) || g.ai.stealth.exposure(n,p)>=rpg.ai.Stealth.CLEAR;
    }

    /** The current officer keeps attending their warning while the weapon remains in sight. */
    public boolean warningInSight(Npc n) {
        return stage > 0 && officer == n.id && !g.notarget() && city.law.state == CityLaw.State.FREE
                && drawn() && able(n) && n.distTo(g.player) < SIGHT && seesWeaponNow(n);
    }

    /** Whether the player's aim is laid on this officer: the aim held with a gun out and the line within a body's width. */
    public boolean aimedAt(Npc n) {
        if (!gun()) return false;
        var c = g.controller;
        if (city.klasp.aimedAt == n) return true;
        if (!c.in.offDown) return false;
        float cp = (float) Math.cos(c.camPitch);
        float fx = (float) -Math.sin(c.camYaw) * cp, fy = (float) Math.sin(c.camPitch), fz = (float) -Math.cos(c.camYaw) * cp;
        float vx = n.x - c.cx, vy = n.chestY() - c.cy, vz = n.z - c.cz;
        float along = vx * fx + vy * fy + vz * fz;
        if (along < 1) return false;
        float ox = vx - fx * along, oy = vy - fy * along, oz = vz - fz * along;
        return Math.sqrt(ox * ox + oy * oy + oz * oz) < AIM_WIDTH + along * 0.01f;
    }

    /** An officer able to answer: on duty in the city, awake, on their feet and not already fighting. */
    boolean able(Npc n) {
        return n.alive && n.loaded && n.watch() && !n.asleep() && n.ragdoll == 0
                && (n.goal != rpg.ai.Brain.Goal.FIGHT || n.fightTarget == g.player.id)
                && n.goal != rpg.ai.Brain.Goal.HELD;
    }

    public void update(float dt) {
        if (g.time - checkAt < 0.2) return;
        checkAt = g.time;
        var p = g.player;
        boolean wanted = city.enforcement.hud()[0] > 0;
        if (!drawn() || g.notarget() || city.law.state != CityLaw.State.FREE) {
            if (stage > 0) {
                // put away: the officer who was talking says so, if they are still watching
                Npc o = g.actor(officer) instanceof Npc n ? n : null;
                // A warning is already witnessed evidence. Holstering settles that warning even if the officer's next
                // sight sample is late, or the player briefly steps behind a crowd while putting it away.
                if (o != null && o.alive && o.distTo(p) < SIGHT && drawnGone()) { order(o, stage >= 2 ? "Smart choice. Keep it that way." : "Thank you. Keep it holstered."); o.watchUntil = Math.min(o.watchUntil, g.time + 4); settled++; }
                stage = 0; officer = 0;
            }
            return;
        }
        // A previous call must not suppress a fresh, visible warning after the case is cleared. Wanted status itself
        // prevents duplicate calls while the same incident is active.
        if (wanted) return;
        if (!dark.world.DevCity.inCity(p.x, p.z)) return;
        // pointed at an officer: called at once
        Npc nearest = null; float nd = SIGHT;
        for (Npc n : g.npcs) {
            if (!able(n)) continue;
            float d = n.distTo(p);
            if (d > SIGHT || !seesWeaponNow(n)) continue;
            if (aimedAt(n)) { call(n, n.id, "Drop the weapon! Now!"); aimedCalls++; return; }
            if (d < nd) { nd = d; nearest = n; }
        }
        if (nearest == null) return;
        if (stage == 0 || !(g.actor(officer) instanceof Npc cur) || !able(cur) || cur.distTo(p) > SIGHT || !seesWeaponNow(cur)) {
            if (stage == 0) {
                officer = nearest.id; stage = 1; stageAt = g.time; warnings++;
                watch(nearest, gun() ? "Hey! Put the gun away, now." : "Hey! Put that weapon away.");
            } else officer = nearest.id;   // another officer takes over where the last one left off
            return;
        }
        if (g.time - stageAt < STEP) { seen(cur); cur.watchUntil = g.time + STEP + 2; return; }
        if (stage == 1) { stage = 2; stageAt = g.time; warnings++; watch(cur, gun() ? "Last warning. Holster that weapon!" : "Last warning. Put it down!"); return; }
        call(cur, 0, "That's it. Hands where I can see them!");
        heldCalls++;
    }

    /** An officer's order cuts across whatever idle remark they were making (it is not queued behind "I see you."). */
    private void order(Npc n, String word) {
        n.speechUntil = Math.min(n.speechUntil, g.time - 1);
        g.ai.say(n, word);
    }

    private boolean drawnGone() { return !drawn(); }

    /**
     * The officer has the weapon in sight: it is what they are watching (the brain's watch goal outranks a patrol round,
     * so an officer who has given a warning stops walking their beat and keeps their eyes on the one they warned).
     */
    private void seen(Npc n) {
        n.watchTarget = g.player.id; n.armsAt = g.time; n.armsKind = rpg.ai.Arms.Kind.DRAW;
    }

    private void watch(Npc n, String word) {
        // The general drawn-weapon reaction may have started the nearby officer's combat goal in the same frame.
        // A visible, un-aimed weapon is handled as a warning first; reset that provisional goal so it cannot drown it.
        if (n.goal == rpg.ai.Brain.Goal.FIGHT && n.fightTarget == g.player.id) {
            n.fightTarget = 0;
            n.goal = rpg.ai.Brain.Goal.IDLE;
        }
        seen(n); n.watchUntil = g.time + STEP * 2 + 4; n.nextThink = 0;
        n.goalRest.remove(rpg.ai.Brain.Goal.WATCH);
        n.wantYaw = (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z));
        order(n, word);
        n.lastOutcome = "told " + g.player.name + " to put their weapon away";
    }

    /** The offence called by an officer who saw it (victim: the officer when it was pointed at them). */
    private void call(Npc n, long victim, String word) {
        order(n, word);
        n.wantYaw = (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z));
        seen(n); n.watchUntil = g.time + 20; n.nextThink = 0;
        calledAt = g.time; stage = 0; officer = 0;
        g.law.witnessedBrandishing(n, victim, g.state.newRequestId());
        n.lastOutcome = victim != 0 ? "had a gun pointed at them" : "saw " + g.player.name + " refuse to put a weapon away";
    }
}
