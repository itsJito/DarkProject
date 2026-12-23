package rpg.ai;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.item.ItemDef;
import rpg.world.Places;

/** Short movement commitments, chosen from visible threats, visible allies and actual incoming fire. */
final class CombatTactics {
    enum Kind { COVER, FLANK, ANCHOR, SUPPORT, HIGH_GROUND, POINT, MARKSMAN, CUTOFF, REAR, MEDIC, CALLER, GUARD, WITHDRAW, HOLD, LURK, BACK;
        /** Jobs that don't stop because he's ducked out of sight. */
        boolean blind() { return switch(this){case REAR,MEDIC,GUARD,WITHDRAW,HOLD,LURK,CUTOFF->true;default->false;}; }
    }
    static final class Plan {
        Kind kind;
        long target;
        double since;   // when the plan was made: a flanker waits for covering fire only so long
        float x, y=Places.FLOOR, z, sourceX, sourceZ;
        double until;
        Squads.Order order;
        long who;   // whoever's being patched up or stood in front of
    }
    /** How long a trained shooter fights from a piece of cover before the doctrine sends them to cover again (s). */
    static final double COVER_AGAIN = 6;
    private static final boolean TRACE = System.getenv("SHOOTOUT_TRACE") != null;
    private final Rpg g;
    private final Squads squads;
    /** Gun coming up, a tick: the brain lets it sink by half of this all the while. */
    static final float RAISE = 2 * Brain.AIM_EASE / 60;
    CombatTactics(Rpg g) { this.g = g; squads=new Squads(g); }

    boolean move(Npc n, Actor foe, boolean visible) {
        Plan plan = n.tactic;
        if (n.aiding != 0 && (plan == null || plan.kind != Kind.MEDIC)) handsOff(n);
        if (plan != null && plan.order != null && plan.target != foe.id && (plan.kind == Kind.MEDIC || plan.kind == Kind.GUARD || plan.kind == Kind.WITHDRAW || plan.kind == Kind.HOLD)) plan.target = foe.id;   // same mess, different face
        if (plan != null && (plan.target != foe.id || g.time >= plan.until || n.stuck || !g.vox.navigation.validPoint(plan.x,plan.y,plan.z,d->!d.locked || d.keeps(n.id)))) { settle(n, plan); n.tactic = plan = null; }
        if (plan != null) {
            // A moving attacker can expose cover. Reconsider only when actually seen.
            if (plan.kind == Kind.COVER && visible && !covered(foe.x, foe.eyeY(), foe.z, plan.x, n.eyeY(), plan.z)) { settle(n, plan); n.tactic = plan = null; }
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
                        // anybody else needs a round past their ear, or in them, and then it's down to the cover lever.
                        // doesn't matter which bastard fired it
                        || ((n.watch() || n.soldier) && g.city.policeArms.firedRecently(foe) || g.city.firearms.shotNear(n) || g.time - n.cs.lastHurt < 4)
                            && !covered(foe.x, foe.eyeY(), foe.z, n.x, n.eyeY(), n.z) && g.time - n.coverAt > COVER_AGAIN);
            boolean shooter = dark.item.CityItems.firearm(n.main());
            // (dark.law.Military) the firing line: half of them keep shooting while the other half gets behind something. all
            // thirty-five diving for cover at once meant nobody fired a fucking shot
            boolean line = n.soldier && shooter && g.city.military.station(n, foe) != null;
            if (line && (n.id & 1) == 0 && n.cs.reload <= 0.4f && n.hp >= n.maxHp() * 0.65f) return false;
            // the jobs that come before looking after yourself, and the ones for whoever's in a state to do them
            if (shooter && !line && allies > 0) { plan = post(n, foe, squads.order(n, foe), n.stamina > 25 && n.hp >= n.maxHp() * 0.65f && n.cs.reload <= 0.4f); if (plan == null && n.tactic != null) plan = n.tactic; }
            // a fit, loaded gunman with a squad goes where the squad sends them: round the side, or holding and firing
            // so the others can; only the rest dive for the nearest cover
            if (plan == null && shooter && !line && allies > 0 && n.stamina > 25 && n.hp >= n.maxHp() * 0.65f && n.cs.reload <= 0.4f) {
                var order = squads.order(n, foe);
                if (order != null && order.post() == SquadPlan.Post.FLANKER) {
                    if (standable(order.x(), order.z()) && !occupied(n, order.x(), order.z())) plan = plan(Kind.FLANK, foe, order.x(), order.z(), Math.max(0.2, order.until() - g.time));
                }
                else if (order != null && order.post() == SquadPlan.Post.SUPPRESSOR && visible && dark.combat.FightStyle.roll(g, n, dark.combat.FightStyle.of(g, n).suppress(), 11)) { n.lastOutcome = "laying down covering fire"; g.ai.fightTalk().covering(n); if (!gunfight) return false; }
            }
            // the cover lever: under fire, some get behind something and some stand and trade (reloading or badly hurt, everyone ducks)
            boolean ducks = n.cs.reload > 0.4f || n.hp < n.maxHp() * 0.65f || dark.combat.FightStyle.roll(g, n, dark.combat.FightStyle.of(g, n).cover(), 3);
            if (plan == null && (gunfight && ducks || !shooter && fire && (allies == 0 || n.hp < n.maxHp() * 0.65f || n.cs.reload > 0))) { plan = cover(n, foe); if (plan == null) n.coverAt = g.time; }
            if(plan==null && !line && Squads.ranged(n))plan=highGround(n,foe);
            if (plan == null && !line && allies > 0 && n.stamina > 25) {
                var order=squads.order(n,foe);
                if(order!=null && order.post()!=null && standable(order.x(),order.z()) && !occupied(n,order.x(),order.z())) {
                    Kind kind=switch(order.post()){case ANCHOR->Kind.ANCHOR;case FLANKER->Kind.FLANK;case POINT,CUTOFF->shooter?null:Kind.FLANK;default->Kind.SUPPORT;};
                    if(kind!=null)plan=plan(kind,foe,order.x(),order.z(),Math.max(0.2,order.until()-g.time));
                }
            }
            if (TRACE && shooter) System.out.printf("      [tactic %.1f] %s (%s) foe firing %s, near miss %s, gunfight %s, ducks %s, spot %s -> %s%n", g.time, n.name, dark.combat.FightStyle.of(g, n).kind(), g.city.policeArms.firedRecently(foe), g.city.firearms.shotNear(n), gunfight, ducks, cover(n, foe) != null, plan == null ? "none" : plan.kind);
            if (plan != null) { n.tactic = plan; String shout = (switch(plan.kind){case HIGH_GROUND->"Taking the high ground!";case COVER->"Taking cover!";case ANCHOR->"Holding the front!";case SUPPORT->"Covering from behind!";case FLANK->"Going around!";case POINT->"Moving up!";case CUTOFF->"I'm getting behind him!";case MEDIC->"Hang on, I'm coming to you!";case REAR->"I got our backs!";case WITHDRAW->"I'm moving! Keep them off me!";default->null;}); if (shout != null) n.say(shout, g.time + 2); }
        }
        if (plan == null) return false;
        n.wantYaw = (float) Math.atan2(-(plan.sourceX - n.x), -(plan.sourceZ - n.z));
        g.combat.setBlock(n, false);
        n.cs.draw = 0;
        if (plan.order != null) { Boolean did = working(n, foe, plan, visible); if (did != null) return did; }
        boolean arrived = Math.hypot(n.x - plan.x, n.z - plan.z) < (plan.kind==Kind.HIGH_GROUND?.4f:.85f) && Math.abs(n.y-plan.y)<.8;
        if (arrived && plan.kind == Kind.FLANK) { n.tactic = null; n.nextTactic = g.time + 2.5; g.ai.fightTalk().flanked(n); return false; }
        if(arrived && plan.kind==Kind.HIGH_GROUND){
            n.routeBook.success(g.vox,g.time,plan.x,n.y,plan.z);
            if(!visible){g.ai.desire(n,AiSystem.A_HOLD);n.lastOutcome="looking for the target from high ground";return true;}
            return false;
        }
        // a gun holding the line or covering: in place with the foe in view, it shoots - holding still and idle was
        // how half a squad stood through a gunfight without firing once
        if (arrived && (plan.kind == Kind.ANCHOR || plan.kind == Kind.SUPPORT) && visible && dark.item.CityItems.firearm(n.main())) {
            n.lastOutcome = plan.kind == Kind.ANCHOR ? "holding the line and firing" : "laying down covering fire";
            if (plan.kind == Kind.SUPPORT) g.ai.fightTalk().covering(n);
            return false;
        }
        if (arrived && plan.kind==Kind.SUPPORT && Squads.ranged(n)) { n.lastOutcome = "laying down covering fire"; g.ai.fightTalk().covering(n); return false; }
        // bounding overwatch: a gun on the flank doesn't break cover till somebody's putting rounds on the target for it.
        // with nobody firing it calls for cover and holds, a couple of seconds at most, then goes anyway
        if (!arrived && plan.kind == Kind.FLANK && dark.item.CityItems.firearm(n.main()) && g.time - plan.since < 2.5 && !coveringFire(n, foe)) {
            // two of them can stand there waiting on each other till they're both dead. if you can see him, you're the covering fire
            // a second or so of that and then it's off round the side, or nobody ever flanks a goddamn thing
            if (visible && n.cs.reload <= 0) {
                if (g.time - plan.since < 1.3) { plan.until = Math.max(plan.until, g.time + 3); return false; }
            } else {
            if (n.lastOutcome == null || !n.lastOutcome.startsWith("waiting for covering fire")) g.ai.say(n, "Cover me!");
            g.ai.desire(n, AiSystem.A_HOLD);
            n.lastOutcome = "waiting for covering fire";
            return true;
            }
        }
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
            // nobody strolls across a street that's being shot down
            if ((plan.kind == Kind.COVER || plan.kind == Kind.FLANK) && Math.hypot(n.x - plan.x, n.z - plan.z) > 2) g.ai.desire(n, AiSystem.A_RUN);
            n.lastOutcome = switch(plan.kind){case HIGH_GROUND->"climbing to a clear firing position";case COVER->"moving into cover from incoming fire";case FLANK->"flanking with visible allies";case ANCHOR->"taking the front of the formation";case SUPPORT->"moving behind the front line";default->"getting into place";};
        }
        return true;
    }

    // ------------------------------------------------------------------ the ten jobs
    /** What this one's order has them do now, or null: fight as usual. fit: whole enough and loaded enough to go running about. */
    private Plan post(Npc n, Actor foe, Squads.Order o, boolean fit) {
        if (o == null) return null;
        note(n, o);
        var play = o.crew().play;
        if (play == SquadPlan.Play.AMBUSH && squads.waiting(o.crew(), foe)) {
            Plan hide = covered(foe.x, foe.eyeY(), foe.z, n.x, n.eyeY(), n.z) ? null : cover(n, foe);
            boolean near = hide != null && Math.hypot(hide.x - n.x, hide.z - n.z) < 6;
            return job(Kind.LURK, foe, near ? hide.x : n.x, near ? hide.z : n.z, o);
        }
        // shoot first, from right where he's been crouching. running about's for once they know
        if (o.crew().sprungAt >= 0 && g.time - o.crew().sprungAt < OPEN_UP && Squads.gunner(n)) {
            float[] at = {n.x, n.z};
            if (!g.vox.sight(n.x, n.eyeY(), n.z, foe.x, foe.chestY(), foe.z)) for (int i = 0; i < 16; i++) {
                double a = i % 8 * Math.PI / 4; float r = i < 8 ? .9f : 1.7f; float[] q = squads.footing(n.x + (float) Math.cos(a) * r, n.z + (float) Math.sin(a) * r);
                if (q != null && g.vox.sight(q[0], n.eyeY(), q[1], foe.x, foe.chestY(), foe.z)) { at = q; break; }
            }
            Plan p = job(Kind.HOLD, foe, at[0], at[1], o); p.until = o.crew().sprungAt + OPEN_UP; return p;
        }
        if (o.post() == null) return away(n, foe, o);
        if (o.post() == SquadPlan.Post.GUARDIAN) { Plan p = job(Kind.GUARD, foe, o.x(), o.z(), o); p.who = o.crew().principal; return p; }
        if (o.post() == SquadPlan.Post.MEDIC) {
            Npc hurt = squads.patient(n);
            if (hurt == null) return null;
            Plan p = job(Kind.MEDIC, foe, hurt.x, hurt.z, o); p.who = hurt.id; return p;
        }
        if (play == SquadPlan.Play.HOLDOUT) return job(Kind.HOLD, foe, o.x(), o.z(), o);
        // he's leaving, so they're leaving: back a bit, turn round, shoot. nobody's left holding a street he isn't in
        if (play == SquadPlan.Play.PROTECT && g.actor(o.crew().principal) instanceof Npc boss && boss.alive && boss != n && n.distTo(boss) > 7) {
            float dx = foe.x - boss.x, dz = foe.z - boss.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)); dx /= l; dz /= l;
            float out = Math.min(4, l * .4f), side = (n.id % 2 == 0 ? 1 : -1) * (o.post() == SquadPlan.Post.ANCHOR ? 1.6f : 3);
            float[] at = squads.footing(boss.x + dx * out - dz * side, boss.z + dz * out + dx * side);
            if (at != null && !occupied(n, at[0], at[1])) return job(Kind.BACK, foe, at[0], at[1], o);
        }
        if (!fit) return null;
        Kind kind = switch (o.post()) { case POINT -> Kind.POINT; case MARKSMAN -> Kind.MARKSMAN; case CUTOFF -> Kind.CUTOFF; case REARGUARD -> Kind.REAR; case CALLER -> Kind.CALLER; default -> null; };
        if (kind == null) return null;
        float[] at = squads.footing(o.x(), o.z());
        return at == null || occupied(n, at[0], at[1]) ? null : job(kind, foe, at[0], at[1], o);
    }
    private Plan job(Kind kind, Actor foe, float x, float z, Squads.Order o) { Plan p = plan(kind, foe, x, z, Math.max(1.5, o.until() - g.time)); p.order = o; return p; }
    private void note(Npc n, Squads.Order o) { n.squadPost = o.post(); n.squadPlay = o.crew().play; n.squadAt = g.time; }
    /** The boss leaves. Away from the gun, behind something if there's anything. */
    private Plan away(Npc n, Actor foe, Squads.Order o) {
        float ax = n.x - foe.x, az = n.z - foe.z; double base = Math.atan2(az, ax);
        Plan best = null; double top = -1e9;
        if (n.distTo(foe) > 26 && covered(foe.x, foe.eyeY(), foe.z, n.x, n.eyeY(), n.z)) return job(Kind.WITHDRAW, foe, n.x, n.z, o);
        for (int r = 6; r <= 15; r += 3) for (int i = -3; i <= 3; i++) {
            double a = base + i * .4; float[] at = squads.footing(n.x + (float) Math.cos(a) * r, n.z + (float) Math.sin(a) * r);
            // never past the bloody gun to get to a nicer wall
            if (at == null || occupied(n, at[0], at[1]) || Math.hypot(at[0] - foe.x, at[1] - foe.z) < n.distTo(foe) + r * .4) continue;
            double score = Math.hypot(at[0] - foe.x, at[1] - foe.z) + (covered(foe.x, foe.eyeY(), foe.z, at[0], n.eyeY(), at[1]) ? 9 : 0) - Math.abs(i) * .5;
            if (score > top) { top = score; best = job(Kind.WITHDRAW, foe, at[0], at[1], o); }
        }
        return best;
    }
    /** He's lost sight of them. So what? He keeps leaving. He doesn't go looking, and he doesn't go for a bloody stroll. */
    boolean leave(Npc n) {
        switch (n.goal) { case FIGHT, SEARCH, WANDER, IDLE, PATROL, CITY, RETURN, INVESTIGATE, HOME -> { } default -> { return false; } }
        if (g.city == null || n.riding != 0 || g.law.inCustody(n)) return false;
        Squads.Crew crew = squads.detail(n);
        if (crew == null) return stick(n);
        Actor foe = squads.trouble(crew, n), at = g.actor(n.fightTarget);
        if (foe == null) return false;   // that's the lot of them
        if (at != null && at.alive && g.ai.canSee(n, at) || g.ai.canSee(n, foe)) return false;   // he can see one: that's a gunfight, and he's got a gun
        g.combat.setBlock(n, false); n.cs.draw = 0;
        Plan p = n.tactic;
        if (p == null || p.kind != Kind.WITHDRAW || p.order == null || g.time >= p.until || n.stuck) {
            settleOld(n); p = away(n, foe, new Squads.Order(null, 0, n.x, n.z, crew)); n.tactic = p;
        }
        if (p != null && Boolean.TRUE.equals(working(n, foe, p, false))) return true;
        g.ai.desire(n, AiSystem.A_HOLD); n.legs = null; n.hasGoalPos = false; n.sneaking = true;
        n.wantYaw = (float) Math.atan2(-(foe.x - n.x), -(foe.z - n.z)); n.lastOutcome = "keeping their head down";
        return true;
    }
    /** Same for his men. One corner between them and the shooting and they were off home to do the bloody dishes. */
    private boolean stick(Npc n) {
        Squads.Crew crew = squads.of(n);
        if (crew == null || crew.play != SquadPlan.Play.PROTECT || g.time - crew.until >= 6) return false;
        Squads.Order o = crew.orders.get(n.id);
        if (o == null || o.post() == null || o.post() == SquadPlan.Post.MEDIC || !Squads.gunner(n)) return false;
        if (!(g.actor(crew.principal) instanceof Npc boss) || boss == n || !boss.alive || g.city.recovery.isDowned(boss)) return false;
        Actor foe = squads.trouble(crew, boss), at = g.actor(n.fightTarget);
        if (foe == null || at != null && at.alive && g.ai.canSee(n, at) || g.ai.canSee(n, foe)) return false;
        g.combat.setBlock(n, false); n.cs.draw = 0;
        Plan p = n.tactic;
        if (p == null || p.order == null || p.order.crew() != crew || p.kind != Kind.GUARD && p.kind != Kind.BACK || g.time >= p.until || n.stuck) {
            settleOld(n); p = post(n, foe, o, false);
            if (p != null && p.kind != Kind.GUARD && p.kind != Kind.BACK) p = null;
            n.tactic = p;
        }
        if (p != null && Boolean.TRUE.equals(working(n, foe, p, false))) return true;
        note(n, o);
        g.ai.desire(n, AiSystem.A_HOLD); n.legs = null; n.hasGoalPos = false;
        n.wantYaw = (float) Math.atan2(-(foe.x - n.x), -(foe.z - n.z)); n.lastOutcome = "staying with the boss";
        return true;
    }
    private void settleOld(Npc n) { if (n.tactic != null) { settle(n, n.tactic); n.tactic = null; } }
    /** Nobody runs off and leaves his own bodyguards behind. Unless there aren't any left. */
    private boolean guarded(Npc boss, Squads.Crew crew) {
        boolean any = false, close = false, lagging = false;
        for (var e : crew.orders.entrySet()) if (e.getValue().post() == SquadPlan.Post.GUARDIAN && g.actor(e.getKey()) instanceof Npc m && m.alive && !g.city.recovery.isDowned(m)) {
            float d = m.distTo(boss);
            if (d > 18) continue;   // he's not getting here. don't die waiting for him
            any = true; if (d < 3) close = true; if (d > 3.6f) lagging = true;
        }
        return !any || close && !lagging;
    }
    private Boolean drop(Npc n) { n.tactic = null; handsOff(n); return false; }
    static final double OPEN_UP = 2.6;
    static void handsOff(Npc n) { if (n.aiding != 0) { if (n.tending == n.aiding) n.tending = 0; n.aiding = 0; } }
    Squads squads() { return squads; }
    /** Got his hands full, or keeping quiet: not a shot out of him. */
    boolean quiet(Npc n) { return n.tactic != null && (n.tactic.kind == Kind.LURK || n.tactic.kind == Kind.MEDIC || n.tactic.kind == Kind.REAR); }

    /** One tick of a job. True: that's all he's doing. False: he's where he should be, let him shoot. */
    private Boolean working(Npc n, Actor foe, Plan p, boolean visible) {
        Squads.Order o = p.order, now = squads.held(n);
        note(n, o);
        if (p.kind.blind() && now != null && now.crew() == o.crew() && now.post() == o.post()) p.until = Math.max(p.until, g.time + 1.2);
        if (p.kind == Kind.HOLD && g.time - p.since < 40) o.crew().keep = g.time + 1;
        if (visible) { p.sourceX = foe.x; p.sourceZ = foe.z; }
        float near = .85f; Actor who = p.who == 0 ? null : g.actor(p.who);
        switch (p.kind) {
            case GUARD -> {
                if (who == null || !who.alive) return drop(n);
                Actor gun = squads.nearest(o.crew(), who, foe);   // whoever's closest to the boss, not whoever he fancies
                float[] at = Squads.shield(who, gun, o.side());
                if (gun != foe && g.ai.canSee(n, gun)) { p.sourceX = gun.x; p.sourceZ = gun.z; }
                if (!standable(at[0], at[1])) at = squads.footing(at[0], at[1]);
                if (at != null) { p.x = at[0]; p.z = at[1]; }
                near = .55f;
            }
            case MEDIC -> {
                if (!(who instanceof Npc hurt) || !g.city.recovery.revivable(hurt) || visible && n.distTo(foe) < 6) return drop(n);
                p.x = hurt.x; p.z = hurt.z; near = .95f;
                n.aiding = hurt.id; n.aidingAt = g.time;
            }
            case LURK -> { if (!squads.waiting(o.crew(), foe)) return drop(n); near = .5f; }
            default -> { }
        }
        double off = Math.hypot(n.x - p.x, n.z - p.z);
        if (off > near && !(n.workedAt == p.since && off < near + .5)) {
            if (p.kind != Kind.GUARD && g.time - p.since > 9 || n.stuck) return drop(n);
            // nothing between him and the boss's side: he just goes. planning a route to a man who's moving is how you end up behind him
            if (p.kind == Kind.GUARD && off > .9 && off < 14 && foe != null && Math.abs(foe.y - n.y) < .6f && Waypoints.clear(g.vox, n.x, n.z, p.x, p.z)) { n.legs = null; g.ai.combatGoal(n, p.x, p.z); }
            else g.ai.brain.goTo(n, p.x, n.y, p.z, p.kind != Kind.LURK && off > (p.kind == Kind.GUARD ? .9 : 1.6) && (p.kind != Kind.WITHDRAW || guarded(n, o.crew())), near * .7f);
            // backwards or sideways, but the eyes stay on it
            if (p.kind == Kind.GUARD || off < 3) n.wantYaw = (float) Math.atan2(-(p.sourceX - n.x), -(p.sourceZ - n.z));
            n.lastOutcome = switch (p.kind) { case POINT -> "point: first one forward"; case MARKSMAN -> "marksman: finding a long line"; case CUTOFF -> "cutoff: getting in behind"; case REAR -> "rearguard: dropping back";
                case MEDIC -> "medic: getting to them"; case CALLER -> "caller: stepping back to see it all"; case GUARD -> "guardian: keeping in front of the boss"; case WITHDRAW -> "getting out while the others shoot"; case HOLD -> "holdout: getting to the door"; case BACK -> "falling back with the boss"; default -> "ambush: getting out of sight"; };
            return true;
        }
        n.workedAt = p.since;
        // already up and pointed when it happens
        if ((!visible || p.kind == Kind.LURK) && (p.kind == Kind.HOLD || p.kind == Kind.CUTOFF || p.kind == Kind.LURK) && Squads.gunner(n) && !n.sheathed && n.cs.reload <= 0) n.cs.aim = Math.min(1, n.cs.aim + RAISE);
        g.ai.desire(n, AiSystem.A_HOLD);
        switch (p.kind) {
            case MEDIC -> {
                Npc hurt = (Npc) who;
                n.wantYaw = (float) Math.atan2(-(hurt.x - n.x), -(hurt.z - n.z));
                if (n.tending != hurt.id) { String known = g.city.knownName(n, hurt.id); g.ai.say(n, known == null ? "Stay with me! Keep your eyes open!" : "Stay with me, " + known.split(" ")[0] + "! Look at me!"); }
                n.tending = hurt.id; n.tendStyle = Actor.TEND_PRESS; n.tendX = hurt.x; n.tendY = hurt.y + .24f; n.tendZ = hurt.z;
                g.city.recovery.press(hurt);
                n.lastOutcome = "medic: hands on the wound";
                return true;
            }
            case REAR -> {
                if (visible && n.distTo(foe) < 9) return drop(n);
                n.wantYaw = (float) Math.atan2(p.sourceX - n.x, p.sourceZ - n.z) + .85f * (float) Math.sin((g.time - p.since) * .9);
                n.lastOutcome = "rearguard: watching the way they came";
                return true;
            }
            case CALLER -> { if (visible) share(n, foe, o.crew()); n.lastOutcome = "caller: calling it"; return false; }
            case MARKSMAN -> {
                n.sneaking = true; n.shotsHere = 0; n.lastOutcome = "marksman: on a knee, taking their time";
                return visible && g.time - n.gunShotAt < .55 ? true : false;
            }
            case CUTOFF -> { n.sneaking = true; n.shotsHere = 0; n.lastOutcome = "cutoff: nobody's leaving this way"; return !visible; }
            case POINT -> { n.lastOutcome = "point: up front and firing"; return false; }
            case BACK -> { n.lastOutcome = "falling back: covering the boss"; return false; }
            case HOLD -> {
                if (o.crew().play != SquadPlan.Play.HOLDOUT && g.time - o.crew().sprungAt > OPEN_UP) return drop(n);   // surprise is over, off you go
                n.shotsHere = 0; n.lastOutcome = "holdout: covering a way in";
                if (visible) return false;
                float[] door = squads.watching(n, o, foe);
                if (door != null) n.wantYaw = (float) Math.atan2(-(door[0] - n.x), -(door[1] - n.z)) + .12f * (float) Math.sin(g.time * .8 + n.id);
                return true;
            }
            case GUARD -> { n.lastOutcome = "guardian: stood in front of the boss"; n.shotsHere = 0; return !visible; }
            case WITHDRAW -> { n.sneaking = true; n.lastOutcome = "keeping their head down"; if (g.time - p.since > 2.5) n.tactic = null; return !visible; }
            default -> { n.sneaking = true; n.lastOutcome = "ambush: waiting for them to walk into it"; return true; }
        }
    }
    /** Told, not known: where he was a second ago, and only as far as a voice or a radio goes. */
    private void share(Npc n, Actor foe, Squads.Crew crew) {
        if (g.time - crew.sharedAt < 4 || foe == g.player && g.notarget()) return;
        crew.sharedAt = g.time;
        for (long id : crew.orders.keySet()) {
            if (id == n.id || !(g.actor(id) instanceof Npc m) || !m.alive || n.distTo(m) > (n.watch() ? 40 : 22) || g.ai.canSee(m, foe)) continue;
            Stealth.Aware w = m.aware.computeIfAbsent(foe.id, k -> new Stealth.Aware());
            if (w.seenAt < g.time - 1.3) { w.x = foe.x; w.z = foe.z; w.y = foe.y; w.seenAt = g.time - 1.3; }
            if (m.hunt != null && m.hunt.target == foe.id) m.hunt.clue(foe.x, foe.z, foe.vx, foe.vz, g.time - 1);
        }
        if (g.time - n.gunShotAt > .5 && n.cs.reload <= 0) n.sign(Actor.SIGN_POINT, g.time);
        float dx = foe.x - n.x, dz = foe.z - n.z, l = Math.max(.1f, (float) Math.hypot(dx, dz));
        float in = -(foe.vx * dx + foe.vz * dz) / l, right = (foe.vx * -dz + foe.vz * dx) / l;
        g.ai.fightTalk().spotted(n, in > 1.2f ? "He's coming at us!" : in < -1.2f ? "He's pulling back!" : right > 1.2f ? "He's moving right!" : right < -1.2f ? "He's moving left!" : foe.cs.reload > .4f ? "He's reloading! Go, go!" : "He's not moving! Straight ahead!");
    }

    /** Nobody can see him just now. For some of them that changes nothing. */
    boolean lost(Npc n, Actor foe, Hunt h) {
        if (foe == null || g.city == null) return false;
        Plan p = n.tactic;
        if (n.aiding != 0 && (p == null || p.kind != Kind.MEDIC)) handsOff(n);
        if (p != null && p.order != null && p.kind.blind() && p.target == foe.id && g.time < p.until) {
            g.combat.setBlock(n, false); n.cs.draw = 0;
            n.wantYaw = (float) Math.atan2(-(p.sourceX - n.x), -(p.sourceZ - n.z));
            if (Boolean.TRUE.equals(working(n, foe, p, false))) return true;
        }
        Squads.Order o = squads.held(n);
        if (o == null && h != null) o = squads.join(n, foe);
        if (o != null && o.crew().play != SquadPlan.Play.MANHUNT && Squads.gunner(n)) {
            var post = o.post();
            if (o.crew().play == SquadPlan.Play.HOLDOUT || post == null || post == SquadPlan.Post.GUARDIAN || post == SquadPlan.Post.MEDIC) {
                Plan next = post(n, foe, o, true);
                if (next != null) { n.tactic = next; if (Boolean.TRUE.equals(working(n, foe, next, false))) return true; }
            }
            if (post == SquadPlan.Post.SUPPRESSOR && pin(n, foe)) return true;
        }
        if (h == null || !h.reachedLkp || n.duty != null) return false;
        Squads.Order lane = squads.sweep(n, h);
        if (lane == null) return false;
        note(n, lane);
        var crew = lane.crew();
        boolean nowhere = !Float.isFinite(lane.x()); double off = nowhere ? 0 : Math.hypot(n.x - lane.x(), n.z - lane.z());
        if (off > 1.1 && !crew.there.contains(n.id)) {
            boolean there = g.ai.brain.goTo(n, lane.x(), n.y, lane.z(), off > 9, .8f);
            n.lastOutcome = "manhunt: walking the line";
            if (!there && !n.stuck) return true;
        }
        if (crew.there.add(n.id)) h.checked++;
        g.ai.desire(n, AiSystem.A_HOLD);
        float ahead = (float) Math.atan2(-crew.dx, -crew.dz) + (lane.post() == SquadPlan.Post.REARGUARD ? (float) Math.PI : lane.post() == SquadPlan.Post.FLANKER ? -.5f * lane.side() : 0);
        n.wantYaw = ahead + .6f * (float) Math.sin((g.time - crew.legAt) * 1.6 + n.id % 3);
        n.lastOutcome = "manhunt: checking their stretch";
        return true;
    }
    /** Rounds on the last place he was, so he stays there. The police don't: they shoot at what they can see. */
    private boolean pin(Npc n, Actor foe) {
        Stealth.Aware w = n.aware.get(foe.id);
        if (n.watch() || w == null || g.time - w.seenAt > 5 || g.time - w.seenAt < .3 || n.cs.reload > 0 || !g.combat.armsReady(n) || n.reacting) return false;
        float dx = w.x - n.x, dz = w.z - n.z, l = (float) Math.hypot(dx, dz), y = (Float.isFinite(w.y) ? w.y : n.y) + 1.1f;
        if (l < 6 || l > 34 || !g.vox.sight(n.x, n.eyeY(), n.z, n.x + dx * (1 - 2 / l), n.eyeY() + (y - n.eyeY()) * (1 - 2 / l), n.z + dz * (1 - 2 / l))) return false;
        for (Actor a : g.actors()) {
            if (a == n || a == foe || !a.alive || a instanceof Npc o && !o.loaded) continue;
            float t = ((a.x - n.x) * dx + (a.z - n.z) * dz) / (l * l);
            if (t < 0 || t > 1.5f || Math.hypot(a.x - n.x - dx * t, a.z - n.z - dz * t) > .9f + t * .6f) continue;
            if (!(a instanceof Npc o) || !g.city.firearms.armedThreat(n, o)) return false;
        }
        n.wantYaw = (float) Math.atan2(-dx, -dz);
        g.ai.desire(n, AiSystem.A_HOLD);
        n.cs.aim = Math.min(1, n.cs.aim + RAISE);
        n.coveringAt = g.time; n.lastOutcome = "laying down covering fire where they went";
        if (n.cs.aim >= .85f && Math.abs(Actor.wrap(n.wantYaw - n.yaw)) < .12f && g.time - n.gunShotAt > .45 + (n.id % 4) * .12) {
            long seed = n.id * 31 + g.combat.shots;
            float ey = ((seed * 2654435761L >>> 16) % 1000 / 1000f - .5f) * .07f;
            if (g.combat.shootCrossbow(n, n.wantYaw + ey, (float) Math.atan2(y - n.eyeY(), l))) g.ai.fightTalk().covering(n);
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
    /** Whether a squadmate in sight is shooting at this foe right now: the cover a flanker moves under. */
    boolean coveringFire(Npc n, Actor foe) {
        for (Npc other : g.npcs) if (other != n && other.alive && other.loaded && Squads.allied(n, other) && squads.sameFight(other, foe)
                && n.distTo(other) < 16 && g.time - other.gunShotAt < 1.6) return true;
        return false;
    }
    int allies(Npc n, Actor foe) {
        int count = 0;
        for (Npc other : g.npcs) if (other != n && other.loaded && other.alive && Squads.allied(n,other) && other.combatant()
                && squads.sameFight(other, foe) && n.distTo(other) < (n.watch() ? 30 : 14) && Squads.inTouch(g, n, other)) count++;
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

    /**
     * A run for cover that didn't get there still counts as having tried: they stand and shoot for a while now. Without
     * this the police ran for a wall till they were all dead and never fired a goddamn shot.
     */
    private void settle(Npc n, Plan plan) { if (plan.kind == Kind.COVER) n.coverAt = g.time; }

    Plan cover(Npc n, Actor foe) {
        Plan best = null; float score = Float.MAX_VALUE;
        for (int radius = 2; radius <= 11 && (radius <= 7 || best == null); radius++) for (int i = 0; i < 16; i++) {   // nothing close: run for it, beats standing there
            double angle = i * Math.PI / 8;
            float x = (float) Math.floor(n.x + Math.cos(angle) * radius) + 0.5f;
            float z = (float) Math.floor(n.z + Math.sin(angle) * radius) + 0.5f;
            if (n.stuck && Math.hypot(n.gx - x, n.gz - z) < 1.5) continue;
            if (!standable(x, z) || !covered(foe.x, foe.eyeY(), foe.z, x, n.eyeY(), z) || occupied(n, x, z) || squads.leaves(n, x, z)) continue;
            float value = (float) Math.hypot(x - n.x, z - n.z) + 0.1f * Math.abs((float) Math.hypot(x - foe.x, z - foe.z) - 9);
            if (value < score) { score = value; best = plan(Kind.COVER, foe, x, z, 3.5); }
        }
        return best;
    }

    private Plan plan(Kind kind, Actor foe, float x, float z, double duration) {
        Plan plan = new Plan(); plan.kind = kind; plan.target = foe.id; plan.x = x; plan.z = z;
        plan.sourceX = foe.x; plan.sourceZ = foe.z; plan.until = g.time + duration; plan.since = g.time;
        return plan;
    }
    private boolean covered(float sx, float sy, float sz, float x, float eyeY, float z) {
        return !g.vox.sight(sx, sy, sz, x, eyeY, z) && !g.vox.sight(sx, sy, sz, x, eyeY - 0.6f, z);
    }
    private boolean occupied(Npc n, float x, float z) {
        // shoulder room: two bodies hugging one corner sat inside each other, and a stumble threw one into the other
        for (Npc a : g.npcs) if (a != n && a.loaded && a.alive && (Math.hypot(a.x - x, a.z - z) < 1.4 || a.tactic != null && Math.hypot(a.tactic.x - x, a.tactic.z - z) < 1.4)) return true;
        return false;
    }
    private boolean standable(float x, float z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), y = rpg.world.Ground.cell(x, z);
        return bx > 0 && bz > 0 && bx < rpg.world.WorldMap.active().sizeX - 1 && bz < rpg.world.WorldMap.active().sizeZ - 1 && g.vox.solid(bx, y - 1, bz)
                && !g.vox.solid(bx, y, bz) && !g.vox.solid(bx, y + 1, bz);
    }
    private static boolean ranged(Actor a) { return a.main() != null && (a.main().family == ItemDef.Family.BOW || a.main().family == ItemDef.Family.CROSSBOW); }
}
