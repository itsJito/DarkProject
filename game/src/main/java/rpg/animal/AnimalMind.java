package rpg.animal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Player;
import rpg.ai.Npc;
import rpg.animal.Animal.Goal;
import rpg.item.Items;

/**
 * The one animal mind (14 species x 2 stages share one architecture). It senses (sight through the same
 * stealth exposure people use, hearing, and at arm's length, smell and touch), weighs its options priority
 * bands - danger and its young first, then urgent needs, then following, then feeding, resting and roaming, then
 * courting - with a little inertia so it does not flip goals every look, and carries the choice out through its engine
 * agent. Species and stage only change the numbers and which options are open.
 */
final class AnimalMind {
    /** (0.4.9) How long after its keeper is struck a companion goes for the one who did it (s). */
    static final float COMPANION_GUARD = rpg.Tuning.f("animals.companionGuard", 8f);
    static final int A_IDLE = 0, A_WANDER = 1, A_GOTO = 2, A_RUN = 3, A_APPROACH = 4, A_FLEE = 5, A_HOLD = 6, ACTIONS = 7;

    private final Rpg g;
    private final Animals sys;

    AnimalMind(Rpg g, Animals sys) { this.g = g; this.sys = sys; }

    record Score(Goal goal, float value, long other, String reason) {}

    // ------------------------------------------------------------------ the senses
    /** How much an actor worries this animal (0: not at all): its enemies, strangers, whoever hurt it. */
    float threatWeight(Animal a, Actor t) {
        if (t == a || !t.alive || t.dummy) return 0;
        // (0.3.6) tamed to them: never a threat - not even after a blow (it shies and cries out, and bears it)
        if (a.tamedTo(t.id)) return 0;
        if (a.cs.lastAttacker == t.id && g.time - a.cs.lastHurt < 20) return 2f;
        if (t instanceof Animal o) {
            if (o.baby) return 0;
            if (o.species.prey.contains(a.species)) return a.owned() && o.owned() ? 0 : 1.2f;
            if (o.species == Species.BROWN_BEAR && a.species != Species.BROWN_BEAR) return 0.7f;
            if (o.species == Species.DOG && a.species == Species.CAT && !(a.owned() && o.owned())) return 0.6f;
            return 0;
        }
        // people
        if (a.owner == t.id || a.trustOf(t.id) > 0.5f) return 0;
        // (0.3.1) a horse lets a calm person come to it with feed held out (or once it has been gentled):
        // walking or creeping up, not running at it
        if (rpg.mount.Riding.mountable(a) && !(t instanceof Player p0 && (p0.sprinting || p0.charging))
                && (Animals.feedFor(a, t) != null || a.tame > 0.1f || a.saddledBy == t.id)) return 0;
        if (a.owned() && t instanceof Npc n && n.homeJurisdiction.equals(rpg.world.Places.jurisdiction(a.homeX, a.homeZ))) return 0;   // the household and the neighbours
        // out with its owner: some bastard walking past is scenery
        if (a.species == Species.DOG && !(t instanceof Player r && r.sprinting) && a.owner != 0 && g.actor(a.owner) instanceof Actor with && with.alive && a.distTo(with) < 8) return 0;
        if (a.species.domestic) return t instanceof Player p && p.sprinting ? 0.6f : 0.25f;
        return a.species.predator() || a.species == Species.BROWN_BEAR ? 0.5f : 1f;
    }

    /** Looks and listens (five times a second): the worst threat in reach, and the fear it builds or sheds. */
    void sense(Animal a, float step) {
        a.observedFire=rpg.world.FireSafety.observe(g,a,a.baby?10:8);
        Actor worst = null;
        float worstScore = 0;
        float reach = Math.max(18, a.species.wary * 2.2f);
        for (Actor t : g.actors()) {
            if (Math.abs(t.x - a.x) > reach || Math.abs(t.z - a.z) > reach) continue;   // (0.5.0, optimisation) far off: nothing to weigh
            if (t == g.player && g.notarget()) continue;
            float w = threatWeight(a, t);
            if (w <= 0) continue;
            float d = a.distTo(t);
            if (d > reach) continue;
            float e = g.ai.stealth.exposure(a, sys.acuity(a), t);
            if (d < 1.8f) e = Math.max(e, 0.6f);                                   // brushed against: felt and smelt
            // (0.5.1, gamefixes: systems interconnected - the wind and the hunt) a wild animal downwind of someone smells
            // them before it sees them: the stronger the wind straight from them to it, the farther; upwind, only close
            if (!a.species.domestic) e = Math.max(e, scent(a, t, d));
            if (a.cs.lastAttacker == t.id && g.time - a.cs.lastHurt < 6) e = Math.max(e, 1);
            if (e <= 0) continue;
            float near = a.species.wary > 0 ? Math.max(0, 1 - d / (a.species.wary * 2.2f)) : Math.max(0, 1 - d / 6);
            float s = e * w * (0.25f + near) * (t == g.player ? quiet(a, t) : 1);
            if (s > worstScore) { worstScore = s; worst = t; }
        }
        if (worst != null) {
            a.fear = Math.min(1, a.fear + worstScore * 2.2f * step);
            if (a.threat != worst.id) { a.threat = worst.id; a.threatSince = g.time; }
            a.threatX = worst.x; a.threatZ = worst.z; a.threatSeen = g.time;
        } else {
            // recover and resume: calm returns over a few seconds once nothing threatening is seen
            if (g.time - a.threatSeen > 2) a.fear = Math.max(0, a.fear - 0.12f * step);
            if (a.fear <= 0.05f) a.threat = 0;
        }
        // an alarm: the first to take fright warns its group (a bleat, a squawk, a stamp)
        if (a.fear > 0.6f && !a.alarmed) {
            a.alarmed = true;
            sys.sound(a, a.species.alarmSound, 0.8f);
            for (Animal o : sys.around(a.x, a.z, 18)) {
                if (!o.alive || !o.loaded || o == a || o.species != a.species || o.group != a.group || o.distTo(a) > 18) continue;
                o.fear = Math.max(o.fear, 0.45f);
                if (o.threat == 0) { o.threat = a.threat; o.threatX = a.threatX; o.threatZ = a.threatZ; o.threatSeen = g.time; }
                o.nextThink = Math.min(o.nextThink, g.time + 0.15 + (o.id % 5) * 0.06);
            }
        }
        if (a.fear < 0.3f) a.alarmed = false;
    }

    /** Whether this person has just laid into the dog's owner (close enough for the dog to give a shit). */
    private boolean ownerHurtBy(Animal a, Actor by) {
        return a.owner != 0 && g.actor(a.owner) instanceof Actor owner && owner.alive && owner.cs.lastAttacker == by.id
                && g.time - owner.cs.lastHurt < 12 && a.distTo(owner) < 14;
    }

    static final float DOG_REACH = rpg.Tuning.f("animals.dogReach", 14f), DOG_ALARM = rpg.Tuning.f("animals.dogAlarm", 22f), DOG_EVERY = rpg.Tuning.f("animals.dogEvery", 2.4f),
            DOG_SETTLE = rpg.Tuning.f("animals.dogSettle", 20f);
    /**
     * (0.5.1) Whether a dog has a stranger to bark at: the player within its reach, in a town (not the wild), creeping or
     * about at night, not one its household knows (threatWeight), and seen, smelt or close. Barking, it faces them and
     * gives tongue every couple of seconds, each bark a noise that the people round it hear (Stealth.hear: towards
     * Investigating at most, placed roughly) - the dog does the sentry's work, and stops when they are gone.
     */
    boolean bark(Animal a, boolean night) {
        Actor p = g.player;
        if (p == null || !p.alive || g.notarget() || !(p.sneaking || night)) return false;
        float d = a.distTo(p);
        if (d > DOG_REACH || rpg.world.Places.OUTSIDE.equals(rpg.world.Places.jurisdiction(a.x, a.z)) || threatWeight(a, p) <= 0) return false;
        if (d > 4 && g.ai.stealth.exposure(a, sys.acuity(a), p) < 0.15f && scent(a, p, d) <= 0) return false;
        // someone only walking by at night it barks at a while and then lets be (until they have been gone a while); one creeping, never
        if (!p.sneaking && g.time - a.barkSince > DOG_SETTLE && g.time - a.lastBark < DOG_SETTLE * 2) return false;
        a.threatX = p.x; a.threatZ = p.z;
        if (g.time - a.lastBark >= DOG_EVERY) {
            if (g.time - a.lastBark > DOG_SETTLE * 2) { a.barkSince = g.time; g.state.commit("DogBark", a.id, p.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, p.sneaking ? "at someone creeping" : "at a stranger in the night"); }
            a.lastBark = g.time;
            sys.sound(a, a.species.alarmSound, 1f);
            g.ai.stealth.hear(p, p.x, p.y + 1f, p.z, DOG_ALARM, 0.6f);
        }
        return true;
    }

    static final float FIRE_KEEP = rpg.Tuning.f("animals.fireKeep", 7f), FIRE_WARD = rpg.Tuning.f("animals.fireWard", 3.5f);
    /** (0.5.1) Whether someone is warded by fire from the wild: a lit torch in hand, or standing by a burning fire. */
    public boolean fireWard(Actor t) {
        if (t == null || !t.alive) return false;
        if (t.torchLit && t.torchInHand()) return true;
        for (float[] f : g.ai.fires()) if (Math.abs(f[0] - t.x) < FIRE_WARD && Math.abs(f[1] - t.z) < FIRE_WARD && Math.hypot(f[0] - t.x, f[1] - t.z) < FIRE_WARD) return true;
        return false;
    }

    /** (0.5.1) What reaches a wild animal of someone on the wind (0 nothing): downwind and near, a strong scent. */
    float scent(Animal a, Actor t, float d) {
        var w = g.timeSystem == null ? null : g.timeSystem.weather;
        if (w == null || d < 0.5f) return 0;
        float ws = (float) Math.hypot(w.windX, w.windZ);
        if (ws < 0.3f) return d < SCENT_CALM ? 0.25f * (1 - d / SCENT_CALM) : 0;   // a still day: the scent pools close round
        float along = ((a.x - t.x) * w.windX + (a.z - t.z) * w.windZ) / (d * ws);   // 1: the wind blows from them straight to it
        if (along < 0.5f) return 0;
        float reach = SCENT_REACH * Math.min(1.5f, 0.5f + ws / 6f) * (along - 0.5f) * 2;
        if (d > reach) return 0;
        return 0.45f * (1 - d / reach) * (t.sneaking ? 0.8f : 1);
    }
    static final float SCENT_REACH = rpg.Tuning.f("animals.scentReach", 26f), SCENT_CALM = rpg.Tuning.f("animals.scentCalm", 5f);

    /**
     * How much less a hunter disturbs this animal: a practised hunter (Hunting) moves quieter, the more so crouched, and
     * small prey hears less of a careful step (never to nothing).
     */
    private float quiet(Animal a, Actor hunter) {
        float q = hunter.skills.level(rpg.skill.Skill.HUNTING) * 0.004f;
        if (hunter.sneaking) q += 0.15f;
        if (a.species.w <= 0.5f) q += 0.05f;
        return 1 - Math.min(0.6f, q);
    }

    /** A noise reached it: fear in proportion to how loud and how skittish it is (a sound never says who, only where). */
    void heard(Animal a, Actor source, float x, float z, float loud) {
        float w = threatWeight(a, source);
        if (w <= 0) return;
        a.fear = Math.min(1, a.fear + loud * 0.35f * w * a.species.hearing * (source == g.player ? quiet(a, source) : 1));
        if (a.threat == 0 || a.threat == source.id) { a.threat = source.id; a.threatX = x; a.threatZ = z; a.threatSeen = g.time - 1; }
        a.nextThink = Math.min(a.nextThink, g.time + 0.2);
    }

    // ------------------------------------------------------------------ deciding
    void think(Animal a) {
        a.nextThink = g.time + 0.6 + (a.id % 7) * 0.05;
        List<Score> s = new ArrayList<>();
        Species sp = a.species;
        Actor threat = a.threat != 0 ? g.actor(a.threat) : null;
        if (threat != null && !threat.alive) threat = null;
        double hour = g.state.hourOfDay();
        boolean night = hour >= 21 || hour < 6;
        Animal mother = a.mother != 0 && sys.byId(a.mother) instanceof Animal m && m.alive ? m : null;

        // (0.3.2) held by the bridle (a saddle going on): it stands and is steadied, fighting it less the longer it is held
        if (g.time < a.heldUntil && g.actor(a.heldBy) instanceof Actor holder && holder.alive && a.distTo(holder) < 3.5f) {
            a.fear = Math.max(0, a.fear - 0.09f);
            a.threat = 0;
            a.nextThink = g.time + 0.3;
            if (a.goal != Goal.ALERT) { a.goal = Goal.ALERT; a.goalSince = g.time; }
            a.other = holder.id;
            return;
        }
        // (1) danger and its young
        if (threat != null && a.fear >= 0.3f) {
            float d = a.distTo(threat);
            boolean hurt = a.cs.lastAttacker == threat.id && g.time - a.cs.lastHurt < 15;
            boolean young = sys.youngNear(a, 9) && sp.defends || sp == Species.BROWN_BEAR && sys.youngNear(a, 12);
            boolean stands = !a.baby && (sp == Species.HORSE ? hurt && sys.couldWin(a, threat) : sp.flight <= 0 || young || hurt && sys.couldWin(a, threat));
            // (0.4.4, gamefixes: cows auto-aggroed players) a farm beast never squares up to a person who has done it and its
            // young no harm - someone walking past the herd is shied from, not charged; only a blow (to it, or to its calf)
            // is fought back against
            boolean person = !(threat instanceof Animal);
            // (dogs were let off this rule, so every mutt in town bit whoever stood near it. not any more: hurt it, its pups or
            // its owner first. a police dog is the handler's problem, not this code's)
            boolean wronged = hurt || sys.youngHurtBy(a, threat, 20) || sp == Species.DOG && ownerHurtBy(a, threat);
            if (stands && sp.domestic && person && !wronged) stands = false;
            boolean calmDog = sp == Species.DOG && person && !wronged;
            // (0.5.1, gamefixes: systems interconnected - fire and the wild) a wild beast does not come at a flame: someone
            // with a lit torch in hand, or by a fire, is kept off - backed away from close, watched from out past the light -
            // unless they have struck it or come at its young (a cornered or hurt beast fights whatever is in its face)
            boolean warded = stands && !hurt && !young && !a.owned() && a.tamedBy == 0 && (sp.predator() || sp == Species.BROWN_BEAR) && fireWard(threat);
            if (a.baby && mother != null) s.add(new Score(Goal.FLEE, 0.97f, mother.id, "frightened by " + threat.name + "; running to its mother"));
            else if (warded) {
                if (d < FIRE_KEEP) s.add(new Score(Goal.FLEE, 0.95f, threat.id, "backing off from " + threat.name + "'s fire"));
                else s.add(new Score(Goal.ALERT, 0.8f, threat.id, "kept off by " + threat.name + "'s fire" + String.format(" %.0f m off", d)));
            } else if (stands) {
                if (wronged || d < Math.max(1.6f, sp.wary * 0.3f) || young && d < sp.wary * 0.6f) s.add(new Score(Goal.DEFEND, 0.96f, threat.id, (young ? "protecting its young from " : hurt ? "fighting back against " : "cornered by ") + threat.name));
                else if (d < sp.wary) s.add(new Score(Goal.WARN, 0.9f, threat.id, "warning " + threat.name + " off"));
                else s.add(new Score(Goal.ALERT, 0.8f, threat.id, "watching " + threat.name));
            } else if (calmDog) s.add(new Score(Goal.ALERT, 0.45f, threat.id, "keeping an eye on " + threat.name));   // below following and staying: it looks, then gets on with it
            else if (d < Math.max(sp.flight, 1.2f) * 2.5f || a.fear > 0.7f || hurt) s.add(new Score(Goal.FLEE, 0.95f, threat.id, "fleeing " + threat.name));
            else s.add(new Score(Goal.ALERT, 0.8f, threat.id, "uneasy: " + threat.name + String.format(" %.0f m off", d)));
        }
        // (0.5.1, gamefixes: systems interconnected - the animals and stealth) a town's dog that catches a stranger creeping
        // about, or about in the streets by night, stands and barks at them - and the street hears it (bark)
        if (sp == Species.DOG && !a.baby && !a.companion && a.tamedBy != g.player.id && (threat == null || threat == g.player) && bark(a, night))
            s.add(new Score(Goal.ALERT, 0.86f, g.player.id, "barking at " + g.player.name));
        // (0.5.1, gamefixes: systems interconnected - the weather and the animals) a lightning strike close by: it bolts
        if (g.time < a.boltUntil && !a.baby) s.add(new Score(Goal.BOLT, 0.97f, 0, "bolting from the lightning"));
        else if (g.time < a.boltUntil && mother != null) s.add(new Score(Goal.FLEE, 0.97f, mother.id, "frightened by the thunder; running to its mother"));
        // (2) urgent needs
        if (a.thirst > 0.7f && g.time >= a.needRetryAt) s.add(new Score(Goal.DRINK, 0.55f + a.thirst * 0.3f, 0, String.format("thirsty (%.0f%%)", a.thirst * 100)));
        if (a.hunger > 0.6f && !a.baby) {
            boolean meat = sp.diet == Species.Diet.HUNTER || sp.diet == Species.Diet.OMNIVORE || sp.diet == Species.Diet.SCAVENGER;
            Actor carcass = meat ? sys.carcassNear(a, 30) : null;
            Animal prey = sp.prey.isEmpty() ? null : sys.preyFor(a);
            if (carcass != null && g.time >= a.needRetryAt) s.add(new Score(Goal.FEED, 0.5f + a.hunger * 0.35f, carcass.id, "hungry; feeding on a " + carcass.name.toLowerCase() + " carcass"));
            else if (prey != null) s.add(new Score(Goal.HUNT, 0.5f + a.hunger * 0.35f, prey.id, "hungry; hunting a " + prey.kind().toLowerCase() + String.format(" %.0f m off", a.distTo(prey))));
            else if (sp.diet != Species.Diet.HUNTER) s.add(new Score(Goal.GRAZE, 0.45f + a.hunger * 0.3f, 0, String.format("hungry (%.0f%%); %s", a.hunger * 100, sys.troughFor(a) != null ? "to the trough" : "foraging")));
        }
        // (0.4.9) a companion guards the one it follows: whoever (whatever) has just struck them is gone for - a dog with
        // all it has, a cat only at something no bigger than itself (else it hisses and keeps its distance)
        if (a.companion && !a.baby && g.actor(a.tamedBy) instanceof Actor keeperNow && keeperNow.alive) {
            Actor foe = keeperNow.cs.lastAttacker != 0 && g.time - keeperNow.cs.lastHurt < COMPANION_GUARD ? g.actor(keeperNow.cs.lastAttacker) : null;
            if (foe != null && foe.alive && foe != a && !a.tamedTo(foe.id) && a.distTo(foe) < 22) {
                boolean bold = sp == Species.DOG || foe instanceof Animal small && small.species.w <= sp.w * 1.2f;
                if (bold) s.add(new Score(Goal.DEFEND, 0.93f, foe.id, "guarding " + keeperNow.name + " from " + foe.name));
                else s.add(new Score(Goal.ALERT, 0.7f, foe.id, "hissing at " + foe.name + " from beside " + keeperNow.name));
            }
            // and keeps close when let be (nearer for a dog than a cat), quickly when left behind
            float near = sp == Species.DOG ? 3.2f : 5.5f;
            if (a.command != Animal.Command.STAY && a.distTo(keeperNow) > near) s.add(new Score(Goal.SEEK, a.distTo(keeperNow) > 25 ? 0.86f : 0.69f, keeperNow.id, "keeping by " + keeperNow.name));
        }
        // (0.3.4) what its keeper told it: come along (close behind, and quickly if left far back), or stay where it was put
        Actor keeper = a.command != Animal.Command.NONE ? g.actor(a.commandBy) : null;
        if (keeper != null && keeper.alive && !a.baby) {
            boolean outWalking = keeper instanceof rpg.ai.Npc && keeper.id == a.owner && !a.working
                    && (sp == Species.CAT || sp == Species.DOG) && a.command == Animal.Command.FOLLOW;
            boolean moving = Math.hypot(keeper.vx,keeper.vz) > .3;
            float gap = keeper instanceof rpg.ai.Npc ? 1.7f : 3.2f;
            if (outWalking) {
                // Dogs keep pace. Cats linger until the owner moves ahead.
                gap = sp == Species.CAT ? (moving ? 1.75f : 2.1f) : (moving ? .95f : 1.55f);
                if (!moving && a.distTo(keeper) <= gap && a.fear < .2f && a.hunger < .55f && a.thirst < .55f) {
                    if (sp == Species.DOG && g.time >= a.careAgain)
                        s.add(new Score(Goal.SEEK, .51f, keeper.id, "sniffing the ground"));
                    if (sp == Species.CAT && g.time >= a.careAgain)
                        s.add(new Score(Goal.GROOM, .51f, 0, "washing its face"));
                }
            }
            if (a.command == Animal.Command.FOLLOW && a.distTo(keeper) > gap) s.add(new Score(Goal.SEEK, 0.68f, keeper.id, "following " + keeper.name + ", as told"));
            else if (a.command == Animal.Command.STAY) s.add(new Score(Goal.STAY, 0.67f, keeper.id, "staying where " + keeper.name + " told it to"));
            // (0.5.0, the Hunting skill: what it was taught)
            else if (a.command == Animal.Command.GUARD) {
                Actor intruder = null;
                for (Actor x : g.actors()) {
                    if (!x.alive || x == a || x == keeper ||  Math.hypot(x.x - a.stayX, x.z - a.stayZ) > 9) continue;
                    boolean hostile = x instanceof Animal an && an.species.predator() && an.tamedBy == 0
                            || x instanceof rpg.ai.Npc n && (n.fightTarget == keeper.id || n.hostileToPlayer && keeper == g.player);
                    if (hostile) { intruder = x; break; }
                }
                if (intruder != null) s.add(new Score(Goal.DEFEND, 0.9f, intruder.id, "guarding its post against " + intruder.name));
                else s.add(new Score(Goal.STAY, 0.67f, keeper.id, "on guard where " + keeper.name + " set it"));
            } else if (a.command == Animal.Command.HUNT) {
                Actor quarry = keeper.cs.lastStruck != 0 && g.time - keeper.cs.lastStruckAt < 20 ? g.actor(keeper.cs.lastStruck) : null;
                if (quarry != null && quarry.alive && a.distTo(quarry) < 40) s.add(new Score(Goal.DEFEND, 0.88f, quarry.id, "hunting " + quarry.name + " for " + keeper.name));
                else if (a.distTo(keeper) > 3.2f) s.add(new Score(Goal.SEEK, 0.68f, keeper.id, "waiting on " + keeper.name + "'s quarry"));
            } else if (a.command == Animal.Command.TRACK) {
                Animal trail = null; float best = 90;
                for (Animal x : sys.all()) if (x.alive && x != a && !x.owned() && x.species != sp && !x.baby && x.distTo(a) < best) { best = x.distTo(a); trail = x; }
                if (trail != null && best > 14) s.add(new Score(Goal.SEEK, 0.7f, trail.id, "on the trail of a " + trail.kind().toLowerCase()));
                else if (trail != null) s.add(new Score(Goal.ALERT, 0.7f, trail.id, "pointing at a " + trail.kind().toLowerCase()));
                else if (a.distTo(keeper) > 3.2f) s.add(new Score(Goal.SEEK, 0.66f, keeper.id, "no trail; back to " + keeper.name));
            } else if (a.command == Animal.Command.RETRIEVE) {
                if (a.carried != null) {
                    if (a.distTo(keeper) < 2.4f) {
                        if (keeper.canStore(a.carried)) keeper.store(a.carried); else g.objects.drop(a.carried, keeper.x, keeper.y + 0.05f, keeper.z);
                        if (keeper == g.player) g.chat.say("The " + a.kind().toLowerCase() + " drops the " + a.carried.def.name.toLowerCase() + " at your feet.");
                        a.carried = null;
                    } else s.add(new Score(Goal.SEEK, 0.8f, keeper.id, "bringing something back to " + keeper.name));
                } else {
                    rpg.objects.GroundItem near = null; float best = 15;
                    for (var w : g.objects.near(keeper.x, keeper.z, 15)) if (w instanceof rpg.objects.GroundItem gi && !gi.removed && gi.stack.owner == 0 && Math.hypot(gi.x - keeper.x, gi.z - keeper.z) < best) { best = (float) Math.hypot(gi.x - keeper.x, gi.z - keeper.z); near = gi; }
                    if (near != null) {
                        if (Math.hypot(near.x - a.x, near.z - a.z) < 1.3f) { a.carried = near.stack; near.removed = true; a.fetching = 0; }
                        else { a.fetching = near.id; a.gx = near.x; a.gz = near.z; s.add(new Score(Goal.FETCH, 0.8f, 0, "fetching a " + near.stack.def.name.toLowerCase())); }
                    } else if (a.distTo(keeper) > 3.2f) s.add(new Score(Goal.SEEK, 0.66f, keeper.id, "nothing to fetch; back to " + keeper.name));
                }
            }
        }
        // (3) young: follow the mother; a mother keeps by her young
        if (mother != null && a.distTo(mother) > 2.6f) s.add(new Score(Goal.FOLLOW, 0.72f, mother.id, "keeping close to its mother"));
        Animal stray = sys.strayYoung(a, 6);
        if (stray != null) s.add(new Score(Goal.FOLLOW, 0.66f, stray.id, "staying by its young"));
        // a hen sits her clutch
        Animals.Nest clutch = sys.clutchOf(a);
        if (clutch != null && a.hunger < 0.7f) s.add(new Score(Goal.NEST, 0.6f, 0, "sitting on its clutch"));
        // (4) feeding, resting, roaming, company
        boolean restTime = sp.nocturnal ? hour >= 9 && hour < 17 : night;
        if (a.fatigue > 0.8f) s.add(new Score(Goal.REST, 0.5f + a.fatigue * 0.2f, 0, String.format("tired (%.0f%%)", a.fatigue * 100)));
        else if (restTime) s.add(new Score(Goal.REST, 0.5f, 0, sp.nocturnal ? "lying up through the day" : "night: resting"));
        if (a.owned() && sp == Species.DOG) {
            Actor owner = g.actor(a.owner);
            if (owner != null && owner.alive && a.distTo(owner) > 5) s.add(new Score(Goal.SEEK, 0.48f, owner.id, "following " + owner.name));
            // a police dog is set on whoever its handler is fighting
            if (owner instanceof rpg.ai.Npc handler && handler.watch() && handler.fightTarget != 0) {
                Actor quarry = g.actor(handler.fightTarget);
                if (quarry != null && quarry.alive && a.distTo(quarry) < 30) s.add(new Score(Goal.DEFEND, 0.97f, quarry.id, "set on " + quarry.name + " by " + handler.name));
            }
        }
        Animal lead = sys.groupLead(a);
        if (lead != null && a.distTo(lead) > spacing(a)) s.add(new Score(Goal.FOLLOW, 0.42f, lead.id, "keeping with the " + groupWord(sp)));
        // (0.5.1, gamefixes: systems interconnected - the weather and the animals) caught out in a downpour, a snowstorm or
        // hail: the herd and the flock make for cover - a tree, an overhang, a roof - or, with none near, bunch close and
        // stand it out rump to the wind; the small wild things lie up in their dens; the hunters go on as they were
        float foul = stormOn(a);
        if (foul > STORM && !a.baby && sp.plan != Species.Plan.BIRD) {
            boolean grazer = sp.diet == Species.Diet.GRAZER || sp.domestic && sp != Species.DOG && sp != Species.CAT;
            if (grazer && sp.group != Species.Group.SOLO) s.add(new Score(Goal.SHELTER, 0.6f + Math.min(0.15f, (foul - STORM) * 0.3f), 0, String.format("out of the %s", stormWord())));
            else if (!sp.domestic && sp.w <= 0.5f && sp.diet != Species.Diet.HUNTER) s.add(new Score(Goal.REST, 0.62f, 0, "lying up out of the " + stormWord()));
        } else if (a.goal == Goal.SHELTER && foul > STORM * 0.7f) s.add(new Score(Goal.SHELTER, 0.5f, 0, "waiting for the " + stormWord() + " to ease"));
        if (sp.diet == Species.Diet.GRAZER || sp.diet == Species.Diet.FORAGER || sp.diet == Species.Diet.SCAVENGER || sp.diet == Species.Diet.OMNIVORE)
            s.add(new Score(Goal.GRAZE, 0.3f + a.hunger * 0.3f, 0, sp.diet == Species.Diet.GRAZER ? "grazing" : "foraging"));
        if (!restTime && a.fear < 0.2f && a.hunger < 0.55f && a.thirst < 0.55f) {
            boolean grooms = sp == Species.CAT || sp.plan == Species.Plan.BIRD;
            if (grooms && g.time >= a.careAgain) s.add(new Score(Goal.GROOM, 0.44f, 0, sp.plan == Species.Plan.BIRD ? "preening feathers" : "washing its face"));
            Actor playmate = a.baby && lead != null ? lead : sp == Species.DOG && a.owned() ? g.actor(a.owner) : null;
            if (playmate != null && playmate.alive && a.distTo(playmate) < 5 && g.time >= a.careAgain) s.add(new Score(Goal.PLAY, 0.43f, playmate.id, "play beside a familiar companion"));
        }
        s.add(new Score(Goal.WANDER, 0.22f, 0, sp.diet == Species.Diet.HUNTER ? "roaming its range" : "wandering"));
        // (5) courting
        Animal mate = sys.mateFor(a);
        if (mate != null) s.add(new Score(Goal.MATE, 0.46f, mate.id, "courting a " + mate.kind().toLowerCase()));

        s.sort(Comparator.comparing(Score::value).reversed());
        Score best = s.get(0);
        // inertia: keep what it is doing unless something beats it clearly (hysteresis)
        for (Score c : s) if (c.goal == a.goal && c.other == a.other && c.value >= best.value - 0.08f) { best = c; break; }
        a.scores.clear();
        for (int i = 0; i < Math.min(5, s.size()); i++) a.scores.add(String.format("%.2f %s - %s", s.get(i).value, s.get(i).goal, s.get(i).reason));
        if (best.goal != a.goal || best.other != a.other) {
            a.goal = best.goal; a.other = best.other; a.goalSince = g.time; a.hasGoal = false;
            if (best.goal == Goal.WARN) sys.sound(a, sp.alarmSound, 1f);
        }
        a.reason = best.reason;
        Actor o = a.other != 0 ? g.actor(a.other) : null;
        a.menacing = (a.goal == Goal.DEFEND || a.goal == Goal.WARN || a.goal == Goal.HUNT) && o != null && !(o instanceof Animal);
    }

    /** (0.5.1) How foul the weather is on an animal out under the sky (0 sheltered): the rain, snow or hail, and the wind with it. */
    float stormOn(Animal a) {
        var w = g.timeSystem.weather;
        float wet = Math.max(w.rain, Math.max(w.snow * 1.2f, w.hail * 1.6f));
        if (wet < 0.05f) return 0;
        if (g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.y + a.species.h * a.scale() + 0.3f), (int) Math.floor(a.z)) <= 0.35f) return 0;
        return wet + Math.min(0.3f, w.wind * 0.2f);
    }
    private String stormWord() {
        var w = g.timeSystem.weather;
        return w.hail > Math.max(w.rain, w.snow) ? "hail" : w.snow > w.rain ? "snow" : "rain";
    }
    /**
     * (0.5.1) A lightning strike at (x, z): every animal close enough to see the flash and hear the crack startles -
     * the nearer, the more surely and the longer it bolts (a horse rears first); a sleeping one, under cover, less.
     */
    public void lightning(float x, float z) {
        for (Animal a : sys.all()) {
            if (!a.alive || !a.loaded || a.carriedBy != 0 || a.rider != 0) continue;
            float d = (float) Math.hypot(a.x - x, a.z - z);
            if (d > BOLT_REACH) continue;
            float k = (1 - d / BOLT_REACH) * a.species.hearing * (stormOn(a) > 0 ? 1 : 0.5f);
            if (k < 0.15f || startle(a.id, x, z) > k * 1.6f) continue;
            a.fear = Math.min(1, a.fear + k * 0.5f);
            a.boltX = x; a.boltZ = z; a.boltUntil = g.time + 1.2 + k * 3.5;
            a.nextThink = 0;
        }
    }
    /** (a deterministic draw per animal and strike, so a deterministic run stays one) 0..1. */
    private static float startle(long id, float x, float z) {
        long h = id * 0x9E3779B97F4A7C15L ^ (long) Float.floatToIntBits(x) * 31 ^ Float.floatToIntBits(z);
        h ^= h >>> 29; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 32;
        return (h >>> 40) / (float) (1L << 24);
    }
    static final float STORM = rpg.Tuning.f("animals.stormBelow", 0.55f), COVER_REACH = rpg.Tuning.f("animals.coverReach", 16f), BOLT_REACH = rpg.Tuning.f("animals.boltReach", 70f);

    static String groupWord(Species s) {
        return switch (s.group) { case HERD -> "herd"; case FLOCK -> "flock"; case PACK -> "pack"; default -> "family"; };
    }

    /** How far apart a group may spread before a member closes up. */
    static float spacing(Animal a) { return a.species.group == Species.Group.PACK ? 7 : a.species.group == Species.Group.FAMILY ? 6 : 5 + a.species.w * 2; }

    // ------------------------------------------------------------------ acting
    private boolean edible(Animal animal) {
        Actor body=g.actor(animal.other);
        return body!=null && !body.alive && body.carriedBy==0
                && (body instanceof Animal carcass ? carcass.carcass() && !carcass.butchered : body instanceof Npc npc && npc.corpse!=0);
    }
    private astratto.ai.TaskNetwork<Animal> needsNetwork() {
        return new astratto.ai.TaskNetwork<>(List.of(
            new astratto.ai.TaskNetwork.Method<>("approach and feed", a->a.goal==Goal.FEED && edible(a), a->{
                Actor food=g.actor(a.other);
                return astratto.ai.Behavior.sequence(List.of(
                    animal->sys.goTo(animal,food.x,food.z,false,animal.radius+0.6f)?astratto.ai.Behavior.Status.SUCCESS:astratto.ai.Behavior.Status.RUNNING,
                    animal->{animal.headDown=true;animal.hunger=Math.max(0,animal.hunger-animal.needStep/12f);sys.eat(animal,food,animal.needStep);
                        return animal.hunger<0.02f?astratto.ai.Behavior.Status.SUCCESS:astratto.ai.Behavior.Status.RUNNING;}
                ));
            }),
            new astratto.ai.TaskNetwork.Method<>("approach a real bank and drink",a->a.goal==Goal.DRINK && sys.waterFor(a)!=null,a->{
                float[] water=sys.waterFor(a);
                return astratto.ai.Behavior.sequence(List.of(
                    animal->sys.goTo(animal,water[0],water[1],false,1.1f)?astratto.ai.Behavior.Status.SUCCESS:astratto.ai.Behavior.Status.RUNNING,
                    animal->{animal.headDown=true;animal.wantYaw=water.length>2?water[2]:Float.NaN;animal.thirst=Math.max(0,animal.thirst-animal.needStep/6f);
                        if(animal.thirst<=0.02f){animal.nextThink=0;return astratto.ai.Behavior.Status.SUCCESS;}return astratto.ai.Behavior.Status.RUNNING;}
                ));
            })
        ));
    }

    void act(Animal a, float dt, float dm) {
        Species sp = a.species;
        a.needStep=dm;
        if(a.needs!=null && a.goal!=Goal.FEED && a.goal!=Goal.DRINK)a.needs.cancel();
        boolean resting = a.goal == Goal.REST && a.atRest;
        // needs, per game minute: hunger and thirst build; grazing, drinking and resting meet them
        float hungerRate = sp.diet == Species.Diet.HUNTER ? 1 / 520f : 1 / 380f;
        a.hunger = Math.min(1, a.hunger + dm * hungerRate * (resting ? 0.5f : 1));
        a.thirst = Math.min(1, a.thirst + dm / 320f * (resting ? 0.5f : 1));
        a.fatigue = resting ? Math.max(0, a.fatigue - dm / 50f) : Math.min(1, a.fatigue + dm / (a.goal == Goal.FLEE ? 40f : a.goal == Goal.HUNT ? 90f : 900f));
        Actor o = a.other != 0 ? g.actor(a.other) : null;
        a.atRest = false; a.headDown = false; a.rearing = false;
        if (a.goal != Goal.DEFEND && a.goal != Goal.HUNT && a.cs.phase == rpg.actor.Actor.Combat.Phase.IDLE) a.wantYaw = Float.NaN;
        if(a.observedFire!=null) {
            if(g.time-a.fireObservedAt>1 || a.distTo(a.fireEscapeX,a.fireEscapeZ)<0.8f){var retreat=rpg.world.FireSafety.refuge(g,a,a.observedFire);a.fireEscapeX=retreat[0];a.fireEscapeZ=retreat[1];a.fireObservedAt=g.time;}
            if(a.needs!=null)a.needs.cancel();a.fear=Math.max(a.fear,0.65f);a.goal=Goal.FLEE;a.reason=a.baby?"young animal escaping heat":"avoiding uncontrolled fire";
            sys.goTo(a,a.fireEscapeX,a.fireEscapeZ,true,0.8f);return;
        }
        switch (a.goal) {
            case IDLE -> sys.desire(a, A_HOLD);
            case STAY -> {
                // back to its spot if it was pushed off it, then sit tight, turned toward whoever told it
                if (Math.hypot(a.x - a.stayX, a.z - a.stayZ) > 1.3f) { if (sys.goTo(a, a.stayX, a.stayZ, false, 0.8f)) sys.desire(a, A_HOLD); }
                else { sys.desire(a, A_HOLD); a.atRest = g.time - a.goalSince > 6; if (o != null) a.wantYaw = (float) Math.atan2(-(o.x - a.x), -(o.z - a.z)); }
                a.nextThink = Math.min(a.nextThink, g.time + 1.0);
            }
            case GROOM -> {
                sys.desire(a, A_HOLD); a.headDown = true;
                if (g.time - a.goalSince > 3) { a.careAgain = g.time + 45 + a.id % 30; a.nextThink = 0; }
            }
            case PLAY -> {
                if (o == null || !o.alive || a.distTo(o) > 8) { a.nextThink = 0; break; }
                float angle = (float) (g.time * 1.4 + a.id);
                sys.goTo(a, o.x + (float) Math.cos(angle) * 1.6f, o.z + (float) Math.sin(angle) * 1.6f, true, 0.4f);
                if (g.time - a.goalSince > 4) { a.careAgain = g.time + 35 + a.id % 30; a.nextThink = 0; }
            }
            case ALERT -> { sys.desire(a, A_HOLD); a.faceThreat = true; }
            case WARN -> {
                sys.desire(a, A_HOLD); a.faceThreat = true;
                a.rearing = sp == Species.BROWN_BEAR || sp == Species.HORSE;
                if (g.time - a.lastSound > 2.2) sys.sound(a, sp.alarmSound, 1f);
            }
            case BOLT -> {
                // away from the strike, at a run, until the fright passes
                float dx = a.x - a.boltX, dz = a.z - a.boltZ, l = (float) Math.max(0.5, Math.hypot(dx, dz));
                sys.goTo(a, a.x + dx / l * 8, a.z + dz / l * 8, true, 1);
                a.rearing = sp == Species.HORSE && g.time - a.goalSince < 0.9;
                a.nextThink = Math.min(a.nextThink, a.boltUntil);
            }
            case SHELTER -> {
                // cover looked for again now and then (the herd moves; a tree may be taken); none: close by the lead
                if (g.time - a.coverAt > 30) { float[] c = sys.coverNear(a, COVER_REACH); a.coverX = c == null ? Float.NaN : c[0]; a.coverZ = c == null ? Float.NaN : c[1]; a.coverAt = g.time; }
                Animal lead = sys.groupLead(a);
                boolean placed;
                if (Float.isFinite(a.coverX)) placed = sys.goTo(a, a.coverX + a.restOx * 0.4f, a.coverZ + a.restOz * 0.4f, false, 1.4f);
                else if (lead != null && lead != a && a.distTo(lead) > a.species.w * 1.6f + 0.6f) placed = sys.goTo(a, lead.x + a.restOx * 0.35f, lead.z + a.restOz * 0.35f, false, a.species.w * 1.4f + 0.5f);
                else placed = true;
                if (placed) {
                    sys.desire(a, A_HOLD); a.headDown = true;
                    var w = g.timeSystem.weather;
                    if (Math.hypot(w.windX, w.windZ) > 0.2f) a.wantYaw = (float) Math.atan2(-w.windX, -w.windZ);   // (facing down the wind: the rump to it)
                }
                a.nextThink = Math.min(a.nextThink, g.time + 1.5);
            }
            case FLEE -> {
                Actor from = o == null ? g.actor(a.threat) : o;
                if (a.baby && o instanceof Animal m && m.id == a.mother) { sys.goTo(a, m.x, m.z, true, 1.2f); break; }
                if (from == null) { sys.desire(a, A_HOLD); break; }
                if (from.body != 0) { sys.target(a, from.body); sys.desire(a, A_FLEE); }
                else sys.goTo(a, a.x + (a.x - a.threatX) * 2, a.z + (a.z - a.threatZ) * 2, true, 1);
            }
            case DEFEND, HUNT -> engage(a, o, dt);
            case FETCH -> { if (sys.goTo(a, a.gx, a.gz, true, 0.8f)) { sys.desire(a, A_HOLD); a.nextThink = 0; } }
            case FEED, DRINK -> {
                if(a.needs==null)a.needs=needsNetwork();
                var st = a.needs.tick(a);
                if (st == astratto.ai.Behavior.Status.FAILURE) {
                    // nothing found to drink or eat: it goes about its range a while (where it may come on some) before looking again
                    a.needFails = Math.min(4, a.needFails + 1);
                    a.needRetryAt = g.time + rpg.Tuning.f("animals.needRetry", 15f) * (1 << (a.needFails - 1));
                    sys.desire(a, A_HOLD); a.nextThink = 0;
                } else if (st == astratto.ai.Behavior.Status.SUCCESS) a.needFails = 0;
            }
            case GRAZE -> graze(a, dm);
            case REST -> {
                float[] r = sys.restFor(a);
                if (r == null || sys.goTo(a, r[0] + a.restOx, r[1] + a.restOz, false, 1.3f)) { sys.desire(a, A_HOLD); a.atRest = true; }
            }
            case WANDER -> {
                if (!a.hasGoal || a.distTo(a.gx, a.gz) < 1.2f || g.time - a.goalSince > 25) {
                    float[] p = sys.roamPoint(a);
                    a.gx = p[0]; a.gz = p[1]; a.hasGoal = true; a.goalSince = g.time;
                }
                if (sys.goTo(a, a.gx, a.gz, false, 1.0f)) a.nextThink = Math.min(a.nextThink, g.time + 1.5);
            }
            case FOLLOW, SEEK -> {
                if (o == null || !o.alive) { a.nextThink = 0; break; }
                boolean pet = o instanceof rpg.ai.Npc && o.id == a.owner && a.command == Animal.Command.FOLLOW;
                float off = pet ? .85f : a.goal == Goal.SEEK ? 2.2f : a.baby && o.id == a.mother ? 1.2f : spacing(a) * 0.4f;   // (young keep at their mother's side)
                double ang = (a.id * 2.399) % (2 * Math.PI);
                float tx = o.x + (float) Math.cos(ang) * off, tz = o.z + (float) Math.sin(ang) * off;
                if (pet && !a.working && (a.species == Species.CAT || a.species == Species.DOG)) {
                    boolean cat = a.species == Species.CAT;
                    float side = ((a.id & 1) == 0 ? 1 : -1) * (cat ? .48f : .8f);
                    float behind = cat ? 1.05f : .24f;
                    // Dogs keep pace at the shoulder. Cats pause and catch up.
                    if (cat && a.distTo(o)<1.9 && Math.hypot(o.vx,o.vz)<.25) {
                        sys.desire(a,A_HOLD);
                        break;
                    }
                    if (!cat) behind -= Math.min(.45f, (float)Math.hypot(o.vx,o.vz)*.18f);
                    float sin = (float)Math.sin(o.yaw), cos = (float)Math.cos(o.yaw);
                    tx = o.x + side*cos + behind*sin;
                    tz = o.z - side*sin + behind*cos;
                    if (!cat && a.distTo(o) < 1.6f && Math.hypot(o.vx,o.vz) < .3 && g.time >= a.careAgain) {
                        sys.desire(a,A_HOLD);
                        a.headDown=true;
                        if (a.sniffUntil == 0) a.sniffUntil=g.time+1.2+(a.id%5)*.15;
                        if (g.time>=a.sniffUntil) { a.sniffUntil=0; a.careAgain=g.time+9; a.nextThink=0; }
                        break;
                    }
                }
                boolean young = a.baby && o.id == a.mother;   // (a little one trots to catch a walking mother: at a walk it never closes the gap)
                if (sys.goTo(a, tx, tz, a.distTo(o) > (pet ? 2.8 : young ? 4 : 9), pet ? .55f : 1.0f)) a.nextThink = Math.min(a.nextThink, g.time + 0.8);
            }
            case MATE -> {
                if (!(o instanceof Animal m) || !m.alive) { a.nextThink = 0; break; }
                if (sys.goTo(a, m.x, m.z, false, a.radius + m.radius + 0.4f)) sys.conceive(a, m);
            }
            case NEST -> {
                Animals.Nest n = sys.clutchOf(a);
                if (n == null) { a.nextThink = 0; break; }
                if (sys.goTo(a, n.x, n.z, false, 0.5f)) { sys.desire(a, A_HOLD); a.atRest = true; }
            }
            default -> sys.desire(a, A_HOLD);
        }
        if (a.goal != Goal.ALERT && a.goal != Goal.WARN) a.faceThreat = false;
        // an idle voice now and then (a cluck, a moo, a bark at a stranger)
        if (sp.idleSound != null && g.time - a.lastSound > 9 + (a.id % 11) && a.goal != Goal.REST && g.time > a.nextVoice) {
            a.nextVoice = g.time + 8 + ((a.id * 31 + (long) g.time) % 17);
            if (a.distTo(g.player) < 26) sys.sound(a, sp.idleSound, 0.55f);
        }
    }

    static final float CHASE_STALL = rpg.Tuning.f("animals.chaseStall", 1.5f), CHASE_ROUTE = rpg.Tuning.f("animals.chaseRoute", 3f);
    /** Closes on its quarry or foe and strikes when in reach (its bite, kick or swipe, through the same combat rules people use). */
    private void engage(Animal a, Actor t, float dt) {
        if (t == null || !t.alive) { a.nextThink = 0; sys.desire(a, A_HOLD); return; }
        float d = a.distTo(t), reach = a.radius + a.species.reach + t.radius;
        if (t.body != 0) sys.target(a, t.body);
        a.wantYaw = (float) Math.atan2(-(t.x - a.x), -(t.z - a.z));
        // a hunter stalks: low and slow while its quarry is far and unaware, then a short rush (a pounce) to close
        boolean stalk = a.goal == Goal.HUNT && d > 5 && !(t instanceof Animal p && p.fear > 0.5f);
        a.sneaking = stalk;
        float pounce = Math.min(1.2f, (float) Math.hypot(a.vx, a.vz) * 0.22f);
        // (0.5.2, gamefixes: a fox stood still for a quarter of a minute with the kit it hunted a few metres off) the rush goes
        // to where its quarry was last in sight, and a kit gone behind brush left it standing at that spot: a chase that has
        // not gained ground in a second and a half runs a routed way to where the quarry is now (it has the scent) a while
        if (g.time - a.chaseSeen > 1) { a.chaseX = a.x; a.chaseZ = a.z; a.chaseSince = g.time; a.chaseRouteUntil = -1; }
        a.chaseSeen = g.time;
        if (Math.hypot(a.x - a.chaseX, a.z - a.chaseZ) > 0.5f) { a.chaseX = a.x; a.chaseZ = a.z; a.chaseSince = g.time; }
        else if (g.time - a.chaseSince > CHASE_STALL && !stalk && d > reach * 0.9f + pounce) { a.chaseRouteUntil = g.time + CHASE_ROUTE; a.chaseSince = g.time; }
        if (stalk) sys.goTo(a, t.x, t.z, false, reach);
        else if (d > reach * 0.9f + pounce && g.time < a.chaseRouteUntil) sys.goTo(a, t.x, t.z, true, reach * 0.9f);
        else if (d > reach * 0.9f + pounce) sys.desire(a, A_APPROACH);
        else {
            // (0.5.0) quarry on the run is bitten on the run: a hunter that stopped to strike lost it in the wind-up
            boolean fleeing = Math.hypot(t.vx, t.vz) > 1.0f && d > a.radius + t.radius + 0.1f;
            sys.desire(a, fleeing ? A_APPROACH : A_HOLD);
            float face = Math.abs(Actor.wrap(a.wantYaw - a.yaw));
            if (face < 0.5f && !a.cs.busy() && g.time - a.cs.lastAttack > 0.55) g.combat.attack(a, false, rpg.actor.Actor.Combat.Move.BITE);
        }
    }

    /** Eats: at the trough when it is owned and there is feed, else the grass (or the scraps) where it stands, moving on now and then. */
    private void graze(Animal a, float dm) {
        Animals.Trough tr = sys.troughFor(a);
        if (tr != null && a.hunger > 0.25f) {
            if (sys.goTo(a, tr.spotX(a), tr.spotZ(a), false, 0.8f)) {
                a.headDown = true; a.wantYaw = tr.yaw(a);
                if (g.time - a.lastBite > 6) { a.lastBite = g.time; if (sys.eatFeed(tr, a)) a.hunger = Math.max(0, a.hunger - 0.55f); }
            }
            return;
        }
        if (!a.hasGoal || g.time - a.goalSince > 9 + (a.id % 6)) {
            float[] p = sys.grazePoint(a);
            a.gx = p[0]; a.gz = p[1]; a.hasGoal = true; a.goalSince = g.time;
        }
        if (sys.goTo(a, a.gx, a.gz, false, 0.9f)) {
            a.headDown = true;
            a.hunger = Math.max(0, a.hunger - dm / (a.species.diet == Species.Diet.GRAZER ? 30f : 45f));
        }
    }
}
