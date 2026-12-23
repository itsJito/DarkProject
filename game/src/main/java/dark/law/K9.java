package dark.law;

import dark.City;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.animal.Animal;
import rpg.animal.Species;

/**
 * Police K9 units (gamefixes 0.0.1.1): a handler and a working dog, sent where a foot pursuit has escalated, or where
 * sight of the suspect has been lost and they have gone to ground.
 *
 * <p>The dog works by scent, not sight. Everyone leaves a trail as they go (a point a second, the last quarter hour, fading
 * with age; water carries little of it), and the dog casts about the last place the suspect was known to be until it
 * strikes the trail, then runs it - down streets and alleys, through planting and into buildings, swimming where the
 * trail crosses water - to wherever it ends: under a dock, in a bush, behind a door. A change of clothes or a crowd does
 * not hide anyone from a nose. With the trail lost it searches the area in widening casts. Found, the dog gives tongue
 * and the officers hear it: a search gone cold becomes a pursuit again from there. Then it goes in, faster than anyone
 * can run: it takes the suspect down and holds on, its bite hurting and pinning them (they barely move) until the handler
 * or another officer is there to take them. They can fight it - strike it, kick it off - and hurt it; a dog hurt badly
 * goes back to its handler.
 */
public final class K9 {
    private final Rpg g;
    private final City city;
    public final List<Team> teams = new ArrayList<>();
    /** Scent trails by person: the player's always; a resident's while a team works them. */
    final java.util.Map<Long, ArrayDeque<Scent>> trails = new java.util.HashMap<>();
    public long deployed, found, takedowns, bites, kickedOff, injured;
    private double nextLook, nextScent;
    /** A trail point every second, kept for 15 minutes; a point younger than SCENT_FRESH is strong. */
    static final float SCENT_EVERY = 1f, SCENT_KEEP = 900, SCENT_FRESH = 300;
    /** How close (m) the dog must come to the end of a trail to wind the person themselves; and its bite's reach. */
    static final float WIND = 7, GRIP = 1.2f;
    /** A dog hurt below this share of its health is withdrawn. */
    static final float WITHDRAW = 0.4f;

    public K9(Rpg g, City city) { this.g = g; this.city = city; }

    public enum Phase { DEPLOY, CAST, TRACK, ALERT, CHASE, HOLD, KNOCKED, RECALL }

    public static final class Team {
        public final Animal dog;
        public final long handler, target;
        public final long incident;
        public Phase phase = Phase.DEPLOY;
        public double since;
        /** Where the trail is being followed from (index into the target's trail), and the search's centre and cast. */
        int trailAt = -1;
        float castX, castZ, castR = 6; int cast;
        double alertedAt = -1, holdSince, nextBite, knockedUntil;
        Duty handlerDuty;
        Team(Animal dog, long handler, long target, long incident, float x, float z) { this.dog = dog; this.handler = handler; this.target = target; this.incident = incident; castX = x; castZ = z; }
    }
    record Scent(float x, float y, float z, double at, boolean water) {}

    // ------------------------------------------------------------------ queries
    public Team teamOf(Animal a) { for (Team t : teams) if (t.dog == a) return t; return null; }
    /** Whether a dog has hold of someone (they are pinned, and may fight it). */
    public boolean holding(Animal a, Actor who) { Team t = teamOf(a); return t != null && t.phase == Phase.HOLD && t.target == who.id; }
    /** The dog with hold of someone, if any. */
    public Animal on(Actor who) { for (Team t : teams) if (t.phase == Phase.HOLD && t.target == who.id) return t.dog; return null; }
    public boolean k9(Animal a) { return teamOf(a) != null; }

    // ------------------------------------------------------------------ the trail
    void lay(Actor a) {
        var trail = trails.computeIfAbsent(a.id, k -> new ArrayDeque<>());
        Scent last = trail.peekLast();
        if (last != null && Math.hypot(last.x - a.x, last.z - a.z) < 0.6f && g.time - last.at < 8) return;
        boolean water = g.fluids != null && g.fluids.in(a.x, a.y + 0.4f, a.z);
        trail.addLast(new Scent(a.x, a.y, a.z, g.time, water));
        while (!trail.isEmpty() && g.time - trail.peekFirst().at > SCENT_KEEP) trail.removeFirst();
    }
    /** How strong a trail point smells now (0..1): fresher stronger; water holds little. */
    static float strength(Scent s, double now) {
        float age = (float) (now - s.at);
        float k = age < SCENT_FRESH ? 1 - 0.5f * age / SCENT_FRESH : 0.5f * Math.max(0, 1 - (age - SCENT_FRESH) / (SCENT_KEEP - SCENT_FRESH));
        return s.water ? k * 0.25f : k;
    }

    // ------------------------------------------------------------------ dispatch
    /**
     * Sent situationally: a case against the player at three stars or more, either searching after contact was lost (they
     * have gone to ground) or pursuing on foot (an escalated foot pursuit). One team per case;
     * a second at four stars.
     */
    void dispatch() {
        if (g.notarget()) return;
        var e = city.enforcement;
        Enforcement.Incident top = null;
        for (var in : e.incidents.values()) {
            var l = in.links.get(city.me);
            if (l == null || l.cleared || in.stars < 3) continue;
            boolean lost = in.pursuit == Enforcement.Pursuit.SEARCHING && in.hadContact;
            boolean escalated = (in.pursuit == Enforcement.Pursuit.PURSUING || in.pursuit == Enforcement.Pursuit.CONTAINMENT) && in.stars >= 3
                    && g.player.riding == 0 && Math.hypot(g.player.vx, g.player.vz) > 2;
            if (!lost && !escalated) continue;
            if (top == null || in.stars > top.stars) top = in;
        }
        if (top == null || city.law.custodial() || city.arrests.busy() || g.player.restraint != 0) return;
        int want = top.stars >= 4 ? 2 : 1, have = 0;
        for (Team t : teams) if (t.incident == top.id && t.phase != Phase.RECALL) have++;
        if (have >= want) return;
        deploy(g.player, top.id, top.lastX, top.lastZ);
    }

    /** Whether a resident's search already has its dog, and who's holding a lead (their other jobs wait). */
    public boolean working(long suspect) { for (Team t : teams) if (t.target == suspect && t.phase != Phase.RECALL) return true; return false; }
    public boolean handling(long officer) { for (Team t : teams) if (t.handler == officer) return true; return false; }

    /**
     * A team sent after someone from where they were last known to be: the nearest free officer handles, the dog brought
     * out beside them. Returns the team, or null if no officer is free.
     */
    public Team deploy(Actor target, long incident, float x, float z) {
        Npc handler = null; float best = Float.MAX_VALUE;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || !n.watch() || n.soldier || n.ragdoll != 0 || n.cs.staggered > 0 || n.reacting || g.law.inCustody(n) || n.restraint != 0) continue;
            if (city.breaches.stacking(n)) continue;   // he's got a door to do
            boolean taken = false; for (Team t : teams) if (t.handler == n.id) taken = true;
            if (taken || city.arrests.busy() && city.arrests.officer == n.id) continue;
            float d = (float) Math.hypot(n.x - x, n.z - z);
            if (d < best) { best = d; handler = n; }
        }
        if (handler == null) return null;
        float side = (handler.id & 1) == 0 ? 0.9f : -0.9f;
        float dx = handler.x + (float) Math.cos(handler.yaw) * side, dz = handler.z - (float) Math.sin(handler.yaw) * side;
        Animal dog = g.animals.spawnNew(Species.DOG, false, (handler.id & 2) != 0, dx, dz, null, 0, 0);
        if (dog == null) return null;
        dog.working = true; dog.puppet = true; dog.owner = handler.id; dog.team = handler.team;
        dog.variant = 2;   // the working breed's coat (dark saddle)
        g.animals.respawnBody(dog);
        Team t = new Team(dog, handler.id, target.id, incident, x, z);
        t.since = g.time;
        teams.add(t);
        deployed++;
        g.ai.say(handler, "K9 deploying. Track!");
        g.state.commit("K9Deployed", handler.id, target.id, rpg.world.Places.jurisdiction(x, z), incident, handler.name + " and the dog sent to the last sighting");
        return t;
    }

    // ------------------------------------------------------------------ the tick
    public void update(float dt) {
        // the player always leaves a trail; anyone a team is after, too
        if (g.time >= nextScent) {
            nextScent = g.time + SCENT_EVERY;
            if (g.player != null && g.player.alive) lay(g.player);
            for (Team t : teams) if (g.actor(t.target) instanceof Actor a && a != g.player && a.alive) lay(a);
            // everybody leaves one. only worth keeping for somebody who might get chased; it tells nobody anything until a dog's on it
            java.util.Set<Long> worth = new java.util.HashSet<>(city.apprehension.cases.keySet());
            for (var in : city.enforcement.incidents.values()) if (in.pursuit != Enforcement.Pursuit.RESOLVED && g.state.minutes - in.minutes < 60) worth.add(in.truth());
            for (long id : worth) if (g.actor(id) instanceof Npc n && n.alive && n.loaded && !n.watch() && !n.soldier) lay(n);
            trails.values().removeIf(t -> t.isEmpty() || g.time - t.peekLast().at > SCENT_KEEP);
        }
        if (g.time >= nextLook) { nextLook = g.time + 2; dispatch(); }
        for (int i = teams.size() - 1; i >= 0; i--) {
            Team t = teams.get(i);
            Actor target = g.actor(t.target);
            Npc handler = g.actor(t.handler) instanceof Npc h ? h : null;
            if (!t.dog.alive || !g.animals.all().contains(t.dog)) {
                releaseHandler(t);
                teams.remove(i);
                continue;
            }
            if (target == g.player && t.incident != 0 && t.phase != Phase.RECALL) {
                var incident = city.enforcement.incidents.get(t.incident);
                var link = incident == null ? null : incident.links.get(city.me);
                if (link == null || link.cleared || incident.pursuit == Enforcement.Pursuit.RESOLVED
                        || incident.pursuit == Enforcement.Pursuit.DORMANT)
                    recall(t, "the search has ended");
                else if (g.notarget()) recall(t, "lost contact");
                else if (city.arrests.busy() || city.law.custodial()) recall(t, "officers have the suspect");
            }
            // a resident who's given up, been caught or been let go: the dog's got no business with them. (given up with it hanging off them, it holds on till there's a pair of hands there)
            if (target instanceof Npc s && t.incident != 0 && t.phase != Phase.RECALL) {
                if (!city.apprehension.cases.containsKey(s.id)) recall(t, "the search has ended");
                else if (city.apprehension.surrendered(s.id) && (t.phase != Phase.HOLD || handler != null && handler.distTo(s) < 2.5f && g.time - t.holdSince > 1.5)) recall(t, "officers have the suspect");
            }
            boolean done = target == null || !target.alive || g.law.inCustody(target) || target.restraint != 0 || handler == null || !handler.alive;
            if (done && t.phase != Phase.RECALL) recall(t, target == null || !target.alive ? "the suspect is down" : "the suspect is in custody");
            if (t.dog.ragdoll != null) continue;
            step(t, target, handler, dt);
            if (handler != null && handler.alive) follow(t, handler);
            if (t.phase == Phase.RECALL && (handler == null || !handler.alive || t.dog.distTo(handler) < 1.6f) && g.time - t.since > 2) { stand(t); if (g.time - t.since > 8) { g.animals.remove(t.dog); teams.remove(i); } }
        }
    }

    void step(Team t, Actor target, Npc handler, float dt) {
        Animal d = t.dog;
        d.headDown = t.phase == Phase.CAST || t.phase == Phase.TRACK || t.phase == Phase.HOLD;
        if (t.phase != Phase.RECALL && d.hp < d.maxHp()*WITHDRAW) {
            injured++;
            recall(t,"the dog is hurt");
            d.headDown = false;
        }
        switch (t.phase) {
            case DEPLOY -> {
                // Give the handler time to release the dog before it starts tracking.
                if (g.time - t.since < 1.5) { g.animals.puppetHold(d); return; }
                if (go(t, t.castX, t.castZ, true, 2)) set(t, Phase.CAST);
                if (target != null && winds(t, target)) set(t, Phase.ALERT);
            }
            case CAST -> {
                // casting about for the trail: circles widening round the centre until a fresh point is under the nose
                if (target != null && winds(t, target)) { set(t, Phase.ALERT); return; }
                int at = pickUp(t, target);
                if (at >= 0) { t.trailAt = at; set(t, Phase.TRACK); return; }
                double ang = t.cast * 1.1;
                float r = Math.min(30, t.castR + t.cast * 1.5f);
                if (go(t, t.castX + (float) Math.cos(ang) * r, t.castZ + (float) Math.sin(ang) * r, false, 1.2f)) t.cast++;
                if (g.time - t.since > 120) recall(t, "nothing found in the area");
            }
            case TRACK -> {
                // running the trail: from the point it is on toward the newest it can smell, point by point
                var trail = target == null ? null : trails.get(target.id);
                if (trail == null || trail.isEmpty()) { set(t, Phase.CAST); return; }
                if (winds(t, target)) { set(t, Phase.ALERT); return; }
                List<Scent> pts = new ArrayList<>(trail);
                if (t.trailAt >= pts.size()) t.trailAt = pts.size() - 1;
                Scent s = pts.get(Math.max(0, t.trailAt));
                // skip on along the trail past anything already as close as the next point (it cuts corners like a dog does)
                while (t.trailAt < pts.size() - 1 && Math.hypot(pts.get(t.trailAt + 1).x - d.x, pts.get(t.trailAt + 1).z - d.z) < 3.0f) { t.trailAt++; s = pts.get(t.trailAt); }
                if (strength(s, g.time) < 0.05f) { t.castX = d.x; t.castZ = d.z; t.cast = 0; set(t, Phase.CAST); return; }
                if (go(t, s.x, s.z, true, 1.0f) && t.trailAt < pts.size() - 1) t.trailAt++;
            }
            case ALERT -> {
                // found: it stands and gives tongue at them, and the officers are told where
                face(t, target);
                if (t.alertedAt < 0) {
                    t.alertedAt = g.time; found++;
                    g.animals.sound(d, d.species.alarmSound, 1.2f);
                    g.ai.stealth.hear(d, d.x, d.y + 0.6f, d.z, 40, 0.8f);
                    if (target == g.player) city.enforcement.k9Found(target.x, target.z, "the K9 found the suspect");
                    else if (target instanceof Npc s) city.apprehension.dogFound(s, handler);
                    if (handler != null) g.ai.say(handler, "Dog's got something - suspect located!");
                    g.state.commit("K9Alert", d.id, target.id, rpg.world.Places.jurisdiction(d.x, d.z), t.incident, "the dog has found " + target.name);
                }
                if (g.time - d.lastBark > 1.1) { d.lastBark = g.time; g.animals.sound(d, d.species.alarmSound, 1f); }
                if (g.time - t.alertedAt > 1.2) set(t, Phase.CHASE);
            }
            case CHASE -> {
                // in, flat out: faster than anyone can run, and down they go
                float dist = d.distTo(target);
                if (!winds(t,target) && g.ai.stealth.exposure(d,1.2f,target)<.5f) {
                    t.castX=d.x; t.castZ=d.z; t.cast=0;
                    stand(t);
                    set(t,Phase.CAST);
                    return;
                }
                go(t, target.x, target.z, true, 0.6f);
                if (dist <= GRIP && contact(d,target)) takeDown(t, target);
            }
            case HOLD -> {
                // the bite held: the suspect pinned where they lie, bitten again now and then while they struggle
                if (d.distTo(target)>GRIP+.25f || !contact(d,target)) { set(t,Phase.CHASE); return; }
                pin(t, target, dt);
                if (g.time >= t.nextBite) { t.nextBite = g.time + 1.6 + g.roll(d.id, (long) (g.time * 1000)); bite(t, target, 0.35f); }
            }
            case KNOCKED -> {
                // kicked off: it backs away a step, shakes it off and goes in again (or, badly hurt, goes back to its handler)
                if (g.time >= t.knockedUntil) set(t, Phase.CHASE);
                else g.animals.puppetHold(d);
            }
            case RECALL -> { if (handler != null && handler.alive) go(t, handler.x, handler.z, d.distTo(handler)>6 && d.hp>=d.maxHp()*WITHDRAW, 1.4f); else stand(t); }
        }
    }

    private boolean contact(Animal dog, Actor target) {
        float dx=target.x-dog.x, dz=target.z-dog.z;
        float dy=target.y+(target.ragdoll==0 ? .55f : .25f)-(dog.y+.55f);
        float len=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
        if (Math.abs(dy)>.75f || len>GRIP+.25f) return false;
        if (len<.01f) return true;
        if (dx*Math.sin(dog.yaw)+dz*Math.cos(dog.yaw)>-.25*Math.hypot(dx,dz)) {
            dog.wantYaw=(float)Math.atan2(-dx,-dz);
            return false;
        }
        return !g.vox.ray(dog.x,dog.y+.55f,dog.z,dx/len,dy/len,dz/len,len,false).hit;
    }

    void set(Team t, Phase p) {
        if (p==Phase.ALERT) t.alertedAt=-1;
        t.phase = p; t.since = g.time;
    }
    boolean go(Team t, float x, float z, boolean run, float within) {
        Animal d = t.dog;
        if (Math.hypot(d.x - x, d.z - z) <= within) { g.animals.puppetHold(d); return true; }
        d.wantYaw=Math.hypot(d.vx,d.vz)<.3 ? (float)Math.atan2(d.x-x,d.z-z) : Float.NaN;
        g.animals.puppetTo(d, x, z, run);
        return false;
    }
    void stand(Team t) { g.animals.puppetHold(t.dog); }
    void face(Team t, Actor a) { if (a != null) t.dog.wantYaw = (float) Math.atan2(-(a.x - t.dog.x), -(a.z - t.dog.z)); g.animals.puppetHold(t.dog); }

    /**
     * Whether the dog winds the person themselves: close enough to their body's own scent (not a trail point), whether
     * or not anyone could see them - under a dock, in a bush, behind a counter, in a crowd, in other clothes.
     */
    boolean winds(Team t, Actor a) {
        if (a == null || !a.alive) return false;
        float d = t.dog.distTo(a);
        if (d > WIND * 2.2f) return false;
        if (d <= WIND) return true;
        // further out, on the wind, or in sight
        return g.animals.scentOf(t.dog, a) > 0.3f || g.ai.stealth.exposure(t.dog, 1.2f, a) > 0.5f;
    }
    /** The freshest trail point within a few metres of the dog's nose, if any (its index). */
    int pickUp(Team t, Actor a) {
        var trail = a == null ? null : trails.get(a.id);
        if (trail == null) return -1;
        int i = 0, best = -1; double bestAt = -1;
        for (Scent s : trail) {
            if (Math.hypot(s.x - t.dog.x, s.z - t.dog.z) < 5 && strength(s, g.time) > 0.1f && s.at > bestAt) { best = i; bestAt = s.at; }
            i++;
        }
        return best;
    }

    void takeDown(Team t, Actor v) {
        Animal d = t.dog;
        takedowns++;
        float dx = v.x - d.x, dz = v.z - d.z, l = Math.max(0.01f, (float) Math.hypot(dx, dz));
        // the dog leaps and its weight carries them over: down where they ran, the bite at the arm or the leg
        g.reactions.knockDown(v, dx / l, dz / l, 150, v.x - dx / l * 0.15f, v.y + 1.1f, v.z - dz / l * 0.15f);
        bite(t, v, 1f);
        set(t, Phase.HOLD); t.holdSince = g.time; t.nextBite = g.time + 1.4;
        if (v instanceof Npc s) city.apprehension.dogHas(s, g.actor(t.handler) instanceof Npc h ? h : null);
        if (g.actor(t.handler) instanceof Npc h) g.ai.say(h, "Stop moving! Stop moving and the dog comes off!");
        g.state.commit("K9Takedown", d.id, v.id, rpg.world.Places.jurisdiction(v.x, v.z), t.incident, "the dog brings " + v.name + " down");
    }
    void bite(Team t, Actor v, float k) {
        Animal d = t.dog;
        bites++;
        d.wantYaw = (float) Math.atan2(-(v.x - d.x), -(v.z - d.z));
        float potential = rpg.combat.CombatMath.maxHit(rpg.combat.CombatMath.effectiveLevel(d.skills.level(rpg.skill.Skill.STRENGTH), 1f), d.species.damage) * k;
        float impact = rpg.combat.CombatMath.impact(d.species.impact, d.skills.level(rpg.skill.Skill.STRENGTH), 1) * k;
        float hy = v.ragdoll != 0 ? v.y + 0.25f : v.y + 0.7f;
        // a police dog holds; it does not maul: never the bite that finishes someone
        float floor = Math.max(0, v.hp - 1);
        if (floor <= 0) return;
        g.combat.resolve(d, v, Math.min(Math.max(1, potential), floor), impact, d.species.damageType, null, v.x, hy, v.z, "K9 bite", false);
        d.lastBite = g.time;
    }
    /** Pinned: where they lie, hardly able to move while the dog has hold. */
    void pin(Team t, Actor v, float dt) {
        Animal d = t.dog;
        v.pinnedUntil = g.time + 0.3;
        // the dog stays on them, at the limb it has
        float dx = d.x - v.x, dz = d.z - v.z, l = Math.max(0.01f, (float) Math.hypot(dx, dz));
        float want = 0.75f;
        if (Math.abs(l - want) > 0.15f) g.animals.puppetTo(d, v.x + dx / l * want, v.z + dz / l * want, false);
        else face(t, v);
        // the officers converge on a held suspect: the handler and anyone near come to take them
        if (g.time - t.holdSince > 0.5 && v == g.player) city.enforcement.k9Found(v.x, v.z, "the K9 has the suspect");
    }

    /** The dog struck by whoever it holds (or anyone): a hard enough blow knocks it off for a moment. */
    public void struck(Animal a, Actor by, float impact) {
        Team t = teamOf(a);
        if (t == null) return;
        if (t.phase == Phase.HOLD || t.phase == Phase.CHASE) {
            if (impact > 3 || a.hp < a.maxHp() * 0.7f) {
                kickedOff++;
                set(t, Phase.KNOCKED); t.knockedUntil = g.time + 1.8 + 1.5 * (1 - a.hp / Math.max(1, a.maxHp()));
                g.animals.sound(a, a.species.hurtSound, 1f);
            }
        }
    }

    private void releaseHandler(Team t) {
        if (t.handlerDuty != null && g.actor(t.handler) instanceof Npc h && h.duty == t.handlerDuty) {
            h.duty = null;
            h.nextThink = 0;
        }
        t.handlerDuty = null;
    }

    void recall(Team t, String why) {
        if (t.phase == Phase.RECALL) return;
        set(t, Phase.RECALL);
        releaseHandler(t);
        if(g.actor(t.handler) instanceof Npc handler && handler.alive) {
            g.ai.say(handler,t.dog.hp<t.dog.maxHp()*WITHDRAW ? "My dog's hurt! I'm pulling back!" : "Off! Heel!");
        }
        g.state.commit("K9Recalled", t.handler, t.target, rpg.world.Places.jurisdiction(t.dog.x, t.dog.z), t.incident, why);
    }

    /** The handler goes with the dog (running to keep up), and to the suspect it holds. */
    void follow(Team t, Npc h) {
        if (city.arrests.busy() && city.arrests.officer == h.id) return;
        Animal d = t.dog;
        Actor target = g.actor(t.target);
        float x = d.x, z = d.z;
        if (t.phase == Phase.HOLD && target != null) { x = target.x; z = target.z; }
        if (t.phase == Phase.RECALL) return;
        if (h.duty != null && h.duty.kind == Duty.Kind.APPREHEND && city.apprehension.surrendered(t.target)) return;   // off to put the cuffs on
        if (h.duty == null || h.duty.kind != Duty.Kind.PURSUE || Math.hypot(h.duty.x - x, h.duty.z - z) > 2.5f) {
            h.duty = new Duty(Duty.Kind.PURSUE, t.incident, x, z, 0, true, g.time + 6, t.phase == Phase.HOLD ? "taking the suspect the dog holds" : "running with the K9");
            t.handlerDuty=h.duty;
            h.duty.within = t.phase == Phase.HOLD ? 1.1f : 3f;
            h.nextThink = 0;
        }
    }

    public java.util.Map<String, Object> save() {
        // a team on the street is not kept: on loading, the next look sends one again if the case still warrants it
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("deployed", deployed); m.put("found", found);
        return m;
    }
    public void load(java.util.Map<String, Object> m) {
        for (Team t : teams) {
            releaseHandler(t);
            if (t.dog.alive) g.animals.remove(t.dog);
        }
        teams.clear(); trails.clear();
        nextLook = nextScent = g.time;
        deployed = ((Number) m.getOrDefault("deployed", 0)).longValue();
        found = ((Number) m.getOrDefault("found", 0)).longValue();
    }
}
