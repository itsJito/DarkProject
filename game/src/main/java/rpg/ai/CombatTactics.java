package rpg.ai;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.item.ItemDef;
import rpg.world.Places;

/** Short movement commitments, chosen from visible threats, visible allies and actual incoming fire. */
final class CombatTactics {
    enum Kind { COVER, FLANK, ANCHOR, SUPPORT, HIGH_GROUND }
    static final class Plan {
        Kind kind;
        long target;
        float x, y=Places.FLOOR, z, sourceX, sourceZ;
        double until;
    }
    /** How long a trained shooter fights from a piece of cover before the doctrine sends them to cover again (s). */
    static final double COVER_AGAIN = 6;
    private final Rpg g;
    private final Squads squads;
    CombatTactics(Rpg g) { this.g = g; squads=new Squads(g); }

    boolean move(Npc n, Actor foe, boolean visible) {
        Plan plan = n.tactic;
        if (plan != null && (plan.target != foe.id || g.time >= plan.until || n.stuck || !g.vox.navigation.validPoint(plan.x,plan.y,plan.z,d->!d.locked || d.keeps(n.id)))) n.tactic = plan = null;
        if (plan != null) {
            // A moving attacker can expose cover. Reconsider only when actually seen.
            if (plan.kind == Kind.COVER && visible && !covered(foe.x, foe.eyeY(), foe.z, plan.x, n.eyeY(), plan.z)) n.tactic = plan = null;
        }
        if (plan == null && visible && g.time >= n.nextTactic && n.distTo(foe) > 3.5f && !n.cs.busy()) {
            n.nextTactic = g.time + 1.2;
            int allies = allies(n, foe);
            boolean fire = incoming(n) || n.cs.lastAttacker == foe.id && g.time - n.cs.lastHurt < 2 && ranged(foe)
                    || g.city.firearms.shotNear(n);
            // (DarkProject) in a gunfight people with guns fight from cover: shot at, reloading, hurt or facing a
            // drawn gun in the open, they take cover first and shoot from it (the short hold below makes them pop out
            // again), whatever their numbers; unarmed people under fire take cover as before
            // a shooter with a clear line takes the shot first: cover is for reloading, for when hurt, and between bursts
            // (two rounds from one spot), so the fight goes shoot - cover - lean out - shoot rather than hiding for good
            boolean armedFoe = fire || dark.item.CityItems.firearm(foe.main()) && !foe.sheathed;
            boolean gunfight = dark.item.CityItems.firearm(n.main()) && armedFoe
                    && (n.cs.reload > 0.4f || n.hp < n.maxHp() * 0.65f || n.shotsHere >= 2
                        // (police, SWAT, soldiers) trained to get to cover first when someone is shooting, then return fire
                        // from it, rather than stand in the open; once in cover they shoot from there (below)
                        || (n.watch() || n.soldier) && g.city.policeArms.firedRecently(foe)
                            && !covered(foe.x, foe.eyeY(), foe.z, n.x, n.eyeY(), n.z) && g.time - n.coverAt > COVER_AGAIN);
            boolean shooter = dark.item.CityItems.firearm(n.main());
            // (dark.law.Military) the firing line: half of them keep shooting while the other half gets behind something. all
            // thirty-five diving for cover at once meant nobody fired a fucking shot
            boolean line = n.soldier && shooter && g.city.military.station(n, foe) != null;
            if (line && (n.id & 1) == 0 && n.cs.reload <= 0.4f && n.hp >= n.maxHp() * 0.65f) return false;
            if (gunfight || !shooter && fire && (allies == 0 || n.hp < n.maxHp() * 0.65f || n.cs.reload > 0)) plan = cover(n, foe);
            if(plan==null && !line && Squads.ranged(n))plan=highGround(n,foe);
            if (plan == null && !line && allies > 0 && n.stamina > 25) {
                var order=squads.order(n,foe);
                if(order!=null && standable(order.x(),order.z()) && !occupied(n,order.x(),order.z())) {
                    Kind kind=switch(order.duty()){case ANCHOR->Kind.ANCHOR;case SUPPORT->Kind.SUPPORT;default->Kind.FLANK;};
                    plan=plan(kind,foe,order.x(),order.z(),Math.max(0.2,order.until()-g.time));
                }
            }
            if (plan != null) { n.tactic = plan; n.say(switch(plan.kind){case HIGH_GROUND->"Taking the high ground!";case COVER->"Taking cover!";case ANCHOR->"Holding the front!";case SUPPORT->"Covering from behind!";case FLANK->"Going around!";}, g.time + 2); }
        }
        if (plan == null) return false;
        n.wantYaw = (float) Math.atan2(-(plan.sourceX - n.x), -(plan.sourceZ - n.z));
        g.combat.setBlock(n, false);
        n.cs.draw = 0;
        boolean arrived = Math.hypot(n.x - plan.x, n.z - plan.z) < (plan.kind==Kind.HIGH_GROUND?.4f:.85f) && Math.abs(n.y-plan.y)<.8;
        if (arrived && plan.kind == Kind.FLANK) { n.tactic = null; n.nextTactic = g.time + 2.5; return false; }
        if(arrived && plan.kind==Kind.HIGH_GROUND){
            n.routeBook.success(g.vox,g.time,plan.x,n.y,plan.z);
            if(!visible){g.ai.desire(n,AiSystem.A_HOLD);n.lastOutcome="looking for the target from high ground";return true;}
            return false;
        }
        if (arrived && plan.kind==Kind.SUPPORT && Squads.ranged(n))return false;
        if (arrived && plan.kind==Kind.ANCHOR && n.distTo(foe)<3.6f)return false;
        // (DarkProject) a gun in hand fights from the cover it reached: with the foe in view it shoots from there (the
        // fight logic aims and fires) rather than ducking again and again without a shot
        if (arrived && plan.kind == Kind.COVER) n.coverAt = g.time;
        if (arrived && plan.kind == Kind.COVER && visible && dark.item.CityItems.firearm(n.main())) { n.lastOutcome = "shooting from cover"; return false; }
        if (arrived) {
            g.ai.desire(n, AiSystem.A_HOLD);
            n.lastOutcome = plan.kind==Kind.COVER?"in cover; waiting for an opening":plan.kind==Kind.SUPPORT?"holding support position":"holding the assigned line";
            // A short stay then a fresh decision: never track a hidden foe through cover.
            plan.until = Math.min(plan.until, g.time + 0.65);
        } else {
            if(plan.kind==Kind.HIGH_GROUND)g.ai.brain.goTo(n,plan.x,plan.y,plan.z,false,.3f);else g.ai.combatGoal(n, plan.x, plan.z);
            n.lastOutcome = switch(plan.kind){case HIGH_GROUND->"climbing to a clear firing position";case COVER->"moving into cover from incoming fire";case FLANK->"flanking with visible allies";case ANCHOR->"taking the front of the formation";case SUPPORT->"moving behind the front line";};
        }
        return true;
    }

    /**
     * (0.3.6, gamefixes: stutter in busy places) a search for high ground that found none is not made again for a while,
     * nor from about the same place: each was ~1,200 sight-checked points and up to three full route searches, repeated
     * every decision by every ranged fighter on flat ground where there is none - 30-40 ms hitches in a street fight.
     */
    static final double HIGH_GROUND_RETRY = 6;
    static final float HIGH_GROUND_MOVED = 4;
    private long searchedOn=-1;
    private Plan highGround(Npc n,Actor foe){
        if(n.y>foe.y+1.5f)return null;
        if(g.time<n.highGroundAt && Math.hypot(n.x-n.highGroundX,n.z-n.highGroundZ)<HIGH_GROUND_MOVED)return null;
        // (0.3.9, optimisation: hitches in a fight) one search a tick in the whole world: a melee of archers all looking
        // for a rise on the same frame was the long frames of a battle; the rest look on their next decision
        if(g.state.tick==searchedOn)return null;
        searchedOn=g.state.tick;
        Plan found=highGroundSearch(n,foe);
        if(found==null){n.highGroundAt=g.time+HIGH_GROUND_RETRY+(n.id%5)*0.4;n.highGroundX=n.x;n.highGroundZ=n.z;}
        return found;
    }
    private Plan highGroundSearch(Npc n,Actor foe){
        record Site(float x,float y,float z,float score){} var sites=new java.util.ArrayList<Site>();
        for(int dx=-12;dx<=12;dx+=2)for(int dz=-12;dz<=12;dz+=2)for(int dy=2;dy<=8;dy++){
            float x=(float)Math.floor(n.x)+dx+.5f,z=(float)Math.floor(n.z)+dz+.5f,y=(float)Math.floor(n.y)+dy;
            // (0.4.7) a firing position is footing: not a rung of a ladder, where an archer can neither stand nor draw
            int bx=(int)Math.floor(x),by=(int)Math.floor(y),bz=(int)Math.floor(z);
            if(rpg.world.Blocks.ladder(g.vox.block(bx,by,bz)) || rpg.world.Blocks.ladder(g.vox.block(bx,by-1,bz)))continue;
            if(Math.hypot(dx,dz)>12 || !g.vox.navigation.validPoint(x,y,z,d->!d.locked || d.keeps(n.id)) || !g.vox.sight(x,y+1.5f,z,foe.x,foe.chestY(),foe.z))continue;
            sites.add(new Site(x,y,z,(float)Math.hypot(dx,dz)+dy*.6f));
        }
        sites.sort(java.util.Comparator.comparingDouble(Site::score));
        for(var site:sites.stream().limit(2).toList())if(g.vox.navigation.route(n.x,n.y,n.z,site.x,site.y,site.z,d->!d.locked || d.keeps(n.id),Brain.canUseLadders(n),n.id,n.routeBook,g.time)!=null){var plan=plan(Kind.HIGH_GROUND,foe,site.x,site.z,12);plan.y=site.y;return plan;}
        return null;
    }
    int allies(Npc n, Actor foe) {
        int count = 0;
        for (Npc other : g.npcs) if (other != n && other.loaded && other.alive && Squads.allied(n,other) && other.combatant()
                && other.fightTarget == foe.id && n.distTo(other) < 12 && g.ai.canSee(n, other)) count++;
        return count;
    }

    private boolean incoming(Npc n) {
        for (var p : g.combat.projectiles) {
            if (p.done || p.owner == n || p.owner.team != 0 && p.owner.team == n.team) continue;
            float vx = p.vx, vy = p.vy, vz = p.vz, speed2 = vx * vx + vy * vy + vz * vz;
            if (speed2 < 1) continue;
            float t = ((n.x - p.x) * vx + (n.chestY() - p.y) * vy + (n.z - p.z) * vz) / speed2;
            if (t < 0 || t > 0.65f) continue;
            float dx = p.x + vx * t - n.x, dy = p.y + vy * t - n.chestY(), dz = p.z + vz * t - n.z;
            if (dx * dx + dy * dy + dz * dz < 4 && g.vox.sight(n.x, n.eyeY(), n.z, p.x, p.y, p.z)) return true;
        }
        return false;
    }

    Plan cover(Npc n, Actor foe) {
        Plan best = null; float score = Float.MAX_VALUE;
        for (int radius = 2; radius <= 7; radius++) for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8;
            float x = (float) Math.floor(n.x + Math.cos(angle) * radius) + 0.5f;
            float z = (float) Math.floor(n.z + Math.sin(angle) * radius) + 0.5f;
            if (n.stuck && Math.hypot(n.gx - x, n.gz - z) < 1.5) continue;
            if (!standable(x, z) || !covered(foe.x, foe.eyeY(), foe.z, x, n.eyeY(), z) || occupied(n, x, z)) continue;
            float value = (float) Math.hypot(x - n.x, z - n.z) + 0.1f * Math.abs((float) Math.hypot(x - foe.x, z - foe.z) - 9);
            if (value < score) { score = value; best = plan(Kind.COVER, foe, x, z, 3.5); }
        }
        return best;
    }

    private Plan plan(Kind kind, Actor foe, float x, float z, double duration) {
        Plan plan = new Plan(); plan.kind = kind; plan.target = foe.id; plan.x = x; plan.z = z;
        plan.sourceX = foe.x; plan.sourceZ = foe.z; plan.until = g.time + duration;
        return plan;
    }
    private boolean covered(float sx, float sy, float sz, float x, float eyeY, float z) {
        return !g.vox.sight(sx, sy, sz, x, eyeY, z) && !g.vox.sight(sx, sy, sz, x, eyeY - 0.6f, z);
    }
    private boolean occupied(Npc n, float x, float z) {
        for (Npc a : g.npcs) if (a != n && a.loaded && a.alive && (Math.hypot(a.x - x, a.z - z) < 1 || a.tactic != null && Math.hypot(a.tactic.x - x, a.tactic.z - z) < 1)) return true;
        return false;
    }
    private boolean standable(float x, float z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), y = rpg.world.Ground.cell(x, z);
        return bx > 0 && bz > 0 && bx < rpg.world.WorldMap.active().sizeX - 1 && bz < rpg.world.WorldMap.active().sizeZ - 1 && g.vox.solid(bx, y - 1, bz)
                && !g.vox.solid(bx, y, bz) && !g.vox.solid(bx, y + 1, bz);
    }
    private static boolean ranged(Actor a) { return a.main() != null && (a.main().family == ItemDef.Family.BOW || a.main().family == ItemDef.Family.CROSSBOW); }
}
