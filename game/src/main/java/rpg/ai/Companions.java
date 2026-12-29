package rpg.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;

/** Whoever's walkin' with somebody: where they go and who they square up to. Who comes along, why and for how much is dark.social.Crew. */
public final class Companions {
    public enum Order { FOLLOW, HOLD, MOVE }

    private final Rpg g;
    private final Brain brain;
    Companions(Rpg g, Brain brain) { this.g = g; this.brain = brain; }

    /** Everybody with this one, longest first. */
    public List<Npc> of(Actor leader) {
        List<Npc> l = new ArrayList<>();
        for (Npc n : g.npcs) if (n.companionOf == leader.id && n.alive) l.add(n);
        l.sort(Comparator.comparingDouble(n -> n.companionSince));
        return l;
    }
    /** The one way in, for a friend or your outfit's helper. His own side gets written down so he can have it back. */
    public void join(Npc n) {
        if (n.companionOf == 0) { n.homeTeam = n.team; n.companionSince = g.time; }
        n.companionOf = g.player.id; n.team = g.player.team; n.order = Order.FOLLOW;
        n.hostileToPlayer = false; n.goal = Brain.Goal.FOLLOW; n.nextThink = 0; n.hunt = null; n.investigation = null; n.hasGoalPos = false; n.legs = null; n.failStreak = 0;
        if (n.duty != null && n.duty.kind == Duty.Kind.MOVE_ASIDE) n.duty = null;
        if (n.seated) brain.seating.stand(n);
        g.interact.cancel(n, "came along");
    }
    /** And the one way out. */
    public void leave(Npc n) {
        if (n.companionOf == 0) return;
        n.companionOf = 0; n.pace = 1; n.order = Order.FOLLOW; n.team = n.homeTeam; n.goal = Brain.Goal.IDLE; n.nextThink = 0; n.hasGoalPos = false; n.legs = null;
        if (n.seated) brain.seating.stand(n);
    }
    /** Follow, wait here, go there. That's all of 'em. */
    public void command(Npc n, Order o, float x, float z) {
        if (n.companionOf == 0 || !n.alive) return;
        float[] at = o == Order.MOVE ? standable(n, x, z) : new float[]{n.x, n.z};
        n.order = o; n.orderX = at[0]; n.orderZ = at[1]; n.hasGoalPos = false; n.legs = null; n.nextThink = 0; n.failStreak = 0;
        g.state.commit("CompanionOrdered", g.player.id, n.id, rpg.world.Places.jurisdiction(n.x, n.z), 0, o + String.format(java.util.Locale.ROOT, " (%.0f, %.0f)", n.orderX, n.orderZ));
    }

    /** Who he's up against right now. Null: nobody he's gotta touch. */
    Actor foe(Npc n) {
        Actor l = g.actor(n.companionOf), e = l == null || !l.alive || g.city == null ? null : g.city.crew.threat(n, l);
        if (e != null) n.pace = 1;   // strollin' speed's for strollin', not for throwin' hands
        return e;
    }
    boolean runs(Npc n, Actor foe) { return g.city != null && g.city.crew.runs(n, foe); }
    boolean ownTrouble(Npc n) { return g.city != null && g.city.crew.ownTrouble(n); }

    /** Nobody to fight: his own business first, then what he was told. */
    void act(Npc n) {
        Actor leader = g.actor(n.companionOf);
        if (leader == null || !leader.alive) { g.ai.desire(n, AiSystem.A_HOLD); return; }
        n.pace = 1.1f;
        if (g.city != null && g.city.crew.act(n, leader)) return;
        if (n.order != Order.FOLLOW) {
            if (brain.goTo(n, n.orderX, n.orderZ, false, .8f)) { g.ai.desire(n, AiSystem.A_IDLE); n.wantYaw = (float) Math.atan2(-(leader.x - n.x), -(leader.z - n.z)); n.lastOutcome = "waiting where you said"; }
            else n.lastOutcome = "going where you said";
            return;
        }
        if (g.city != null && g.city.crew.lost(n, leader)) return;
        float d = n.distTo(leader); boolean still = Math.hypot(leader.vx, leader.vz) < .3;
        // you stopped: he stops too, wherever he is, and looks at you. No shufflin' into formation
        if (still && d < 3 && d > 1) { g.ai.desire(n, AiSystem.A_IDLE); n.wantYaw = (float) Math.atan2(-(leader.x - n.x), -(leader.z - n.z)); n.lastOutcome = "with " + leader.name; return; }
        n.lastOutcome = "walking with " + leader.name;
        if (d < 8 && Math.abs(n.y - leader.y) < 1.2f && beside(n, leader)) return;
        float sin = (float) Math.sin(leader.yaw), cos = (float) Math.cos(leader.yaw), x = leader.x + sin * 1.6f, z = leader.z + cos * 1.6f;
        if (!Waypoints.clear(g.vox, leader.x, leader.z, x, z)) { x = leader.x; z = leader.z; }
        if (brain.goTo(n, x, z, d > 5 || Math.hypot(leader.vx, leader.vz) > 3, .8f)) { g.ai.desire(n, AiSystem.A_IDLE); n.wantYaw = leader.yaw; }
    }

    /** Shoulder to shoulder: he heads for where you'll be in a second and keeps your speed, so he ain't runnin' and stoppin' behind you. */
    private boolean beside(Npc n, Actor l) {
        float v = (float) Math.hypot(l.vx, l.vz), fx = v > .3f ? l.vx / v : (float) -Math.sin(l.yaw), fz = v > .3f ? l.vz / v : (float) -Math.cos(l.yaw), rx = -fz, rz = fx;
        float dx = n.x - l.x, dz = n.z - l.z, off = dx * rx + dz * rz, along = dx * fx + dz * fz, s = slot(n);
        // whichever side he's on already, he don't cut across you
        if (Math.abs(s) == 1 && Math.abs(off) > .3f) s = Math.signum(off) * Math.abs(s);
        float side = 0, back = 0, ahead = Math.max(1.2f, v * 1.1f); boolean room = false;
        for (float k : new float[]{s, -s}) { side = k * 1.25f; if (Waypoints.clear(g.vox, l.x, l.z, l.x + rx * side, l.z + rz * side) && Waypoints.clear(g.vox, l.x + rx * side, l.z + rz * side, l.x + rx * side + fx * ahead, l.z + rz * side + fz * ahead)) { room = true; break; } }
        // no room next to you: right behind you
        if (!room) { side = 0; back = 1.5f; }
        float x = l.x + rx * side + fx * (ahead - back), z = l.z + rz * side + fz * (ahead - back);
        if (!Waypoints.clear(g.vox, n.x, n.z, x, z) || !g.vox.navigation.validPoint(x, l.y, z, q -> !q.locked)) return false;
        // you're standin' there: he comes over from wherever he is. You're walkin': he drops back or catches up
        float want = v < .3f ? Math.clamp((float) Math.hypot(n.x - x, n.z - z) * 1.1f, .9f, 5.2f) : Math.clamp(v - (along + back + .25f) * 1.1f, .15f, 5.2f); boolean run = want > 3.2f;
        n.legs = null; n.pace = want / (run ? g.cfg.jogSpeed : g.cfg.npcWalk);
        if (!n.hasGoalPos || Math.hypot(n.gx - x, n.gz - z) > .3) { n.gx = x; n.gz = z; n.goalY = l.y; n.hasGoalPos = true; g.game.commands().agentGoal(n.agent, x, l.y, z); }
        g.ai.desire(n, run ? AiSystem.A_RUN : AiSystem.A_GOTO); return true;
    }

    /** The nearest bit of floor to where you pointed. */
    float[] standable(Npc n, float x, float z) {
        Actor leader = g.actor(n.companionOf);
        float level = leader != null ? leader.y : n.y;
        java.util.function.Predicate<rpg.objects.Door> may = d -> !d.locked || d.keeps(n.id);
        for (int r = 0; r <= 4; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            float px = (float) Math.floor(x) + dx + 0.5f, pz = (float) Math.floor(z) + dz + 0.5f;
            float top = rpg.world.WorldMap.standY(px, pz);
            for (float lv : new float[]{level, Float.isFinite(top) ? top : level}) {
                float y = g.vox.navigation.standY(px, lv, pz);
                if (Float.isFinite(y) && Math.abs(y - lv) <= 1.2f && g.vox.navigation.validPoint(px, y, pz, may)) return new float[]{r == 0 ? x : px, r == 0 ? z : pz};
            }
        }
        return new float[]{x, z};
    }

    /** Which side of you he walks on. The first one's on your right. */
    private float slot(Npc n) { int i = Math.max(0, of(g.actor(n.companionOf)).indexOf(n)); return (i % 2 == 0 ? 1 : -1) * (1 + i / 2); }
}
