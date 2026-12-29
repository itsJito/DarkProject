package rpg.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import rpg.Ids;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Actor.Combat.Move;
import rpg.combat.CombatSystem;
import rpg.interact.Result;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.objects.Node;
import rpg.skill.Skill;
import rpg.ui.Dialog;
import rpg.world.Places;

/**
 * An NPC's mind (4.2 gate three): perceive -> remember -> weigh competing needs and duties -> choose a goal ->
 * navigate and act -> see how it went -> reconsider. Every option is scored with a reason, and the scores, the choice,
 * what it perceives, where it is going and what happened last are kept for the AI inspector. Nothing here is a
 * scripted path: goals are chosen from the NPC's state and the world's, and fail and replan when the world says no.
 *
 * The engine's agent carries the choice out: Java writes each action's desire into the agent's facts, the engine's
 * policy scores them (with its own sight and hearing in the mix) and walks the body along routes it searches itself.
 */
public final class Brain {
    public enum Goal { FOLLOW, IDLE, LOOK, WANDER, WORK, EAT, SLEEP, SOCIALIZE, PATROL, REPORT_CRIME, INVESTIGATE, SEARCH, FIGHT, FLEE, STEAL, RETURN, HELD, HIDE, WARN, WATCH, AID, TIP_OFF, SHELTER, REPORT_DAMAGE, FIRE_RESPONSE, SMASH,
        /** (0.3.2) time at home (chores, rest). */
        HOME,
        /** (0.3.9) a guard working a murder case: the scene, the body, the neighbours (Detective). */
        CASE,
        /** a resident's own day: work at their post, a meal bought, an evening out (dark.ai.CityLife). */
        CITY,
        /** (0.5.1) gone over to a fire burning out of doors to warm the hands on a cold day or soaked through (warmX, warmZ). */
        WARM,
        /** a dispatched police assignment: an urgent response, a cordon post, a room in a building sweep (rpg.ai.Duty). */
        DUTY }

    private final Rpg g;
    private final AiSystem ai;
    final CombatTactics tactics;
    private final Jobs jobs;
    /** (0.3.9) Sitting down on solid seats and getting up from them. */
    public final Seating seating;
    /** (0.3.9) Working a murder case. */
    final Detective detective;
    /** (0.3.9) The player's companions: recruiting, orders, abilities. */
    public final Companions companions;

    Brain(Rpg g, AiSystem ai) { this.g = g; this.ai = ai; this.tactics = new CombatTactics(g); this.jobs=new Jobs(g,this); seating = new Seating(g, this); detective = new Detective(g, this); companions = new Companions(g, this); }

    public record Score(Goal goal, float value, String reason) {}

    /** How dangerous someone looks: their combat level and their hit points (a child and a bear are not alike). */
    public static float might(Actor a) { return a.skills.combatLevel() + a.maxHp() * 0.5f; }

    /** (0.2.3) Fighters of this NPC's own side within r metres, standing and able: the police with the police, outlaws with outlaws. */
    int alliesNear(Npc n, float r) {
        int c = 0;
        for (Npc o : g.npcs) {
            if (o == n || !o.alive || !o.loaded || !o.combatant() || o.hp < o.maxHp() * 0.25f || o.distTo(n) > r) continue;
            boolean outlaw = n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG, oOutlaw = o.role == Npc.Role.MUGGER || o.role == Npc.Role.THUG;
            if (outlaw == oOutlaw && o.hostileToPlayer == n.hostileToPlayer) c++;
        }
        return c;
    }

    // ------------------------------------------------------------------ deciding
    public void think(Npc n) {
        // (dark.life.Consciousness) out cold: no thought at all; coming round: no fight left in them
        if (g.city != null && g.city.consciousness.unconscious(n)) { n.nextThink = g.time + 0.5; n.fightTarget = 0; ai.desire(n, AiSystem.A_IDLE); return; }
        if (g.city != null && n.fightTarget != 0 && g.city.consciousness.groggy(n)) n.fightTarget = 0;
        // (0.2.3) spread over the whole beat by a per-NPC phase, so a crowd's decisions do not land on the same frame
        n.nextThink = g.time + (n.goal == Goal.FIGHT ? 0.35 : 0.8) * (0.8 + 0.4 * Stealth.phase(n.id + g.state.tick)) * thinkLod(n);
        // (0.5.1) places and people given up on are forgotten once their rest is over, so the list does not grow all game
        if (n.unreachable.size() > 16) n.unreachable.values().removeIf(until -> until <= g.time);
        // (0.3.3, gamefixes: the simulation running dynamically) a lead goes stale whatever else was done meanwhile: one put
        // aside to flee a wolf was taken up again, long cold, the moment the danger passed (only its own stage checked it)
        if (n.investigation != null && n.goal != Goal.INVESTIGATE) {
            var v = n.investigation;
            double patience = v.stimulus == Investigation.Stimulus.VIOLENCE || v.plan == Investigation.Plan.HIDE ? 50 : 20;
            if (g.time - v.startedAt > patience) {
                Stealth.Aware w = n.aware.get(v.subject);
                if (w != null) { w.settledAt = g.time; w.level = Math.min(w.level, Stealth.CURIOUS); }
                n.investigation = null; n.sneaking = false;
            }
        }
        // (0.3.9) a companion: the order rules, then the leader's fight (Companions), then themselves - badly hurt, they
        // get out of it, as anyone would
        if (n.companionOf != 0 && !companions.ownTrouble(n)) {
            Actor leader = g.actor(n.companionOf), target = ai.threatFor(n);
            boolean beaten = target != null && companions.runs(n, target);
            Goal next = beaten ? Goal.FLEE : target == null ? Goal.FOLLOW : Goal.FIGHT;
            if (next != n.goal) { n.hasGoalPos = false; n.legs = null; n.tactic = null; n.goalSince = g.time; g.interact.cancel(n, "companion's duty changed"); }
            n.goal = next; n.fightTarget = target == null || beaten ? 0 : target.id;
            if (beaten) { n.fearOf = target.id; n.fearX = target.x; n.fearZ = target.z; n.fearSeenAt = g.time; }
            n.hunt = null; n.investigation = null;
            n.goalReason = beaten ? "too badly hurt to go on fighting" : target != null ? "fighting " + target.name + " beside " + (leader == null ? "the leader" : leader.name)
                    : n.order.name().toLowerCase() + " (" + (leader == null ? "no leader" : leader.name) + ")";
            n.scores.clear(); n.scores.add("1.00 " + next + " - " + n.goalReason);
            return;
        }
        n.observedFire=rpg.world.FireSafety.observe(g,n,n.combatant()?7:11);
        if(n.observedFire!=null) {
            var retreat=rpg.world.FireSafety.refuge(g,n,n.observedFire);n.fireEscapeX=retreat[0];n.fireEscapeZ=retreat[1];
        }
        n.perceived = perceive(n);
        // blood, bodies and limbs in sight (Gore): each noticed once, and reacted to
        if (g.gore != null) g.gore.perceive(n);
        List<Score> s = new ArrayList<>();
        double hour = g.state.hourOfDay();
        // (0.3.2, the weekly schedule) a person with a week sleeps when their own plan says so, not at one hour for all
        Schedule.Activity plan = Schedule.now(n, g.state.weekday(), hour);
        boolean night = plan != null ? plan == Schedule.Activity.SLEEP : hour >= 22 || hour < 6;
        boolean civilian = !n.combatant();
        if(n.observedFire!=null && n.arrestedUntil<=g.state.minutes) {
            float distance=n.distTo(n.observedFire.x(),n.observedFire.z());
            s.add(new Score(Goal.FIRE_RESPONSE,distance<4?1.1f:0.91f,n.role==Npc.Role.OFFICER?"keeping a burning building clear":"getting clear of an uncontrolled fire"));
        }

        if (n.arrestedUntil > g.state.minutes) s.add(new Score(Goal.HELD, 2f, "in custody until minute " + (int) n.arrestedUntil));
        // maimed: whoever has lost a limb tries only to get away (and, legless, can barely move)
        if (g.gore != null && g.gore.wounds.containsKey(n.id) && g.gore.wounds.get(n.id).any() && n.alive)
            s.add(new Score(Goal.FLEE, 0.97f, "maimed; getting away"));
        // threats and duties of force
        Actor threat = ai.threatFor(n);
        // a resident provoked into a brawl squares up for a while (KLASP): not a fighter by trade, but not running either
        if (threat != null && n.provokedBy(threat.id, g.time)) civilian = false;
        ai.keepHunt(n);
        Actor rooftop=g.law.roofTarget(n);
        if(threat==null && rooftop!=null){n.watchTarget=rooftop.id;s.add(new Score(Goal.WATCH,0.72f,"ordering a trespasser down from a roof"));}
        // a dispatched assignment: above the beat and the day's errands, below a fight in front of them
        if (n.duty != null && g.time > n.duty.until) n.duty = null;
        if (n.duty != null && threat == null) s.add(new Score(Goal.DUTY, n.duty.kind == Duty.Kind.CORDON ? 0.84f : 0.9f, n.duty.why));
        // (dark.law.Standoff) a gun turned on the police is talked down first: the officer holds their place in the ring,
        // covering, above the fight the threat would otherwise start, until the standoff says otherwise
        else if (n.duty != null && n.duty.kind == Duty.Kind.STANDOFF) s.add(new Score(Goal.DUTY, 1.5f, n.duty.why));
        // a foe lost from sight, or the culprit behind something found: search where they were last placed
        // Hoodie: not with his hands on a mate who's bleeding. He got a fresh chase twice a second and ran off on it
        if (n.hunt != null && threat == null && (g.city == null || !g.city.raids.helping(n))) {
            Hunt h = n.hunt;
            String who = h.target == 0 ? "whoever did it" : g.nameOf(h.target);
            // (0.2.2) a known foe is hunted hard; a culprit nobody saw is looked for while the trail is fresh, and with no
            // new clue in a few seconds the scene's duties (the body, the report) come back ahead of it
            float search = n.combatant() ? 0.86f : 0.72f;
            if (h.backup && g.time - h.clueAt < 15) search = 0.94f;
            if (h.target == 0) search = Math.max(0.5f, search - (float) (g.time - h.clueAt) * 0.08f);
            s.add(new Score(Goal.SEARCH, search, String.format("searching for %s near (%.0f, %.0f), %.0fs since the last clue", who, h.x, h.z, g.time - h.clueAt)));
        }
        // dread (gamefixes: dynamic reactions): someone they know for a killer, or a beast, close and in sight - they run;
        // once it is out of sight they keep hidden a while; when it is safe, whoever can tell the guard does
        boolean unaware = g.city != null && g.city.alarm.shock.unaware(n);
        Actor feared = threat == null && !unaware ? fearFor(n) : null;
        if (feared != null) {
            n.fearOf = feared.id; n.fearX = feared.x; n.fearZ = feared.z; n.fearSeenAt = g.time; n.hideSet = false;
            s.add(new Score(Goal.FLEE, 0.88f, "afraid of " + feared.name + (feared == g.player ? " (I know what they did)" : "") + "; running"));
        } else if (n.fearOf != 0 && (g.time - n.fearSeenAt < 14 || g.time - n.fearSeenAt < 45 && g.city.life.motives.shaken(n)) && !n.combatant()) {
            s.add(new Score(Goal.HIDE, 0.8f, String.format("hiding from %s (last seen %.0fs ago)", g.nameOf(n.fearOf), g.time - n.fearSeenAt)));
        } else if (n.fearOf != 0 && g.actor(n.fearOf) instanceof rpg.animal.Animal beast && beast.alive && !n.combatant() && ai.guardFor(n) != null) {
            s.add(new Score(Goal.WARN, 0.79f, "safe now; telling the guard about the " + beast.kind()));
        // (0.5.0) a beast still loose is kept in mind until there is a guard free to be told (every guard busy at that
        // moment, she forgot it in fourteen seconds and the police never heard); anything else, or after two minutes, goes
        } else if (n.fearOf != 0 && g.time - n.fearSeenAt > (g.actor(n.fearOf) instanceof rpg.animal.Animal loose && loose.alive && !n.combatant() ? 120 : 14)) {
            n.fearOf = 0;
            g.city.life.motives.recovered(n);
        }
        if (threat != null) n.investigation = null;   // something real to deal with: no more wondering
        // a beast bearing down on someone who cannot fight it: what they flee, they remember (and will report)
        if (threat instanceof rpg.animal.Animal beast && !n.combatant()) { n.fearOf = beast.id; n.fearX = beast.x; n.fearZ = beast.z; n.fearSeenAt = g.time; n.hideSet = false; }
        // arms shown in the street (Arms): the police keep an eye on whoever is waving them about, a while
        boolean activeWarning = g.city.armsWatch.warningInSight(n);
        if (threat == null && n.watch() && n.watchTarget == g.player.id && g.time < n.watchUntil && g.time - n.armsAt < 45
                && g.player.alive && (activeWarning || ai.canSee(n, g.player)))
            // (gamefixes: an officer walked off for lunch in the middle of a warning) a weapon out in front of the police
            // outranks any need of their own until it is put away
            s.add(new Score(Goal.WATCH, activeWarning ? 0.93f
                    : n.armsKind == Arms.Kind.DRAW && !g.player.sheathed && g.player.main() != null ? 0.9f : 0.63f,
                    "keeping an eye on a person showing arms in the street"));
        // a guard who has heard the player is violent - but has no warrant (a rumor is not a report) - keeps an eye on them
        if (threat == null && (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) && g.player.alive && g.law.bounty(g.player.id, n.homeJurisdiction) <= 0) {
            Memory bad = n.crimeKnown(g.player.id);
            boolean violent = bad != null && !bad.settled && (bad.kind.equals("MURDER") || bad.kind.equals("ASSAULT") || bad.kind.equals("ARMED_ASSAULT")) && bad.confidence >= 0.45f;
            if (violent && n.distTo(g.player) < 16 && ai.canSee(n, g.player) && (g.time < n.watchUntil || g.time > n.watchUntil + 120)) {
                if (g.time > n.watchUntil) n.watchUntil = g.time + 25;
                n.watchTarget = g.player.id;
                s.add(new Score(Goal.WATCH, 0.62f, "heard " + g.player.name + " is dangerous (" + bad.kind.toLowerCase() + ", " + bad.source + "); keeping an eye on them"));
            }
        }
        if (threat == null && (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER)) {
            Actor bloody = null; float distance = 12;
            for (Actor a : g.actors()) if (a != n && a.alive && !a.dummy && (a == g.player || a instanceof Npc person && person.loaded) && a.bloodied >= 0.25f
                    && !ai.bloodExplained(n, a) && n.distTo(a) < distance && ai.canSee(n, a)) { bloody = a; distance = n.distTo(a); }
            if (bloody != null) {
                Stealth.Aware evidence = n.aware.computeIfAbsent(bloody.id, k -> new Stealth.Aware());
                if (g.time >= evidence.bloodQuestionAgain || bloody.bloodied > evidence.bloodSeen + 0.2f) {
                    evidence.bloodQuestionUntil = g.time + 8;
                    evidence.bloodQuestionAgain = g.time + 90;
                    evidence.bloodSeen = bloody.bloodied;
                }
                if (g.time < evidence.bloodQuestionUntil) {
                    n.watchTarget = bloody.id;
                    s.add(new Score(Goal.WATCH, 0.68f, "visible blood on " + bloody.name + "; checking what happened, no charge"));
                }
            }
        }
        if (threat != null) {
            boolean weak = n.hp < n.maxHp() * (civilian ? 0.95f : 0.25f);
            // (0.2.3, gamefixes: human AI choices) a fighter weighs the odds: one facing something more than
            // twice as strong, with none of its own side near enough to help, runs for help instead of throwing its life
            // away; the police holds its ground (that is its duty); with friends at hand, anyone stands
            float odds = might(threat) / Math.max(1, might(n));
            // (0.3.0, gamefixes: the subtype of the other matters) an outlaw counts the police closing in as the other side's
            // strength: in a brawl with the law coming, a bandit breaks off and runs rather than fight it out
            Npc law = AiSystem.crook(n) ? ai.lawInSight(n, n.x, n.z, 14) : null;
            if (law != null && law != threat) odds += might(law) / Math.max(1, might(n));
            int friends = civilian || weak || odds <= 2 ? 0 : alliesNear(n, 14);
            boolean outmatched = !civilian && !weak && !n.watch() && odds > 2 && friends == 0;
            if (civilian || weak) s.add(new Score(Goal.FLEE, weak && !civilian ? 0.95f : 0.85f, (weak ? "badly hurt" : "not a fighter") + "; fleeing " + threat.name));
            else if (outmatched) s.add(new Score(Goal.FLEE, 0.92f, String.format("outmatched by %s (%.1fx) and alone; running for help", threat.name, odds)));
            else s.add(new Score(Goal.FIGHT, 0.9f, "engaging " + threat.name + (n.hostileToPlayer ? " (hostile)" : "") + (friends > 0 ? String.format(" (%.1fx, %d at my side)", odds, friends) : "")));
        }
        // a crime it saw with its own eyes, not yet reported, in a jurisdiction with a officer
        Memory unreported = unaware ? null : unreportedCrime(n);
        // (with the culprit standing right there, the report waits until it is safe to make)
        Actor culprit = unreported == null ? null : g.actor(unreported.subject);
        // Simon: you don't hide from a guy while you're yelling in his face. Finish that, then ring it in
        if (culprit != null && g.city != null && g.city.life.quarrels.arguing(n, culprit)) { unreported = null; culprit = null; }
        // nobody dives behind a bin because a man offered them weed: they walk off, then they ring
        boolean petty = unreported != null && (unreported.kind.equals("OFFER") || unreported.kind.equals("DEALING") || fists(unreported, culprit));
        boolean exposed = culprit != null && culprit.alive && n.distTo(culprit) < 15 && ai.canSee(n, culprit) && !n.combatant() && !ai.allies(n, culprit);
        if (unreported != null && exposed && !petty) {
            // (0.3.7, gamefixes: people in hiding watched a killer cut down the townsfolk round them and stayed put) whom
            // they hide from is the one in front of them, where that one is now - not whatever they hid from last - and
            // someone doing violence within a few strides is run from, not crouched beside
            boolean violent = unreported.kind.equals("MURDER") || unreported.kind.equals("ASSAULT") || unreported.kind.equals("ARMED_ASSAULT");
            if (n.fearOf != culprit.id || Math.hypot(n.fearX - culprit.x, n.fearZ - culprit.z) > HIDE_STALE) n.hideSet = false;
            n.fearOf = culprit.id; n.fearX = culprit.x; n.fearZ = culprit.z; n.fearSeenAt = g.time;
            if (violent && n.distTo(culprit) < DANGER_CLOSE) s.add(new Score(Goal.FLEE, 0.89f, culprit.name + " is doing violence right here; running"));
            else s.add(new Score(Goal.HIDE, 0.82f, "keeping out of " + culprit.name + "'s sight before reporting"));
        }
        // Simon: two clowns throwing fists across the road. You can ring that in from where you're stood
        if (exposed && fists(unreported, culprit) && n.distTo(culprit) > 5) exposed = false;
        if (unreported != null && !exposed && ai.lawmanTo(unreported.jurisdiction, n) != null && unreported.subject != n.id)
            s.add(new Score(Goal.REPORT_CRIME, 0.78f, unreported.subject == 0 ? "discovered " + unreported.detail + "; must tell the law" : "saw " + g.nameOf(unreported.subject) + " commit " + unreported.kind.toLowerCase() + "; must tell the law"));
        // (0.3.9, gamefixes: homicide investigations) an officer with a murder case works it when nothing more pressing calls
        var murderCase = threat == null && (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) ? g.law.homicide.workedBy(n.id) : null;
        if (murderCase != null) s.add(new Score(Goal.CASE, 0.73f, "working the case of " + g.nameOf(murderCase.victim) + "'s killing (" + murderCase.stage.name().toLowerCase() + ")"));
        // a wanted player seen in town by someone who knows it: the police is told where (gamefixes)
        Npc tellWatch = threat == null ? tipFor(n) : null;
        if (tellWatch != null) s.add(new Score(Goal.TIP_OFF, 0.74f, String.format("saw %s (wanted) at (%.0f, %.0f); telling %s", g.player.name, n.tip.x(), n.tip.z(), tellWatch.name)));
        // something half-seen or heard (Stealth): a curious mind stops to look; past that, each looks into it their own
        // way (Investigation: a guard checks and searches, a bold farmhand peeks, a timid one calls out or fetches the
        // guard, a thief hides) - and keeps to that plan until it is settled
        var odd = ai.stealth.unresolved(n);
        if (n.investigation != null && threat == null) {
            Investigation v = n.investigation;
            // (0.2.9) at night, whatever they chose to do about it keeps them from their bed until it is done (a look
            // under way lost to sleep, so only hiding or fetching the guard was ever carried through after dark)
            double hrNow = g.state.hourOfDay();
            boolean dark = hrNow >= 21 || hrNow < 5.5;
            float urgency = dark || v.plan == Investigation.Plan.HIDE || v.plan == Investigation.Plan.FETCH_HELP ? 0.8f : n.combatant() ? 0.68f : 0.6f;
            s.add(new Score(Goal.INVESTIGATE, urgency, v.plan.name().toLowerCase().replace('_', ' ') + ": " + v.label() + String.format(" at (%.0f, %.0f) - %s", v.x, v.z, v.why)));
        } else if (odd != null && threat == null) {
            Stealth.Aware w = odd.getValue();
            String where = String.format("(%.0f, %.0f)", w.x, w.z);
            boolean heard = w.heardAt > w.seenAt;
            // (enough to keep anyone from their bed or their mischief until they have decided what to do about it)
            // (enough at night to keep anyone from their bed; by day a civilian weighs it against their work)
            double hr = g.state.hourOfDay();
            boolean nightNow = hr >= 21 || hr < 5.5;
            if (w.level >= Stealth.INVESTIGATING) s.add(new Score(Goal.INVESTIGATE, nightNow ? 0.8f : n.combatant() ? 0.66f : 0.46f, (heard ? "heard something at " : "glimpsed someone at ") + where + "; deciding what to do"));
            // (0.5.0) after dark a sound is looked toward before bed, not slept through (bedtime is 0.7)
            else s.add(new Score(Goal.LOOK, nightNow ? 0.72f : 0.56f, (heard ? "a sound from " : "a movement at ") + where));
        }
        if (threat == null && !n.hostileToPlayer && hasFood(n) && n.hp > n.maxHp() * 0.7f) {
            Actor injured = null; float nearest = 12;
            for (Actor actor : g.actors()) if (actor != n && (actor == g.player || actor instanceof Npc) && (actor.team == n.team || actor == g.player && ai.rumors.opinion(n) >= 0 && !g.law.wantedAnywhere(actor.id)) && actor.hp < actor.maxHp() * 0.6f && actor.alive && n.distTo(actor) < nearest && ai.canSee(n, actor)) { injured = actor; nearest = n.distTo(actor); }
            if (injured != null) { n.aidTarget = injured.id; s.add(new Score(Goal.AID, n.role == Npc.Role.MEDIC ? 0.76f : civilian ? 0.64f : 0.58f, "food to help " + injured.name + ", visibly wounded")); }
        }
        // a resident's day comes from their routine (dark.ai.CityLife)
        if (n.routine != null) { g.city.life.score(n, s, threat); s.add(new Score(Goal.WANDER, 0.1f, "nothing pressing")); }
        else {
            // someone with no routine of their own (a passer-by, a stranger in town): the plain needs and the weather
            if(threat==null && g.repairs.reportFor(n)!=null)s.add(new Score(Goal.REPORT_DAMAGE,n.role==Npc.Role.OFFICER?0.76f:0.63f,"reporting witnessed building damage"));
            if(threat==null && g.repairs.hasWork(n))s.add(new Score(Goal.WORK,0.72f,"committed repair work"));
            if (n.hunger > 0.45f) s.add(new Score(Goal.EAT, 0.25f + n.hunger * 0.6f, String.format("hunger %.0f%%", n.hunger * 100)));
            if (night && (plan != null || n.role != Npc.Role.GUARD && !n.combatant() && n.role != Npc.Role.THIEF)) s.add(new Score(Goal.SLEEP, 0.7f, "bedtime"));
            else if (n.fatigue > 0.8f) s.add(new Score(Goal.SLEEP, 0.55f, String.format("fatigue %.0f%%", n.fatigue * 100)));
            if (n.social > 0.55f && !n.combatant() && ai.partnerFor(n) != null && !wetVisit(ai.partnerFor(n))) s.add(new Score(Goal.SOCIALIZE, 0.2f + n.social * 0.45f, String.format("lonely (%.0f%%), %s nearby", n.social * 100, ai.partnerFor(n).name)));
            if (plan != null && threat == null) scheduled(n, plan, s);
            boolean onDuty = plan == null || plan == Schedule.Activity.WORK;
            if (n.watch()) s.add(new Score(Goal.PATROL, onDuty ? 0.5f : 0.21f, onDuty ? "on patrol duty" : "off duty"));
            // (0.3.8) a crate or a barrel of someone's goods with nobody watching: a crook breaks it open and helps himself
            if (threat == null && Smashing.crook(n) && !g.carrying.busy(n)) {
                if (n.smashTarget != 0) s.add(new Score(Goal.SMASH, 0.66f, "breaking open what I found; taking what's in it"));
                else {
                    rpg.objects.Breakable spoil = ai.smashing.spoil(n);
                    if (spoil != null) { n.smashTarget = spoil.id; n.smashTaken = 0; s.add(new Score(Goal.SMASH, n.role == Npc.Role.THIEF ? 0.63f : 0.56f, String.format("a %s of someone's goods at (%.0f, %.0f), unwatched", spoil.form.title.toLowerCase(), spoil.x, spoil.z))); }
                }
            }
            if (!ZonePolicy.routineAllowed(n, n.x, n.z) && threat == null && !g.carrying.busy(n)) s.add(new Score(Goal.RETURN, 0.57f, "leaving an unwelcome zone"));
            s.add(new Score(Goal.WANDER, 0.15f, "nothing pressing"));
        }
        // Visitors and off-shift residents share the weather response. Keep staffing and emergency tasks intact.
        boolean free=n.routine==null || n.routine.visitor!=null ||
                (!n.routine.onShift(g.state.hourOfDay()) && !n.routine.bedtime(g.state.hourOfDay()));
        if (free && threat==null && n.duty==null && n.hunt==null && !n.combatant() && !n.watch() && !g.carrying.busy(n)) {
            float rain=foul();
            boolean staying=n.goal==Goal.SHELTER;
            float threshold=plan==Schedule.Activity.WORK ? 0.75f : 0.45f;
            if (rain>(staying ? threshold-0.15f : threshold) && (staying || wetVisit(n)))
                s.add(new Score(Goal.SHELTER, Math.min(0.72f,0.45f+rain*0.25f), "taking shelter from the weather"));
        }
        tailBudget(n, s);
        // (0.4.5) a goal whose way kept failing is set aside a while; the day goes on with the rest of it
        if (!n.goalRest.isEmpty()) {
            n.goalRest.values().removeIf(t -> t <= g.time);
            s.removeIf(sc -> n.goalRest.containsKey(sc.goal) && !URGENT.contains(sc.goal));
            if (s.isEmpty()) s.add(new Score(Goal.WANDER, 0.15f, "nothing pressing"));
        }
        s.sort(Comparator.comparing(Score::value).reversed());
        // a little inertia: keep the current goal unless another beats it clearly
        Score best = s.get(0);
        // Safety decisions interrupt routine goals as soon as they outscore them.
        boolean urgent = best.goal == Goal.DUTY || best.goal == Goal.FIGHT || best.goal == Goal.FLEE || best.goal == Goal.INVESTIGATE || best.goal == Goal.FIRE_RESPONSE;
        if (!urgent) for (Score c : s) if (c.goal == n.goal && c.value >= best.value - 0.06f) { best = c; break; }
        n.scores.clear();
        for (int i = 0; i < Math.min(6, s.size()); i++) n.scores.add(String.format("%.2f %s - %s", s.get(i).value, s.get(i).goal, s.get(i).reason));
        if (best.goal != n.goal) {
            if (n.goal == Goal.SOCIALIZE) { n.socialPartner = 0; n.socialSide = 0; }
            g.state.commit("NpcGoal", n.id, 0, Places.jurisdiction(n.x, n.z), 0, n.goal + " -> " + best.goal + " (" + best.reason + ")");
            n.goal = best.goal;
            n.lastOutcome=""; // The prior errand's status must not describe a new one.
            n.goalSince = g.time;
            n.hasGoalPos = false;
            n.legs = null;
            n.tactic = null;
            resetJob(n);
            g.interact.cancel(n, "changed goal");
        }
        if (best.goal == Goal.FIGHT && threat != null) n.fightTarget = threat.id;
        n.goalReason = best.reason;
    }

    /** (0.4.5) How long (s) and how far (m) anyone keeps after the player short of a fight, and how long they then leave it. */
    /** (0.4.5) How long (s) someone tries to walk a damage report to its mender before sending word instead. */
    static final float REPORT_WALK = rpg.Tuning.f("ai.reportWalk", 60f);
    /** (0.4.5) Goals never set aside for a failing way (a fight, a flight, a report, a fire), and how long (s) one is. */
    static final java.util.Set<Goal> URGENT = java.util.EnumSet.of(Goal.DUTY, Goal.FIGHT, Goal.FLEE, Goal.HIDE, Goal.REPORT_CRIME, Goal.REPORT_DAMAGE, Goal.FIRE_RESPONSE, Goal.HELD, Goal.FOLLOW, Goal.SHELTER);
    static final float GOAL_REST = rpg.Tuning.f("ai.goalRest", 240f);
    static final int GOAL_FAILS = rpg.Tuning.i("ai.goalFails", 3);
    static final float TAIL_MAX = rpg.Tuning.f("ai.tailMax", 25f), TAIL_LEASH = rpg.Tuning.f("ai.tailLeash", 28f), TAIL_REST = rpg.Tuning.f("ai.tailRest", 150f);

    /** Whether a goal, as this one holds it, keeps them after the player without a fight (watching, a look, a lead, aid). */
    private boolean afterPlayer(Npc n, Goal goal) {
        long p = g.player.id;
        return switch (goal) {
            case WATCH -> n.watchTarget == p;
            case LOOK -> { var e = ai.stealth.unresolved(n); yield e != null && e.getKey() == p; }
            case INVESTIGATE -> n.investigation != null && n.investigation.subject == p || n.investigation == null && ai.stealth.unresolved(n) != null && ai.stealth.unresolved(n).getKey() == p;
            case AID -> n.aidTarget == p;
            default -> false;
        };
    }

    /**
     * (0.4.5, gamefixes: NPCs sometimes followed the player for way too long) the tail budget: keeping after the player
     * short of a fight - watching them, a look or a lead that is them, a helping hand - lasts at most TAIL_MAX seconds
     * and TAIL_LEASH metres from where it began; then it is let go (the police eased, the lead settled as nothing more than
     * curious) and none of it is taken up again for TAIL_REST seconds. A fight, an arrest, a hunt for the wanted, a
     * report and a companion's following are not tails and are never cut short by it.
     */
    private void tailBudget(Npc n, List<Score> s) {
        boolean tailing = afterPlayer(n, n.goal);
        if (!tailing) n.tailSince = -1;
        else {
            if (n.tailSince < 0) { n.tailSince = g.time; n.tailX = n.x; n.tailZ = n.z; }
            if (g.time - n.tailSince > TAIL_MAX || Math.hypot(n.x - n.tailX, n.z - n.tailZ) > TAIL_LEASH) {
                n.tailRestUntil = g.time + TAIL_REST;
                n.tailSince = -1;
                if (n.watchTarget == g.player.id) n.watchUntil = Math.min(n.watchUntil, g.time);
                if (n.investigation != null && n.investigation.subject == g.player.id) n.investigation = null;
                Stealth.Aware w = n.aware.get(g.player.id);
                if (w != null) { w.settledAt = g.time; w.level = Math.min(w.level, Stealth.CURIOUS); }
                if (n.aidTarget == g.player.id) n.aidTarget = 0;
                g.state.commit("NpcTailEnded", n.id, g.player.id, Places.jurisdiction(n.x, n.z), 0, n.goal + " let go");
            }
        }
        if (g.time < n.tailRestUntil) {
            s.removeIf(sc -> afterPlayer(n, sc.goal));
            if (s.isEmpty()) s.add(new Score(Goal.WANDER, 0.15f, "nothing pressing"));
        }
    }


    public static boolean canReport(Rpg game, Npc n, Memory m) {
        // An eyewitness can describe what they saw, never a rumour or a fight of their own.
        return m.pendingReport() && (m.witness==0 || m.witness==n.id) && m.subject!=n.id
                // Jim: 0 is "nobody seen doing it", and it's also "not fighting anybody". So nobody who found a body ever rang it in
                && (m.subject==0 || n.provokedBy!=m.subject && n.fightTarget!=m.subject && !game.ai.allies(n,game.actor(m.subject)))
                && game.city.roles.crew(n.id)==null;
    }

    private boolean fists(Memory m, Actor who) { return m != null && m.kind.equals("DISORDERLY") && who instanceof Npc && who.main() == null; }
    private Memory unreportedCrime(Npc n) {
        Memory first=null;
        for (Memory m:n.memories) if (g.time >= m.tryAgain && canReport(g,n,m)) {
            if ("MURDER".equals(m.kind)) return m;
            if (first==null || "ARMED_ASSAULT".equals(m.kind) && !"ARMED_ASSAULT".equals(first.kind)) first=m;
        }
        return first;
    }

    private String perceive(Npc n) {
        StringBuilder b = new StringBuilder();
        for (Actor a : g.actors()) {
            if (a == n || !a.alive || a.dummy) continue;
            if (!ai.canSee(n, a)) continue;
            if (b.length() > 0) b.append(", ");
            b.append(a.name).append(String.format(" %.0fm", n.distTo(a)));
            if (a.cs.phase != Actor.Combat.Phase.IDLE) b.append(" (attacking)");
            if (a == g.player && g.law.wantedAnywhere(a.id)) b.append(" (wanted)");
        }
        return b.length() == 0 ? "nobody in sight" : b.toString();
    }

    // ------------------------------------------------------------------ acting
    /**
     * Someone just spoke to them (a greeting, a word in passing): on an ordinary errand they stop where they are and turn
     * to the speaker for the moment the exchange lasts, rather than walking on mid-sentence. Anything pressing (a fight,
     * a fire, fear, an arrest) goes on regardless; a seated body only turns its head.
     */
    private boolean addressed(Npc n) {
        // in conversation with the player (the world runs on while they talk), the speaker stays and faces them
        if (g.ui != null && g.ui.dialogWith(n.id)) {
            // whatever they were about (an errand, a duty, a beat), the one talking with the player stays for it; only danger
            // (a fight, a threat, a fire) takes them away mid-sentence
            switch (n.goal) { case FIGHT, FLEE, HIDE, FIRE_RESPONSE, HELD -> { return false; } default -> { } }
            if (n.seatFurniture != 0 || Float.isFinite(n.seatX) || g.player.ragdoll != 0) return false;
            n.lookAt = g.player.id; n.lookUntil = g.time + 0.5;
            n.wantYaw = (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z));
            ai.desire(n, AiSystem.A_HOLD);
            return true;
        }
        if (n.lookAt == 0 || g.time >= n.lookUntil) return false;
        // Chris, David: in a line, or out with a glass, his ears work and so do his legs. This froze him till they stopped talking, and he lost his place every time
        if (g.city != null && (g.city.smart.counters.queued(n) || g.city.nightlife.out(n))) return false;
        switch (n.goal) { case IDLE, LOOK, WANDER, WORK, PATROL, HOME, SOCIALIZE, CITY -> { } default -> { return false; } }
        if (n.seatFurniture != 0 || Float.isFinite(n.seatX)) return false;
        Actor who = g.actor(n.lookAt);
        if (who == null || !who.alive || n.distTo(who) > 10) { n.lookUntil = -1; return false; }
        n.wantYaw = Actor.wrap((float) Math.atan2(-(who.x - n.x), -(who.z - n.z)) + (g.city == null ? 0 : g.city.banter.open(n)));   // David: talkin' folks stand open, Banter says which way
        if (g.time < n.stepTill && travel(n, n.stepX, n.y, n.stepZ, false, .12f)) n.stepTill = -1;
        if (g.time < n.stepTill) return true;
        ai.desire(n, AiSystem.A_HOLD);
        return true;
    }

    public void act(Npc n, float dt) {
        // a raised crossbow is requested again only while engaging a visible target; (0.3.7) it comes down as it went up,
        // not in a frame
        n.cs.aim = Math.max(0, n.cs.aim - dt * AIM_EASE);
        n.hunger = Math.min(1, n.hunger + dt * (float) g.minuteRate() / dark.item.CityItems.STARVE);   // by the clock, however fast that's running
        n.social = Math.min(1, n.social + (n.combatant() ? 0 : dt / 300f));
        { float m = dt * (float) g.minuteRate(); n.fatigue = n.asleep() ? Math.max(0, n.fatigue - m / dark.item.CityItems.SLEEPS) : Math.min(1, n.fatigue + m / dark.item.CityItems.TIRES); }
        n.sneaking = n.goal == Goal.STEAL;   // a thief at work creeps
        if (n.cs.staggered > 0) { ai.desire(n, AiSystem.A_IDLE); return; }
        // a leg gone: it cannot walk off (it lies where it fell, calling out)
        if (g.gore != null && g.gore.legs(n) < 0.2f) { ai.desire(n, AiSystem.A_IDLE); n.sneaking = true; if (n.speech == null && (n.id + (long) g.time) % 7 == 0) g.ai.say(n, "Help me..."); return; }
        if (addressed(n)) return;
        if (tactics.leave(n)) return;
        switch (n.goal) {
            case FIRE_RESPONSE -> {
                g.interact.cancel(n,"uncontrolled fire nearby");g.combat.setBlock(n,false);
                if(g.time-n.fireObservedAt>12)g.state.commit("FireResponse",n.id,0,n.homeJurisdiction,0,n.goalReason);
                if(n.observedFire!=null)g.city.life.motives.fire(n,n.distTo(n.observedFire.x(),n.observedFire.z()));
                goTo(n,n.fireEscapeX,n.fireEscapeZ,true,0.8f);n.lastOutcome=n.goalReason;
            }
            case HELD -> { if (n.duty != null && n.duty.kind == Duty.Kind.ESCORT) duty(n); else ai.desire(n, AiSystem.A_IDLE); }
            // (0.4.9, gamefixes: NPC AI must work fully - a carpenter "replanned" a blocked stroll all morning) a
            // blocked stroll clears its route in agentStuck; choose a fresh target on the next thought instead of
            // converting a failed route into an idle action that can strand the resident on that beat.
            case WANDER -> ai.desire(n, AiSystem.A_WANDER);
            case IDLE -> ai.desire(n, AiSystem.A_IDLE);
            case RETURN -> goTo(n, n.spawnX, n.spawnZ, false, 2f);
            case FOLLOW -> { if (n.companionOf != 0) companions.act(n); else ai.desire(n, AiSystem.A_IDLE); }
            case WORK -> work(n,dt);
            case PATROL -> patrol(n);
            case EAT -> eat(n);
            case CASE -> detective.work(n);
            case CITY -> g.city.life.act(n, dt);
            case HOME -> home(n);
            case SLEEP -> { if (g.city != null && g.city.life.tellyOff(n)) return; if (goTo(n, n.homeX, homeLevel(n), n.homeZ, false, 1.2f)) ai.desire(n, AiSystem.A_IDLE); }
            case SOCIALIZE -> socialize(n);
            case REPORT_CRIME -> report(n);
            case REPORT_DAMAGE -> {
                var report=g.repairs.reportFor(n);
                if(report==null){ai.desire(n,AiSystem.A_HOLD);n.nextThink=0;}
                // (0.4.5) one off in the world, or a way that will not be walked for a minute, is sent word instead
                else if(!report.recipient().loaded || g.time-n.goalSince>REPORT_WALK){g.repairs.sendWord(n,report.damage(),report.recipient());n.lastOutcome="sent word of the damage to "+report.recipient().name;n.nextThink=0;}
                else if(goTo(n, report.recipient().x, report.recipient().y, report.recipient().z,false,2.3f)){g.repairs.report(n,report.damage(),report.recipient());n.nextThink=0;}
            }
            case LOOK -> {
                Stealth.Aware w = lead(n); ai.desire(n, AiSystem.A_IDLE);
                if (w != null) n.wantYaw = (float) Math.atan2(-(w.x - n.x), -(w.z - n.z));
                // (0.3.9) a look is a look: a few seconds' turn toward it and it is let go, as a lead goes stale (a miner
                // stood half the working day facing a beast at the wood's edge that never came near enough to place)
                if (w != null && g.time - n.goalSince > LOOK_FOR) { w.settledAt = g.time; w.level = Math.min(w.level, Stealth.CURIOUS); n.nextThink = 0; }
            }
            case INVESTIGATE -> investigate(n);
            case SEARCH -> search(n);
            case DUTY -> duty(n);
            case FLEE -> {
                Actor t = ai.threatFor(n);
                if (t == null && n.fearOf != 0) { Actor f = g.actor(n.fearOf); if (f != null) { runFrom(n, f); return; } }
                if (t != null) { ai.target(n, t.body); ai.desire(n, AiSystem.A_FLEE); n.sneaking = false; if (n.speech == null && g.time - n.goalSince < 0.5) g.ai.say(n, t instanceof rpg.animal.Animal an ? beastCry(n, an) : "Stay away from me!"); }
                else ai.desire(n, AiSystem.A_IDLE);
            }
            case HIDE -> hide(n);
            case WATCH -> {
                Actor p = g.actor(n.watchTarget);
                boolean warning = p == g.player && g.city.armsWatch.warningInSight(n);
                if (p == null || !p.alive || !(warning || ai.canSee(n, p))) { ai.desire(n, AiSystem.A_HOLD); n.nextThink = 0; break; }
                n.wantYaw = (float) Math.atan2(-(p.x - n.x), -(p.z - n.z));
                if (n.distTo(p) > 5 && !g.law.onRoof(p)) goTo(n, p.x, p.y, p.z, false, 4.5f); else ai.desire(n, AiSystem.A_HOLD);
                if (n.speech == null && g.time - n.lastDialogAt > 8) {
                    boolean arms = g.time - n.armsAt < 45;
                    g.ai.say(n, g.law.onRoof(p) ? "Get down from that roof, now." : p.bloodied >= 0.25f && !ai.bloodExplained(n, p) && !(g.city != null && g.city.raids.armed(n)) ? "Is that blood? Are you hurt? What happened?"
                            : arms ? "Easy now. Keep it holstered." : "I've heard about you. Don't try anything.");
                    n.lastDialogAt = g.time;
                }
                n.lastOutcome = "watching " + p.name + (p.bloodied >= 0.25f ? "; visible blood, asking questions" : "");
            }
            case WARN -> warn(n);
            case TIP_OFF -> tipOff(n);
            case FIGHT -> fight(n, dt);
            case STEAL -> steal(n);
            case SMASH -> ai.smashing.act(n);
            case AID -> aid(n);
            case SHELTER -> { float[] roof = shelterFor(n);
                if (n.lastOutcome != null && (n.lastOutcome.startsWith("no traversable") || n.lastOutcome.startsWith("paused"))) { n.shelterX = n.homeX; n.shelterZ = n.homeZ; roof = new float[]{n.homeX, n.homeZ}; }
                if (goTo(n, roof[0], roof[1], false, 1.2f)) { ai.desire(n, AiSystem.A_IDLE); n.lastOutcome = "sheltering from the rain"; } }
            case WARM -> warm(n);
        }
    }

    static final float WARM_COLD = rpg.Tuning.f("ai.warmCold", 0.35f), WARM_REACH = rpg.Tuning.f("ai.warmReach", 30f), WARM_RING = rpg.Tuning.f("ai.warmRing", 1.9f);
    static final int WARM_ROOM = 6;
    /**
     * (0.5.1, gamefixes: systems interconnected - the cold and fire) A fire burning out of doors near someone with an hour
     * to themselves, when the air is cold (Breath.chill) or their clothes are soaked (Soak): its place, or null. A fire
     * with six round it already has no room.
     */
    public float[] warmFire(Npc n) {
        if (n.combatant() && !n.watch() || n.role == Npc.Role.THIEF) return null;
        float cold = Math.max(g.breath == null ? 0 : g.breath.chill(), Math.min(1, n.wet * 0.85f));
        if (cold < WARM_COLD || foul() > 0.45f) return null;
        float[] best = null; float bd = WARM_REACH;
        for (float[] f : ai.fires()) {
            float d = (float) Math.hypot(f[0] - n.x, f[1] - n.z);
            if (d >= bd || g.vox.skyLight((int) Math.floor(f[0]), (int) Math.floor(n.y) + 2, (int) Math.floor(f[1])) < 0.6f) continue;
            int round = 0;
            for (Npc o : g.npcs) if (o != n && o.alive && o.goal == Goal.WARM && Math.abs(o.warmX - f[0]) < 0.5f && Math.abs(o.warmZ - f[1]) < 0.5f) round++;
            if (round >= WARM_ROOM) continue;
            bd = d; best = f;
        }
        return best;
    }
    /** (0.5.1) To a place in the ring round the fire (each their own, by who they are), and stand there: the hands go out to it (AiSystem.carriage). */
    private void warm(Npc n) {
        boolean lit = false;
        for (float[] f : ai.fires()) if (Math.abs(f[0] - n.warmX) < 0.5f && Math.abs(f[1] - n.warmZ) < 0.5f) { lit = true; break; }
        if (!lit) { n.nextThink = 0; ai.desire(n, AiSystem.A_IDLE); n.lastOutcome = "the fire is out"; return; }
        double a = Stealth.phase(n.id) * Math.PI * 2;
        float sx = n.warmX + (float) Math.cos(a) * WARM_RING, sz = n.warmZ + (float) Math.sin(a) * WARM_RING;
        if (!standable(sx, sz)) { sx = n.warmX + (float) Math.cos(a + Math.PI) * WARM_RING; sz = n.warmZ + (float) Math.sin(a + Math.PI) * WARM_RING; }
        if (goTo(n, sx, sz, false, 0.7f)) {
            ai.desire(n, AiSystem.A_IDLE);
            n.wantYaw = (float) Math.atan2(-(n.warmX - n.x), -(n.warmZ - n.z));
            n.lastOutcome = "warming at the fire";
        }
    }


    /** A helpful neighbor spends real food to aid someone they can see; threats interrupt the work. */
    private void aid(Npc n) {
        Actor target = g.actor(n.aidTarget);
        if (target == null || !target.alive || target.hp >= target.maxHp() * 0.8f || !hasFood(n)) { n.nextThink = 0; ai.desire(n, AiSystem.A_IDLE); return; }
        if (!goTo(n, target.x, target.y, target.z, false, n.radius + target.radius + 0.5f)) return;
        n.wantYaw = (float) Math.atan2(-(target.x - n.x), -(target.z - n.z));
        n.reachX = target.x; n.reachY = target.chestY(); n.reachZ = target.z;
        if (target == g.player) { offer(n); return; }
        if (g.time > n.busyUntil && g.time >= n.lootUntil) { n.lootStarted = g.time; n.lootUntil = g.time + 0.9; g.ai.say(n, "Here, eat something. It'll help."); }
        if (g.time < n.lootStarted + 0.6 || n.lastLootAt >= n.lootStarted) return;
        n.lastLootAt = g.time; n.busyUntil = g.time + 4;
        for (ItemStack food : n.inv.stacks()) if (food.def.heal > 0) {
            n.takeItems(food.def, 1); g.state.burn(food.def, 1);
            float before = target.hp; target.hp = Math.min(target.maxHp(), target.hp + food.def.heal);
            g.state.commit("AidGiven", n.id, target.id, Places.jurisdiction(n.x, n.z), 0, food.def.name + ": " + (target.hp - before) + " HP"); break;
        }
    }

    /**
     * To the player, help is an offer (gamefixes): the NPC holds the food out and the player chooses. Nothing changes
     * hands until they accept; then the very item moves from the NPC's pack to theirs (theirs now, honestly come by).
     * A refusal is taken at its word for a while.
     */
    private void offer(Npc n) {
        if (g.ui == null || g.ui.open() != null || g.time < n.offerAgain) return;
        ItemStack food = null;
        for (ItemStack s : n.inv.stacks()) if (s.def.heal > 0 && !s.stolen) { food = s; break; }
        if (food == null) { n.aidTarget = 0; n.nextThink = 0; ai.desire(n, AiSystem.A_IDLE); return; }
        n.offerAgain = g.time + 60;
        rpg.item.ItemDef what = food.def;
        String line = n.role == Npc.Role.MEDIC ? "Here, get something in you. It'll help." : "You look like you need this more than I do.";
        g.ai.say(n, line);
        Dialog d = new Dialog(n.name, n.name + " holds out " + (what.name.endsWith("s") ? "some" : "AEIOU".indexOf(what.name.charAt(0)) >= 0 ? "an" : "a") + " " + what.name.toLowerCase() + ". \"" + line + "\"");
        d.npc = n.id; d.offer = new ItemStack(what, 1);
        long req = g.state.newRequestId();
        g.state.commit(req, "ItemOffered", n.id, g.player.id, Places.jurisdiction(n.x, n.z), 0, what.name);
        d.closeChoice("Accept", () -> {
            if (!n.alive || n.distTo(g.player) > 4 || !n.has(what, 1)) { g.chat.warn(n.name + " no longer has it to give."); return; }
            if (!g.player.canStore(new ItemStack(what, 1))) { g.chat.warn("You have no room for the " + what.name.toLowerCase() + "."); return; }
            for (ItemStack s : n.takeItems(what, 1)) { s.owner = g.player.id; s.stolen = false; if (!g.player.store(s)) g.objects.drop(s, g.player.x, g.player.y + 0.05f, g.player.z); }
            g.ui.received(what);
            g.ai.say(n, "Take care of yourself.");
            n.aidTarget = 0; n.busyUntil = g.time + 4; n.nextThink = 0;
            g.state.commit(g.state.newRequestId(), "OfferAccepted", g.player.id, n.id, Places.jurisdiction(n.x, n.z), 0, what.name);
        });
        d.closeChoice("Decline", () -> {
            g.ai.say(n, "Suit yourself. Offer's there if you change your mind.");
            n.aidTarget = 0; n.offerAgain = g.time + 240; n.nextThink = 0;
            g.state.commit(g.state.newRequestId(), "OfferDeclined", g.player.id, n.id, Places.jurisdiction(n.x, n.z), 0, what.name);
        });
        g.ui.dialog(d);
    }

    /** (0.5.1) refused lifts before a body out of reach is left, and for how long. */
    static final int LIFT_TRIES = 5;
    static final double LIFT_REST = 300;

    /**
     * Heads somewhere through the engine's routes; true once there. A long trip is walked leg by leg through the map's
     * runtime surface portals (each leg a short search for the engine); the inspector shows the current leg.
     */
    boolean rangedPosition(Npc n,Actor target,boolean visible){return tactics.move(n,target,visible);}
    /** Violence nearer than this is run from rather than hidden from; a hiding place nearer than HIDE_BLOWN to what is feared, in its plain view, is no hiding place; a hide chosen against a threat that has since moved HIDE_STALE is chosen again (m). */
    static final float DANGER_CLOSE = 10, HIDE_BLOWN = 7, HIDE_STALE = 5, HIDE_ROOM = 14;
    /** How far round its mark an archer goes for a line clear of its own side (radians). */
    static final float FRESH_ANGLE = 0.9f;
    /** How fast a crossbow comes up to the shoulder and down again (the share of the way per second). */
    public static final float AIM_EASE = 5;
    /** (0.4.6) How far (m) above the ground beneath them a person stands to be allowed a ladder down whatever they are about. */
    static final float LADDER_ALOFT = rpg.Tuning.f("ai.ladderAloft", 3.5f);
    public static boolean canUseLadders(Npc n){
        // (0.4.6, gamefixes: NPC AI must work 100% - someone whose duty took them up a ladder stood aloft for the rest of
        // the day, their next errand not allowed the ladder down) anyone up above the ground a storey
        // or more, where a ladder may be the only way down, may take it
        if(n.y>rpg.world.Ground.at(n.x,n.z)+LADDER_ALOFT)return true;
        // (0.4.8, gamefixes: NPCs could not complete their daily tasks - people stood all morning down in a basement, their
        // walk home not allowed the ladder up out of it) and so may anyone a storey or more below it
        if(n.y<rpg.world.Ground.at(n.x,n.z)-LADDER_ALOFT)return true;
        return n.watch() || n.goal==Goal.FIGHT || n.goal==Goal.WORK && (n.profession==Profession.CARPENTER || n.role==Npc.Role.WORKER) || Places.OUTSIDE.equals(Places.jurisdiction(n.x,n.z));
    }
    boolean goTo(Npc n,float x,float z,boolean run,float within){
        // (0.4.4) their post on its own floor (upstairs posts were sought on the ground below them)
        return goTo(n,x,Float.isFinite(n.postY) && x==n.postX && z==n.postZ?n.postY:Float.NaN,z,run,within);
    }
    /** A walk (or a run) to a point, for systems outside the brain (the city's routines): true once within reach. */
    public boolean travel(Npc n, float x, float y, float z, boolean run, float within) { return goTo(n, x, y, z, run, within); }
    /**
     * Howard: near a waypoint isn't past it. Told about the next one from the wrong side of a lamp post, they'd overshoot,
     * then turn round and go back the other side of it. Near will do once there's a straight way on, or somebody's stood on it.
     */
    private boolean passed(Npc n, float[] p) {
        if (n.legAt + 1 >= n.legs.length || n.held > 0.4f || Math.hypot(n.x - p[0], n.z - p[1]) < 0.6) return true;
        float[] q = Waypoints.point(n.legs[n.legAt + 1]); if (q.length < 3 || p.length < 3 || Math.abs(q[2] - n.y) > 0.65f) return true;
        return straight(n, q);
    }
    /** The route goes in steps like a staircase. Nobody walks like that: if the one after next is straight ahead, that's where he's going. */
    private boolean further(Npc n) {
        if (n.legAt + 1 >= n.legs.length || n.onLadder) return false;
        float[] p = Waypoints.point(n.legs[n.legAt]), q = Waypoints.point(n.legs[n.legAt + 1]);
        if (q.length < 3 || p.length < 3 || Math.abs(q[2] - n.y) > 0.1f || Math.abs(p[2] - n.y) > 0.1f || Math.hypot(q[0] - n.x, q[1] - n.z) > 14 || !straight(n, q)) return false;
        // no cutting the corner over the road to save two steps
        if (!n.routeBook.rushed) for (int i = 0, m = (int) Math.ceil(Math.hypot(q[0] - n.x, q[1] - n.z) * 2); i <= m; i++) if (g.vox.navigation.roadAt((int) Math.floor(n.x + (q[0] - n.x) * i / m), Math.round(q[2]), (int) Math.floor(n.z + (q[1] - n.z) * i / m))) return false;
        return true;
    }
    /** What looking for a straight way costs, for the checks. */
    public static long lookNs, looks;
    private boolean straight(Npc n, float[] q) {
        double dx = q[0] - n.x, dz = q[1] - n.z, l = Math.hypot(dx, dz); if (l < 0.1) return true;
        long at = System.nanoTime(); try {
        float ox = (float) (-dz / l) * 0.32f, oz = (float) (dx / l) * 0.32f; var nav = g.vox.navigation;
        return nav.validLeg(n.x + ox, q[2], n.z + oz, q[0] + ox, q[2], q[1] + oz, d -> true) && nav.validLeg(n.x - ox, q[2], n.z - oz, q[0] - ox, q[2], q[1] - oz, d -> true);
        } finally { lookNs += System.nanoTime() - at; looks++; }
    }
    /** No time for the pavement: running for it, after somebody, or on a call. */
    private static boolean urgent(Npc n) {
        if (n.fightTarget != 0 || n.hunt != null || n.goal == Goal.FIGHT || n.goal == Goal.FLEE || n.goal == Goal.HIDE || n.goal == Goal.FOLLOW || n.goal == Goal.AID) return true;
        return n.duty != null && switch (n.duty.kind) { case RESPOND, PURSUE, APPREHEND, TREAT, CORDON, STANDOFF -> true; default -> n.duty.run; };
    }
    boolean goTo(Npc n, float x, float targetY, float z, boolean run, float within) {
        // (0.3.9, gamefixes: people ride, and fight from the saddle) in the saddle every errand is ridden: the mount is
        // reined toward the place (Riding.npcControls) and the rider is there when the mount is
        if (n.riding != 0) {
            var ride = g.riding.of(n);
            if (ride == null || ride.mounting()) return false;
            float d = (float) Math.hypot(ride.mount.x - x, ride.mount.z - z);
            boolean there = d < within + ride.mount.radius + 0.4f;
            n.rideToX = there ? Float.NaN : x; n.rideToZ = z;
            return there;
        }
        // Chris: that's your bartender. Time she wasn't trying to get there doesn't count as time she got nowhere
        if (g.time - n.askedAt > 3) { n.stallX = -1e6f; n.nearTX = Float.NaN; } n.askedAt = g.time;
        // (0.4.6, gamefixes: AI spun round counters and stood "on the way" by them) a spot already found to be as close as the
        // body gets (a place before a counter a pew's end keeps a hand short of) stays reached while the body stays where it
        // stopped: it was called reached for one moment, then sought again for two seconds of pressing into the pew, over
        // and over, so a routine or an errand there never began
        if (Math.hypot(n.nearTX - x, n.nearTZ - z) < 0.6f && Math.hypot(n.x - n.nearPX, n.z - n.nearPZ) < 0.6f && (!Float.isFinite(targetY) || Math.abs(n.y - targetY) < 1.2f)) {
            // somebody was stood in the way and now they're not? Then it isn't as close as it gets, is it
            if (g.time - n.nearAt < 5 || Math.hypot(n.x - x, n.z - z) <= within || !straight(n, new float[]{x, z, Float.isFinite(targetY) ? targetY : n.y})) { ai.desire(n, AiSystem.A_HOLD); n.legs = null; n.hasGoalPos = false; return true; }
            n.nearTX = Float.NaN; n.stallX = -1e6f;
        }
        if (g.time < n.backTill) { if (steppingBack(n)) return false; n.backTill = 0; n.legs = null; n.hasGoalPos = false; }
        final float askedX = x, askedZ = z;
        final boolean floorGiven = Float.isFinite(targetY);
        // (0.5.2) a place found out of reach before is sought at the open ground found beside it
        // (0.5.2) a place found reachable only at its own ground's height is sought there (from part way down a stair, at the
        // walker's height, it was put on the wall beside it)
        if (!floorGiven && Float.isFinite(n.besideY) && Math.hypot(n.besideFromX - x, n.besideFromZ - z) < 0.5f) targetY = n.besideY;
        // Dispatch can send an officer beyond their normal beat. The exception
        // applies only to the active assignment's destination.
        boolean dispatched = n.goal == Goal.DUTY && n.duty != null && n.duty.until >= g.time
                && n.duty.x == x && n.duty.z == z || ZonePolicy.assigned(g, n);
        if (!dispatched && !n.errand && !ZonePolicy.routineAllowed(n, x, z) && n.goal != Goal.REPORT_CRIME && n.goal != Goal.REPORT_DAMAGE && n.goal != Goal.FLEE && n.goal != Goal.HIDE) {
            // not his patch and nobody sent him. He goes home, and whoever asked can see that he did
            x = n.spawnX; z = n.spawnZ; n.offPatch = g.time; n.lastOutcome = "off their patch, heading back";
        }
        if(!Float.isFinite(targetY) && Math.hypot(n.x-x,n.z-z)<=within){n.stallX=-1e6f;ai.desire(n,AiSystem.A_HOLD);n.legs=null;n.hasGoalPos=false;if(stillOnTheWay(n))n.lastOutcome="arrived";return true;}
        // An interaction targets the near ground beside a solid object, not its roof.
        // (0.5.0) on a floor given as well as one sought at the walker's own height: a bed sought on its own storey was
        // aimed at the bed itself, and no way ended inside it
        // (0.5.0, gamefixes: a game hunter come down off the hill made for the top of his lodge's wall, and the chapel folk
        // for their cottage roofs) a place with no floor given, sought by someone on the open ground, is sought at the
        // ground's height there - not at the walker's own, which over a lower house is its roof
        float seekY=n.y;
        if(!Float.isFinite(targetY)){
            float here=rpg.world.WorldMap.standY(n.x,n.z),there=rpg.world.WorldMap.standY(x,z);
            if(Float.isFinite(here) && Float.isFinite(there) && Math.abs(n.y-here)<=1.5f && Math.abs(there-n.y)>1.5f)seekY=there;
        }
        final float aim=Float.isFinite(targetY)?targetY:seekY;
        if(!g.vox.navigation.validPoint(x,aim,z,d->!d.locked || d.keeps(n.id))){
            float best=Float.MAX_VALUE,bx=x,bz=z;
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){
                float px=(float)Math.floor(x)+dx+.5f,pz=(float)Math.floor(z)+dz+.5f;
                if(Math.hypot(px-x,pz-z)>within+.15f || !g.vox.navigation.validPoint(px,aim,pz,d->!d.locked || d.keeps(n.id)))continue;
                float distance=(float)Math.hypot(px-n.x,pz-n.z);if(distance<best){best=distance;bx=px;bz=pz;}
            }within=Math.max(.15f,within-(float)Math.hypot(bx-x,bz-z));x=bx;z=bz;
        }
        float surface=g.vox.navigation.standY(x,aim,z);
        // (0.4.6, gamefixes: NPCs stood all morning on the way to a church up the hill) a place more than a storey's climb
        // above or below the body was sought at the body's own height, found nothing to stand on there, and the errand stood
        // "looking for supported ground" for ever: such a place is taken at its own ground's height
        float bodyLevel=seekY;
        if(!Float.isFinite(surface) && !Float.isFinite(targetY)){float top=rpg.world.WorldMap.standY(x,z);if(Float.isFinite(top)){bodyLevel=top;surface=g.vox.navigation.standY(x,top,z);}}
        // (0.4.1) a spot with nothing to stand on at its own floor - a bed, furniture before a hearth (since 0.4.0 not floor to
        // walk on) - is reached from the nearest standable cell beside it on that floor. The column's nearest standable cell
        // was the roof above it: everyone going to bed walked for the roof and found no way up
        float level=Float.isFinite(targetY)?targetY:bodyLevel;
        if(!Float.isFinite(surface) || Math.abs(surface-level)>1.2f){
            float targetLevel=level;
            float best=Float.MAX_VALUE,bx=x,bz=z,by=Float.NaN;
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){
                float px=(float)Math.floor(x)+dx+.5f,pz=(float)Math.floor(z)+dz+.5f;
                float sy=g.vox.navigation.standY(px,targetLevel,pz);
                if(!Float.isFinite(sy) || Math.abs(sy-targetLevel)>1.2f || Math.hypot(px-x,pz-z)>within+1.6f)continue;
                float distance=(float)Math.hypot(px-x,pz-z);if(distance<best){best=distance;bx=px;bz=pz;by=sy;}
            }
            if (Float.isFinite(by)) {
                // 'best' ranks candidates by their distance from the resident.
                // Only the local offset from the requested point adjusts reach.
                float detour = (float) Math.hypot(bx - x, bz - z);
                within = Math.max(0.3f, within - detour);
                x = bx; z = bz; surface = by; targetY = targetLevel;
            }
        }
        // (0.3.3) a spot with nothing to stand on (a grave's stone, a block of furniture) is reached from beside it
        if(!Float.isFinite(surface) && Math.hypot(n.x-x,n.z-z)<=Math.max(within+0.9f,1.8f)){ai.desire(n,AiSystem.A_HOLD);n.legs=null;n.hasGoalPos=false;return true;}
        if(!Float.isFinite(surface)){ai.desire(n,AiSystem.A_HOLD);n.lastOutcome="looking for supported ground";return false;}
        if (Math.hypot(n.x - x, n.z - z) <= within && (!Float.isFinite(targetY) || Math.abs(n.y-targetY)<1.2f)) { n.stallX=-1e6f;n.routeBook.success(g.vox,g.time,x,n.y,z);n.failStreak=0;if(stillOnTheWay(n))n.lastOutcome="arrived";ai.desire(n, AiSystem.A_HOLD); n.legs = null; n.hasGoalPos = false; return true; }
        if(n.navRevision!=g.vox.navigationRevision) {
            n.navRevision=g.vox.navigationRevision;
            if(n.legs!=null && n.hasGoalPos && !g.vox.navigation.validPoint(n.gx,n.goalY,n.gz,d->!d.locked || d.keeps(n.id) || d.key!=null && n.has(d.key,1))) {n.legs=null;n.hasGoalPos=false;}
        }
        n.routeBook.seed(n,g);n.routeBook.readBlocked(n,g.state.minutes,g.time);
        if(g.time<n.navPauseUntil && Math.hypot(n.legsX-x,n.legsZ-z)<1 && Math.abs(n.legsY-surface)<1){ai.desire(n,AiSystem.A_HOLD);
            // (0.4.6, gamefixes: AI spun in circles) a look about from the heading the pause began with - taken from the
            // heading of the moment, it pushed the body on round and round for as long as the pause lasted
            if(g.time-n.pauseYawAt>0.5){n.pauseYaw=n.yaw;}n.pauseYawAt=g.time;
            n.wantYaw=n.pauseYaw+(float)Math.sin(g.time*1.2)*.35f;n.lastOutcome="paused to reconsider a blocked route";return false;}
        // (0.3.3) the pause is over: on the way again (the word of it lingered on someone walking their route for minutes)
        if(n.lastOutcome!=null && n.lastOutcome.startsWith("paused"))n.lastOutcome="on the way";
        // (0.5.0, gamefixes: companions got stuck following) a way to someone moving is kept while it still leads near
        // them: re-planned for every half metre the leader stepped, a follower spent most ticks standing for its turn at
        // the search and the rest re-starting a route it had barely begun
        // a bodyguard's got the same problem, and people shooting at him
        float replan = n.companionOf != 0 && n.goal == Goal.FOLLOW || n.tactic != null && n.tactic.kind == CombatTactics.Kind.GUARD ? Math.max(.5f, Math.min(3f, (float) Math.hypot(n.x - x, n.z - z) * 0.3f)) : .5f;
        // (0.5.0) the floor of this place found the last time, where the first one sought led nowhere
        if(!Float.isFinite(targetY) && Math.hypot(n.floorAltX-x,n.floorAltZ-z)<0.5f)surface=n.floorAltY;
        if (n.legs == null || Math.hypot(n.legsX-x,n.legsZ-z)>replan || Math.abs(n.legsY-surface)>.5f) {
            java.util.function.Predicate<rpg.objects.Door> permission=d->(!d.locked||d.keeps(n.id)||d.key!=null&&n.has(d.key,1)) && (g.city==null || !g.city.raids.shut(n,d));
            // (0.4.6) stalled twice on this place: the way worked out cell by cell, in short legs, not handed over whole
            boolean fine = n.stuckGoalCount >= 2 && Math.hypot(n.stuckGoalX - x, n.stuckGoalZ - z) < 1.0f;
            boolean rush=run || urgent(n);n.routeBook.rushed=rush;
            n.legs=fine?null:n.routeBook.recall(n,x,surface,z,g.vox,g.time,permission);
            double[] wait=n.legs==null && g.city!=null && g.city.raids.on(n)?routeWait.computeIfAbsent(n.id,k->new double[]{g.time,0,0}):null;
            if(n.legs==null){
                // (0.4.0) the tick's search time spent: stand a moment, plan next tick
                if(!g.vox.navigation.mayRoute(g.state.tick) && !(wait!=null && firstUp(n))){if(wait!=null)wait[1]++;ai.desire(n,AiSystem.A_HOLD);return false;}
                // (0.5.0, gamefixes: a guard stood the morning out on the lip of a terrace) a body held up on the edge
                // of a step - its own cell open air, the block beside it under its heel - had no cell to plan from, and every
                // way failed: the way is planned from the floor beside it that it stands on
                float sx=n.x,sy=n.y,sz=n.z;
                if(!g.vox.navigation.validPoint(sx,sy,sz,permission)){
                    float bd=Float.MAX_VALUE;
                    for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                        float cx=(float)Math.floor(n.x)+dx+.5f,cz=(float)Math.floor(n.z)+dz+.5f,cy=g.vox.navigation.standY(cx,n.y,cz);
                        if(!Float.isFinite(cy) || cy>n.y+0.6f || cy<n.y-1.2f || !g.vox.navigation.validPoint(cx,cy,cz,permission))continue;
                        float d=(float)Math.hypot(cx-n.x,cz-n.z);if(d<bd){bd=d;sx=cx;sy=cy;sz=cz;}
                    }
                }
                g.vox.navigation.road=rush?1:RuntimeNavigation.ROAD;
                // Hoodie: a long way's worked out over a few frames, unless he's in a hurry: then we all wait for him
                if(n.plan==null || !n.plan.fits(sx,sy,sz,x,surface,z,fine))n.plan=g.vox.navigation.plan(sx,sy,sz,x,surface,z,permission,canUseLadders(n),n.id,n.routeBook,g.time,fine);
                if(!n.plan.run(rush?Integer.MAX_VALUE:PLAN_SLICE)){g.vox.navigation.road=1;spentBy(n);if(wait!=null)wait[2]++;ai.desire(n,AiSystem.A_HOLD);return false;}
                n.legs=n.plan.legs;n.plan=null;
                // (0.5.0, gamefixes: a blacksmith stood all morning on his way to the bank) no floor given, and no way
                // to the one found: the column's other floors are tried - the bank's hall under its roof, sunk into the slope,
                // where the roof had been sought - before the errand is called blocked
                if(n.legs==null && !Float.isFinite(targetY)){
                    int tries=0;
                    for(int dy=1;dy<=10 && n.legs==null && tries<3;dy++)for(int sign=-1;sign<=1 && n.legs==null && tries<3;sign+=2){
                        float alt=g.vox.navigation.standY(x,surface+sign*dy,z);
                        if(!Float.isFinite(alt) || Math.abs(alt-surface)<1.5f || !g.vox.navigation.validPoint(x,alt,z,permission))continue;
                        tries++;
                        int[] way=g.vox.navigation.route(sx,sy,sz,x,alt,z,permission,canUseLadders(n),n.id,n.routeBook,g.time,fine);
                        if(way!=null){n.legs=way;surface=alt;n.floorAltX=x;n.floorAltZ=z;n.floorAltY=alt;}
                    }
                }
                // (0.5.2, found by the whole-world probe: the keeper of a harbour beacon stood all afternoon on her
                // spiral stair) a place sought from part way up a stair was aimed at the walker's own height, and the search
                // for a standing spot there put it on the top of the wall beside the door below: no way reached that. The
                // place itself, at its own ground's height, is tried once more - the very place asked, so whoever sent them
                // finds them where they meant; and only a place given with no floor of its own (a first cut went to open ground a few cells off, and the mortician, sent to a
                // graveyard plot that way, buried nothing). Once a place, the dearest search there is being one that fails.
                boolean samePlace=Math.hypot(n.besideFromX-askedX,n.besideFromZ-askedZ)<0.5f;
                if(n.legs==null && !floorGiven && !samePlace){
                    n.besideFromX=askedX;n.besideFromZ=askedZ;n.besideY=Float.NaN;
                    float py=rpg.world.WorldMap.standY(askedX,askedZ);
                    float floor=Float.isFinite(py)?g.vox.navigation.standY(askedX,py,askedZ):Float.NaN;
                    if(Float.isFinite(floor) && Math.abs(floor-surface)>1.2f && g.vox.navigation.validPoint(askedX,floor,askedZ,permission)){
                        int[] way=g.vox.navigation.route(sx,sy,sz,askedX,floor,askedZ,permission,canUseLadders(n),n.id,n.routeBook,g.time,fine);
                        if(way!=null){n.legs=way;x=askedX;z=askedZ;surface=floor;n.besideY=floor;}
                    }
                }
                g.vox.navigation.road=1;
                spentBy(n);
                if(n.legs!=null)n.failStreak=0;
            }
            if(wait!=null){routeWait.remove(n.id);if(g.time-wait[0]>.5)System.out.printf("    (route) %s asked %.1f s ago, %s: no budget %.0f times, half done %.0f times; biggest search lately: %s%n",n.name,g.time-wait[0],n.legs==null?"no way":"got it",wait[1],wait[2],hog);}
            // (0.4.2, gamefixes: the stutter - a goal no route reaches was searched for again every two seconds, a fifth
            // of a second each time) the same goal failing again waits longer each time: 2, 4, 8 ... 64 seconds
            if(n.legs==null){boolean same=Math.hypot(n.failX-x,n.failZ-z)<1.5f;n.failStreak=same?Math.min(5,n.failStreak+1):0;n.failX=x;n.failZ=z;
                n.legsX=x;n.legsY=surface;n.legsZ=z;n.gx=x;n.goalY=surface;n.gz=z;n.routeBook.begin(n,x,surface,z,new int[0],g.time);n.navPauseUntil=Math.max(Math.min(g.time+2,n.routeBook.failed(n,g.time)),g.time+2*(1<<n.failStreak));ai.desire(n,AiSystem.A_HOLD);n.lastOutcome="no traversable route; looking for another way";n.noRoutes++;
                // (0.5.0, found by WeeklyLifeTest: the coastal fisherman wandered whole shifts) a work site no way reaches is
                // set aside, not the work: the islet's rocks put her whole shift by, with the beach and the lake open to her
                boolean site=false;
                if(n.goal==Goal.WORK && n.failStreak>=GOAL_FAILS)for(var node:g.objects.nodes)if(Math.hypot(node.x-askedX,node.z-askedZ)<3){n.unreachable.put(node.id,g.time+GOAL_REST*4);site=true;}
                if(site){n.failStreak=0;n.nextThink=0;n.lastOutcome="no way to that spot; trying another";}
                else if (n.failStreak >= GOAL_FAILS && !URGENT.contains(n.goal) && n.goal != Goal.SLEEP) {
                    // CITY covers work, errands and leisure together. A failed destination
                    // must not suppress the resident's entire schedule for several minutes.
                    double rest = n.goal == Goal.CITY ? 12 + 8 * Stealth.phase(n.id) : GOAL_REST;
                    n.goalRest.put(n.goal, g.time + rest);
                    if (n.goal == Goal.CITY) n.navPauseUntil = Math.min(n.navPauseUntil, g.time + rest);
                    n.failStreak = 0;
                    n.nextThink = 0;
                    n.lastOutcome = "no way there; leaving it for now";
                    g.state.commit("NpcGoalSetAside", n.id, 0, Places.jurisdiction(n.x, n.z), 0,
                            n.goal + " (no way to " + Math.round(x) + ", " + Math.round(z) + ")");
                }
                return false;}
            n.routeBook.begin(n,x,surface,z,n.legs,g.time);
            n.legAt=0;n.legsX=x;n.legsY=surface;n.legsZ=z;
            n.navPauseUntil=0;   // the sulk was about the last place. he'd stand there with a perfectly good way to this one till it ran out
            // (0.3.3) a way found: whatever was said of the last one failing is over
            if(n.lastOutcome!=null && (n.lastOutcome.startsWith("paused") || n.lastOutcome.startsWith("no traversable") || n.lastOutcome.startsWith("no headway")))n.lastOutcome="on the way";
        }
        float tx = x, tz = z, routeY=surface;
        while (n.legAt < n.legs.length) {
            float[] p = Waypoints.point(n.legs[n.legAt]);
            if (Math.hypot(n.x - p[0], n.z - p[1]) < 1.8 && (p.length<3 || Math.abs(n.y-p[2])<.65) && passed(n, p)) { n.legAt++; n.aimAt = 0; continue; }
            if (g.time >= n.aimAt) { n.aimAt = g.time + .25; if (further(n)) { n.legAt++; n.aimAt = 0; continue; } }
            tx = p[0]; tz = p[1];routeY=p.length>2?p[2]:surface;
            // (0.4.7, gamefixes: hostiles could not climb to high ground) a run of rungs straight up or down a ladder is one
            // leg: the body's own steering climbs it; a rung in mid-air as a goal is no place to stand
            int rungs = n.legAt;
            for (int k = n.legAt + 1; k < n.legs.length; k++) {
                float[] q = Waypoints.point(n.legs[k]);
                if (q.length < 3 || Math.abs(q[0] - tx) > 0.1f || Math.abs(q[1] - tz) > 0.1f) break;
                rungs = k;
            }
            // and through to the landing it comes out on: the rungs are climbed on the way there, not stopped on
            if (rungs > n.legAt) {
                int to = Math.min(rungs + 1, n.legs.length - 1);
                float[] q = Waypoints.point(n.legs[to]);
                n.legAt = to; tx = q[0]; tz = q[1]; routeY = q.length > 2 ? q[2] : surface;
            }
            break;
        }
        float ty=routeY;
        if (!n.hasGoalPos || Math.hypot(n.gx - tx, n.gz - tz) > 0.4 || Math.abs(n.goalY-ty)>.4f) {
            n.gx = tx; n.gz = tz; n.hasGoalPos = true;
            n.goalY=ty;
            if(Float.isFinite(n.goalY))g.game.commands().agentGoal(n.agent,tx,n.goalY,tz);
        }
        // (0.3.0, gamefixes: townsfolk stood about doing nothing) progress is watched: a body that has come no closer to
        // where it is going for several seconds is as close as it will get when it is near (a counter, a post, a spot
        // inside furniture) - the errand goes ahead from there - and, far off, it gives up that route and plans afresh
        // (0.3.3, gamefixes: NPC pathfinding in and out of buildings) progress is the body getting somewhere, not only
        // the crow's-flight distance shrinking: a route out through a back door, round a wall or down a street that
        // first leads away from the goal was being thrown out as "no headway" every six seconds and planned afresh, over
        // and over (2,766 times in a six-hour morning). A body that has covered ground along its legs is on its way;
        // one pacing on the spot or pressed into a wall (moving less than a metre and a quarter) is not.
        float left = (float) Math.hypot(n.x - x, n.z - z);
        if (Math.hypot(n.stallX - x, n.stallZ - z) > 0.6f) { n.stallX = x; n.stallZ = z; n.stallBest = left; n.stallSince = g.time; n.stallPX = n.x; n.stallPZ = n.z; n.stallPY = n.y; }
        // (0.4.7, gamefixes: hostiles could not climb to high ground) a climb up or down a ladder is headway: the rungs
        // carry the body no closer across the ground, and a climber was called stalled halfway up and turned back down
        else if (left < n.stallBest - 0.25f || Math.hypot(n.x - n.stallPX, n.z - n.stallPZ) > 1.25f || Math.abs(n.y - n.stallPY) > 0.6f) { n.stallBest = Math.min(n.stallBest, left); n.stallSince = g.time; n.stallPX = n.x; n.stallPZ = n.z; n.stallPY = n.y; }
        // (0.4.6) held up a moment where the next waypoint is a step away (a drop, a tread, a door's sill): the step is
        // taken at once, not after the long wait for a new way
        else if (g.time - n.stallSince > NUDGE_AFTER && g.time > n.nudgeAt && Float.isFinite(ty) && stepToward(n, tx, ty, tz) != null) {
            float[] st = stepToward(n, tx, ty, tz);
            n.nudgeAt = g.time + NUDGE_REST; n.stallSince = g.time;
            nudge(n, st[0], st[1], st[2], "next step");
            return false;
        }
        // (0.3.3) at arm's length of a spot that cannot quite be reached (a grave plot, a counter, a spot in furniture) two
        // seconds of no headway is enough to call it there; far off, six before a new way is looked for
        else if (g.time - n.stallSince > (left <= Math.max(within + 2.2f, 3.2f) ? 2.0 : STALL)) {
            n.stallSince = g.time; n.stallPX = n.x; n.stallPZ = n.z; n.stallPY = n.y;
            // (0.4.7) never on a ladder: a climber within reach of the landing is not there until off the rungs
            if (left <= Math.max(within + 2.2f, 3.2f) && (!Float.isFinite(targetY) || Math.abs(n.y - targetY) < 1.2f) && !n.onLadder) {
                ai.desire(n, AiSystem.A_HOLD); n.legs = null; n.hasGoalPos = false;
                n.nearAt = g.time; n.nearTX = askedX; n.nearTZ = askedZ; n.nearPX = n.x; n.nearPZ = n.z;
                n.lastOutcome = "as close as I can get"; return true;
            }
            // (0.4.6, gamefixes: NPC AI still got stuck - a household stood all day on its stair, a step from
            // the floor below the route dropped them onto) the next waypoint is in reach - beside, a step up or a drop of a
            // storey down - and free: the body takes the step there (as a person would hop down or scramble up), once in a while
            if (g.time > n.nudgeAt && Float.isFinite(ty) && Math.hypot(tx - n.x, tz - n.z) < NUDGE_REACH && Math.abs(ty - n.y) <= 3.5f
                    && g.vox.navigation.validPoint(tx, ty, tz, d -> !d.locked || d.keeps(n.id)) && !crowded(n, tx, ty, tz)) {
                n.nudgeAt = g.time + NUDGE_REST;
                nudge(n, tx, ty, tz, "next waypoint");
                n.lastOutcome = "on the way"; return false;
            }
            // (0.4.6) the same near place stalled on again and again (a way the body's own steering will not take): out of
            // the player's sight, the body is set there - as it would have got there by the way it could not find
            if (Math.hypot(n.stuckGoalX - x, n.stuckGoalZ - z) < 1.0f) n.stuckGoalCount++; else { n.stuckGoalX = x; n.stuckGoalZ = z; n.stuckGoalCount = 1; }
            // (0.4.8, gamefixes: NPCs still could not complete their daily tasks) however far off, a way stalled on five times over
            // (a ledge it dropped from, a cut it cannot climb out of) is given up for the place itself, unseen
            if ((n.stuckGoalCount >= 3 && left < 14 || n.stuckGoalCount >= rpg.Tuning.i("ai.stuckFarTries", 5)) && Float.isFinite(surface) && !inView(n, x, surface, z) && !crowded(n, x, surface, z)
                    && g.vox.navigation.validPoint(x, surface, z, d -> !d.locked || d.keeps(n.id))) {
                n.stuckGoalCount = 0;
                nudge(n, x, surface, z, "given up on the way");
                n.lastOutcome = "on the way"; return false;
            }
            n.legs = null; n.hasGoalPos = false; n.lastOutcome = "no headway; finding another way"; n.stalls++;
        }
        ai.desire(n, run ? ai.pace(n, x, z, within) : AiSystem.A_GOTO);
        return false;
    }
    /** (0.4.6) How near (m) a stalled body's next waypoint must be for it to take the step there, and how often (s) it may. */
    static final float NUDGE_REACH = rpg.Tuning.f("ai.nudgeReach", 1.9f);
    /** (0.4.7) How near a door (m) a stalled body counts as in its doorway (a level step through is taken). */
    static final float DOORWAY_REACH = rpg.Tuning.f("ai.doorwayReach", 1.6f);
    static final double NUDGE_REST = rpg.Tuning.f("ai.nudgeRest", 3f), NUDGE_AFTER = rpg.Tuning.f("ai.nudgeAfter", 0.8f);
    /** Where people get moved on in one go, and where they'd have been if nobody was looking: the same place twice is the map's fault. */
    public static final java.util.Map<String, int[]> NUDGED = new java.util.TreeMap<>();
    /**
     * Howard: the only way anybody gets put anywhere while they're up and about. Nobody watching, he's just there. Anybody
     * watching, he steps back and has another go at it like a person. True if he was moved.
     */
    boolean nudge(Npc n, float x, float y, float z, String why) {
        boolean seen = inView(n, x, y, z);
        NUDGED.computeIfAbsent(String.format("%s near %d,%d", why, Math.round(n.x / 2) * 2, Math.round(n.z / 2) * 2), k -> new int[2])[seen ? 1 : 0]++;
        if (seen) { stepBack(n, x, z); return false; }
        n.nudges++; g.teleport(n, x, y, z); return true;
    }
    /** Either end of it: gone from where you're looking is as bad as popping up there. */
    public boolean inView(Npc n, float x, float y, float z) { return seenByPlayer(n) || spotSeen(x, y + 0.3f, z) || spotSeen(x, y + 1.6f, z) || filmed(n.x, n.y + 1.2f, n.z) || filmed(x, y + 1.2f, z); }
    /** Hoodie: a film camera's somebody watching too. {eye, what it's pointed at}; there's none in a normal game. */
    private boolean filmed(float x, float y, float z) {
        float[] c = g.reviewCam; if (c == null) return false;
        float dx = x - c[0], dy = y - c[1], dz = z - c[2], lx = c[3] - c[0], ly = c[4] - c[1], lz = c[5] - c[2], d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), l = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        return d < SEEN_TO && (d < 1 || (dx * lx + dy * ly + dz * lz) / (d * Math.max(1e-3f, l)) > .55f) && g.vox.sight(c[0], c[1], c[2], x, y, z);
    }
    private boolean spotSeen(float x, float y, float z) {
        var p = g.player; if (p == null || !p.alive) return false;
        float dx = x - p.x, dz = z - p.z, d = (float) Math.hypot(dx, dz), fx = (float) -Math.sin(g.controller.camYaw), fz = (float) -Math.cos(g.controller.camYaw);
        return d <= SEEN_TO && (d <= 3 || (dx * fx + dz * fz) / d >= 0.2f) && g.vox.sight(p.x, p.eyeY(), p.z, x, y, z);
    }
    /** Cells of a long walk worked out in one frame. */
    /** Todd: six of them stood four seconds outside the station with an order and no route. Who asked when, and what for they waited. */
    private final java.util.Map<Long,double[]> routeWait=new java.util.HashMap<>();
    /** One of them a tick, whatever the rest of town wants. They're about to put a door in, somebody else can wait for his sandwich. */
    private long raidTick=-1;
    private boolean firstUp(Npc n){if(raidTick==g.state.tick)return false;raidTick=g.state.tick;return true;}
    private String hog="nobody";private long hogCost;private double hogAt=-99;
    private void spentBy(Npc n){
        long c=g.vox.navigation.spent(g.state.tick);if(g.time-hogAt>5)hogCost=0;
        if(c>hogCost){hogCost=c;hogAt=g.time;hog=n.name+", "+c+" at "+String.format("%.1f",g.time)+", "+(n.duty!=null?n.duty.why:n.goal)+", from "+(int)n.x+","+(int)n.z+(n.legs==null?", no way there":"");}
    }
    private static final int PLAN_SLICE=rpg.Tuning.i("nav.planSlice",400);
    /** How far off somebody jumping a yard still catches the eye (m). */
    static final float SEEN_TO = rpg.Tuning.f("ai.seenTo", 120f);
    /** Back and to one side, the other side next time, wherever there's floor and nobody stood on it. */
    private void stepBack(Npc n, float tx, float tz) {
        double way = Math.atan2(n.x - tx, n.z - tz); int side = n.backs++ % 2 == 0 ? 1 : -1;
        for (double turn : new double[]{.5, 0, 1.1, -.5, -1.1, 1.57, -1.57}) for (float far : new float[]{1.3f, .8f}) {
            float x = n.x + (float) Math.sin(way + turn * side) * far, z = n.z + (float) Math.cos(way + turn * side) * far, y = g.vox.navigation.standY(x, n.y, z);
            if (!Float.isFinite(y) || Math.abs(y - n.y) > 0.6f || !g.vox.navigation.validPoint(x, y, z, d -> !d.locked || d.keeps(n.id)) || crowded(n, x, y, z) || !g.vox.sight(n.x, n.y + 0.9f, n.z, x, y + 0.9f, z)) continue;
            n.backX = x; n.backY = y; n.backZ = z; n.backTill = g.time + 1.6; n.legs = null; n.hasGoalPos = false; return;
        }
        n.legs = null; n.hasGoalPos = false;   // boxed in. a new way from here, then
    }
    private boolean steppingBack(Npc n) {
        if (Math.hypot(n.x - n.backX, n.z - n.backZ) < 0.3f) return false;
        if (!n.hasGoalPos || n.gx != n.backX || n.gz != n.backZ) { n.gx = n.backX; n.gz = n.backZ; n.goalY = n.backY; n.hasGoalPos = true; g.game.commands().agentGoal(n.agent, n.backX, n.backY, n.backZ); }
        n.stallSince = g.time; ai.desire(n, AiSystem.A_GOTO); return true;
    }
    /** (0.4.6) Whether the player could see a person now (near, in front, a clear line). */
    boolean seenByPlayer(Npc n) {
        var p = g.player;
        if (p == null || !p.alive) return false;
        float dx = n.x - p.x, dz = n.z - p.z, d = (float) Math.hypot(dx, dz);
        if (d > SEEN_TO) return false;
        float fx = (float) -Math.sin(g.controller.camYaw), fz = (float) -Math.cos(g.controller.camYaw);
        if (d > 3 && (dx * fx + dz * fz) / d < 0.2f) return false;
        return g.vox.sight(p.x, p.eyeY(), p.z, n.x, n.eyeY(), n.z);
    }
    /**
     * (0.4.6) The step a body held up short of its way can take: the waypoint itself when it is a step away (a drop, a
     * tread, a sill), else the floor one cell on toward it when that is a level up or down (out of a hole, onto a kerb).
     */
    private float[] stepToward(Npc n, float tx, float ty, float tz) {
        java.util.function.Predicate<rpg.objects.Door> may = d -> !d.locked || d.keeps(n.id);
        if (Math.hypot(tx - n.x, tz - n.z) < NUDGE_REACH && Math.abs(ty - n.y) >= 0.5f && Math.abs(ty - n.y) <= 3.5f && g.vox.navigation.validPoint(tx, ty, tz, may) && !crowded(n, tx, ty, tz))
            return new float[]{tx, ty, tz};
        float dx = tx - n.x, dz = tz - n.z, l = (float) Math.hypot(dx, dz);
        if (l < 0.5f) return null;
        float ax = (float) Math.floor(n.x + dx / l * 1.0f) + 0.5f, az = (float) Math.floor(n.z + dz / l * 1.0f) + 0.5f;
        if ((int) Math.floor(ax) == (int) Math.floor(n.x) && (int) Math.floor(az) == (int) Math.floor(n.z)) return null;
        float ay = g.vox.navigation.standY(ax, n.y, az);
        // (0.4.7: a scholar stood pinned all morning in a monastery's doorway by its open leaf) in a doorway the step on is
        // taken on the level too - through the frame, to the floor one cell on - where nothing stands between
        boolean doorway = false;
        for (var o : g.objects.near(n.x, n.z, DOORWAY_REACH)) if (o instanceof rpg.objects.Door) { doorway = true; break; }
        boolean level = Float.isFinite(ay) && Math.abs(ay - n.y) < 0.5f;
        if (level && !(doorway && g.vox.sight(n.x, n.y + 1.2f, n.z, ax, ay + 1.2f, az))) return null;
        if (!Float.isFinite(ay) || Math.abs(ay - n.y) > 1.2f || !g.vox.navigation.validPoint(ax, ay, az, may) || crowded(n, ax, ay, az)) return null;
        // the head clear over the step taken (never through a ceiling)
        if (g.vox.solid((int) Math.floor(ax), (int) Math.floor(Math.max(ay, n.y)) + 2, (int) Math.floor(az)) && ay > n.y) return null;
        return new float[]{ax, ay, az};
    }

    /** Whether someone else stands at a point. */
    private boolean crowded(Npc n, float x, float y, float z) {
        for (Actor o : g.actors()) if (o != n && o.alive && Math.abs(o.y - y) < 1.5f && Math.hypot(o.x - x, o.z - z) < 0.7f) return true;
        return false;
    }

    /**
     * (0.3.2, gamefixes: aggressive optimization that keeps the experience) AI level of detail: someone far from the player
     * and about ordinary business re-decides less often - up to a third as often past 80 m - and anyone near, fighting,
     * fleeing, reacting or on watch duty at full rate. Their day is the same day (the plan and the world do not change with
     * distance); only how often the choice is weighed again does. The player never sees the difference: a decision is a
     * second or two later where nobody is watching.
     */
    double thinkLod(Npc n) {
        if (n.goal == Goal.FIGHT || n.goal == Goal.FLEE || n.goal == Goal.INVESTIGATE || n.goal == Goal.REPORT_CRIME || n.reacting || n.watch()) return 1;
        float d = n.distTo(g.player);
        return d < 40 ? 1 : 1 + Math.min(2, (d - 40) / 20f);
    }

    /** (0.4.6) How foul the weather is, 0..: rain, and hail, snow, a sandstorm, a blizzard's drift, a gale. */
    private float foul() {
        var wx = g.timeSystem.weather;
        return Math.max(Math.max(wx.rain, wx.snow * 0.7f), Math.max(Math.max(wx.hail * 1.2f, wx.sand), Math.max(wx.drift * 0.6f, (wx.wind - 1) * 0.8f)));
    }
    /** (0.5.0) Whether going over to someone means going out into weather foul enough to send folk indoors. */
    private boolean wetVisit(Actor friend) {
        return foul() > 0.45f && g.vox.skyLight((int) Math.floor(friend.x), (int) Math.floor(friend.y) + 1, (int) Math.floor(friend.z)) > 0.9f;
    }

    /**
     * (0.5.1) The killing in their own town that keeps someone in after dark, or null: one they saw or heard of in the
     * last day, while it is dark (from the evening to the morning). The police and those who live by violence are not kept in.
     */
    public Memory uneasy(Npc n) {
        double h = g.state.hourOfDay();
        if (h >= 6 && h < 18.5) return null;
        return dread(n);
    }
    /** (0.5.1) The killing in their own town in the last day that someone (not the police, a fighter or a thief) knows of, or null. */
    public Memory dread(Npc n) {
        if (n.combatant() || n.watch() || n.role == Npc.Role.THIEF) return null;
        for (Memory m : n.memories) if (m.kind.equals("MURDER") && g.state.minutes - m.minutes < UNEASY_MINUTES && m.victim != n.id
                && m.jurisdiction != null && m.jurisdiction.equals(n.homeJurisdiction)) return m;
        return null;
    }
    static final float UNEASY_MINUTES = rpg.Tuning.f("ai.uneasyMinutes", 1440f);

    /** Whether the town's diner would serve this person now: open, and something on the bar they can pay for. */
    /** (0.3.9) Past this, m, an errand is too far to make in the middle of a shift; and the hunger that makes it anyway. */
    static final float FAR_SHIFT = 70, FAR_SHIFT_HUNGER = 0.8f;
    /**
     * (0.5.2) Whether what someone last said of their errand is still "on the way" to it (or blocked on it): come to the
     * place, it was left saying so as they stood there, and read as stuck (the whole-world probe's harbour vagrants).
     */
    private static boolean stillOnTheWay(Npc n) {
        String o = n.lastOutcome;
        return o != null && (o.startsWith("on the way") || o.contains("blocked") || o.contains("no traversable") || o.startsWith("paused"));
    }

    /**
     * (0.3.2) The plan's activity as a score: work (left to the duty scores), a meal (the diner when it serves, else food in
     * hand), the market, worship, an evening at the diner, a visit or a stroll, time at home, sleep (above). Values sit
     * between routine wants and anything urgent, so a hunger, a crime or a fire still wins.
     */
    private void scheduled(Npc n, Schedule.Activity plan, List<Score> s) {
        String day = g.state.weekdayName();
        // (0.5.1, gamefixes: systems interconnected - the law's news and the day's round) a city that has had a killing
        // keeps in after dark: whoever knows of it (seen, or heard by rumor) gives up the evening out for home
        Memory dread = (plan == Schedule.Activity.BAR || plan == Schedule.Activity.VISIT || plan == Schedule.Activity.LEISURE) ? uneasy(n) : null;
        if (dread != null) { s.add(new Score(Goal.HOME, 0.5f, day + ": keeping in after dark (" + (dread.victim != 0 ? g.nameOf(dread.victim) + " killed" : "a killing") + ")")); return; }
        switch (plan) {
            case MEAL -> {
                if (n.hunger > 0.15f) s.add(new Score(Goal.EAT, 0.52f, day + ": mealtime"));
                else s.add(new Score(Goal.HOME, 0.42f, day + ": mealtime at home"));
            }
            case MARKET -> s.add(new Score(Goal.WANDER, 0.4f, day + ": errands about town"));
            case VISIT, LEISURE, BAR -> {
                Npc friend = ai.partnerFor(n);
                float[] fire = warmFire(n);
                if (fire != null) { n.warmX = fire[0]; n.warmZ = fire[1]; s.add(new Score(Goal.WARM, plan == Schedule.Activity.VISIT ? 0.49f : 0.47f, day + ": warming at a fire out of the cold")); return; }
                // (0.5.0, gamefixes: a harbour vagrant stood in her doorway all morning, out to a friend in the rain and back in
                // out of it, once a second) no visit out to someone standing in foul weather, and no stroll in it: an hour in
                if (friend != null && !n.combatant() && !wetVisit(friend)) s.add(new Score(Goal.SOCIALIZE, plan == Schedule.Activity.VISIT ? 0.48f : 0.4f, day + ": " + (plan == Schedule.Activity.VISIT ? "visiting " : "passing the time with ") + friend.name));
                else if (foul() > 0.45f) s.add(new Score(Goal.HOME, 0.4f, day + ": an hour indoors out of the weather"));
                else s.add(new Score(Goal.WANDER, 0.34f, day + ": a stroll"));
            }
            case MORNING, CHORES, REST -> s.add(new Score(Goal.HOME, plan == Schedule.Activity.REST ? 0.45f : 0.43f, day + ": " + (plan == Schedule.Activity.MORNING ? "getting up" : plan == Schedule.Activity.REST ? "resting at home" : "chores at home")));
            default -> { }
        }
    }

    /**
     * (0.3.3, gamefixes: everyone performing their duties) out of the rain under the nearest roof - a porch, a shop, a
     * bus shelter, an overhang - not home across the city: a worker walked two hours home in every downpour and back
     * again. Home when it is near (or nothing nearer is to be had). Looked for once in a while, from where they stand.
     */
    private float[] shelterFor(Npc n) {
        if (g.time - n.shelterAt < 120 && Math.hypot(n.shelterX - n.x, n.shelterZ - n.z) < 40) return new float[]{n.shelterX, n.shelterZ};
        n.shelterAt = g.time;
        float bx = n.homeX, bz = n.homeZ, best = (float) Math.hypot(n.homeX - n.x, n.homeZ - n.z) - 12;   // home is worth a few metres more
        for (int r = 2; r <= 30 && best > r; r += 2)
            for (int k = 0; k < r * 3; k++) {
                double a = k * Math.PI * 2 / (r * 3);
                float x = (float) Math.floor(n.x + Math.cos(a) * r) + 0.5f, z = (float) Math.floor(n.z + Math.sin(a) * r) + 0.5f;
                if (g.vox.skyLight((int) Math.floor(x), rpg.world.Ground.cell((int) Math.floor(x), (int) Math.floor(z)) + 1, (int) Math.floor(z)) > 0.35f) continue;
                if (!standable(x, z) || !g.vox.navigation.validPoint(x, n.y, z, d -> !d.locked || d.keeps(n.id))) continue;
                if (r < best) { best = r; bx = x; bz = z; }
                break;
            }
        n.shelterX = bx; n.shelterZ = bz;
        return new float[]{bx, bz};
    }

    /** Home: to their bed's room, and the chores or the rest there (a little about the room, not stock still). */
    /**
     * (0.4.7, gamefixes: people pull out a chair and sit at home, sit on a bench) a free seat near a point on the same
     * floor - a chair at a table first, then a bench, a stool, an armchair, a settee - within reach, or null.
     */
    public rpg.objects.Furniture seatNear(Npc n, float x, float y, float z, float reach, boolean chairsFirst) {
        rpg.objects.Furniture best = null; float bd = Float.MAX_VALUE;
        for (var o : g.objects.near(x, z, reach)) {
            if (!(o instanceof rpg.objects.Furniture f) || !f.seat() || !f.exists() || f.taken(g, n.id) || seating.broken(f) || seating.refused(n, f) || Math.abs(f.floor - y) > 1.2f) continue;
            float d = (float) Math.hypot(f.x - x, f.z - z);
            if (d > reach) continue;
            if (chairsFirst && f.kind == rpg.objects.Furniture.Kind.CHAIR) d -= 3;
            if (d < bd && g.vox.sight(x, y + 1, z, f.x, f.floor + 0.8f, f.z)) { bd = d; best = f; }
        }
        return best;
    }

    /**
     * (0.5.0, gamefixes: churchgoers stood all evening outside the church, "paused to reconsider a blocked
     * route") the height a home is sought at: its bed's own floor, else the ground under it. Sought at the walker's own
     * height - from a chapel three metres up the hill, from a stair - the home's column gave its roof, and no way led there.
     */
    static float homeLevel(Npc n) { return Float.isFinite(n.homeY) ? n.homeY : rpg.world.WorldMap.standY(n.homeX, n.homeZ); }

    private void home(Npc n) {
        // (0.4.7) a meal or a rest at home is taken sitting: a chair drawn out at the table, else whatever seat is to hand
        Schedule.Activity sitPlan = Schedule.now(n, g.state.weekday(), g.state.hourOfDay());
        if ((sitPlan == Schedule.Activity.MEAL || sitPlan == Schedule.Activity.REST) && (n.id + (long) (g.state.minutes / 20)) % 3 != 0) {
            rpg.objects.Furniture seat = n.seatFurniture != 0 && g.objects.get(n.seatFurniture) instanceof rpg.objects.Furniture held ? held : seatNear(n, n.homeX, n.y, n.homeZ, HOME_SEAT_REACH, true);
            if (seat != null && seating.sitOn(n, seat)) { n.lastOutcome = sitPlan == Schedule.Activity.MEAL ? "a meal at the table" : "sitting a while at home"; return; }
        }
        // a little about the room (a step one way and another between chores), but only to a spot of floor it can stand on
        // from its bed's side - never the far side of a counter or a wall that happens to lie within the step
        float ox = (float) Math.sin(g.state.minutes / 11.0 + n.id) * 1.2f, oz = (float) Math.cos(g.state.minutes / 13.0 + n.id) * 0.8f;
        float hx = n.homeX + ox, hz = n.homeZ + oz;
        if (!g.vox.navigation.validPoint(hx, n.y, hz, d -> !d.locked || d.keeps(n.id)) || !g.vox.sight(n.homeX, n.y + 1, n.homeZ, hx, n.y + 1, hz)) { hx = n.homeX; hz = n.homeZ; }
        boolean there = goTo(n, hx, homeLevel(n), hz, false, 1.4f);
        if (there) ai.desire(n, AiSystem.A_IDLE);
        Schedule.Activity plan = Schedule.now(n, g.state.weekday(), g.state.hourOfDay());
        // (0.4.8) a walk home that is held up says so (a stalled route read "chores at home" forty metres from home)
        if (!there && n.lastOutcome != null && (n.lastOutcome.startsWith("paused") || n.lastOutcome.contains("blocked") || n.lastOutcome.startsWith("looking"))) return;
        n.lastOutcome = plan == Schedule.Activity.MORNING ? "getting up and dressed" : plan == Schedule.Activity.REST ? "resting at home" : plan == Schedule.Activity.MEAL ? "a meal at home" : "chores at home";
        // (0.3.3) one meal at mealtime, not one every frame of it (a grower ate a whole basket of apples at the table)
        if (plan == Schedule.Activity.MEAL && n.hunger > 0.15f || n.hunger > 0.5f) {
            for (var grid : n.grids()) for (ItemStack st : grid.stacks()) if (st.def.heal > 0 && st.def != Items.ALE) {
                n.takeItems(st.def, 1); g.state.burn(st.def, 1); n.hunger = 0; g.state.commit("NpcAte", n.id, 0, Places.jurisdiction(n.x, n.z), 0, st.def.name + " at home"); return;
            }
        }
    }

    /** (0.3.0) Seconds without coming closer before an errand's walk is taken as arrived (near) or re-planned (far). */
    static final double STALL = 6;

    /** The strongest thing it is aware of but cannot place for certain. */
    /** (0.3.9) How long a turn to look at something half-seen lasts, s. */
    static final double LOOK_FOR = 8;
    private Stealth.Aware lead(Npc n) { var e = ai.stealth.unresolved(n); return e == null ? null : e.getValue(); }

    // ------------------------------------------------------------------ investigating (each in their own way)
    /** The plan for something noticed, from who they are and how it feels: night, dark, violence, company. */
    private Investigation choose(Npc n, long subject, Stealth.Aware w) {
        Investigation.Stimulus st = g.time - n.violenceHeardAt < 4 ? Investigation.Stimulus.VIOLENCE : w.seenAt >= w.heardAt ? Investigation.Stimulus.GLIMPSE : Investigation.Stimulus.SOUND;
        Investigation v = new Investigation(subject, w.x, w.z, st, g.time);
        v.y = w.y;
        double hour = g.state.hourOfDay();
        boolean night = hour >= 21 || hour < 5.5;
        boolean dark = ai.stealth.light(w.x, rpg.world.Ground.at(w.x, w.z) + 1, w.z) < 0.25f;
        int company = 0;
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && o.goal != Goal.SLEEP && o.distTo(n) < 8 && bystander(o)) company++;
        // (0.2.9, gamefixes: people did not look into the sounds they heard - the night alone put nearly every townsman
        // under the line, and they all hid or stood calling) the dark weighs on them, but less than it did
        float c = ai.bravery(n) - (night ? 0.2f : 0) - (dark ? 0.1f : 0) - (st == Investigation.Stimulus.VIOLENCE ? 0.25f : 0) + Math.min(0.16f, company * 0.08f) + (g.time < n.vigilantUntil ? 0.05f : 0);
        v.courage = c;
        StringBuilder why = new StringBuilder(String.format("courage %.2f", c));
        if (night) why.append(", night"); if (dark) why.append(", dark there"); if (st == Investigation.Stimulus.VIOLENCE) why.append(", sounds of violence"); if (company > 0) why.append(", not alone");
        v.why = why.toString();
        switch (n.role) {
            case THIEF, FENCE -> v.plan = Investigation.Plan.HIDE;                 // it might be the law: slip away
            case MUGGER, THUG -> v.plan = Investigation.Plan.CONFRONT;
            case GUARD, OFFICER -> v.plan = Investigation.Plan.SEARCH;
            default -> {
                if (c >= 0.35f) v.plan = night || dark ? Investigation.Plan.PEEK : Investigation.Plan.CHECK;
                else if (c >= 0.1f) v.plan = Investigation.Plan.CALL_OUT;
                else v.plan = ai.guardFor(n) != null ? Investigation.Plan.FETCH_HELP : Investigation.Plan.HIDE;
            }
        }
        g.state.commit("InvestigationPlanned", n.id, subject, Places.jurisdiction(n.x, n.z), 0, v.plan + " (" + v.why + ")");
        return v;
    }

    /** How long the first moment of noticing lasts before they act (the quick react quicker). */
    private double reactTime(Npc n) { return 0.5 + (1 - ai.bravery(n)) * 0.8; }

    /** The line called out into the dark. */
    private String callLine(Npc n, Investigation v) {
        double hour = g.state.hourOfDay();
        boolean night = hour >= 21 || hour < 5.5;
        return switch (n.role) {
            case GUARD, OFFICER -> night ? "Who goes there? Show yourself!" : "You there! Step out where I can see you.";
            case MUGGER, THUG -> "Come out, coward!";
            default -> v.courage < 0.3f ? "H-hello? Who's there?" : "Hello? Is someone there?";
        };
    }

    /** What they say when it is settled. */
    private String settleLine(Npc n, Investigation v) {
        boolean law = n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER;
        double hour = g.state.hourOfDay();
        boolean night = hour >= 21 || hour < 5.5;
        if (v.plan == Investigation.Plan.HIDE) return n.role == Npc.Role.THIEF ? "..." : "I think it's gone.";
        if (law) {
            String[] l = night ? new String[]{"Nothing. Stay sharp.", "Nobody out here but us.", "Clear. Too bloody dark to be sure.", "Could've been anything. Moving on."}
                    : new String[]{"All clear.", "Nothing here.", "Whatever it was, it's gone.", "Clear this side.", "Checked it. Nothing."};
            return l[(int) Math.floorMod(n.id + (long) (g.time / 15), (long) l.length)];
        }
        if (n.combatant()) return "Hmph. Nobody.";
        return switch ((int) (n.id % 3)) { case 0 -> "Must have been the wind."; case 1 -> "Just a cat, I hope."; default -> "Hm. Nothing there."; };
    }

    /**
     * Looking into it (gamefixes): the plan carried through, stage by stage - noticing, calling out, going to look or
     * creeping close enough to peek, looking round, searching nearby, fetching the guard, or hiding - and every new
     * sound moves the spot (and a second one can change a timid mind to fetching help).
     */
    private void investigate(Npc n) {
        Stealth.Aware w = lead(n);
        var odd = ai.stealth.unresolved(n);
        Investigation v = n.investigation;
        if (v == null) {
            if (w == null) { ai.desire(n, AiSystem.A_IDLE); n.nextThink = Math.min(n.nextThink, g.time + 0.2); return; }
            v = n.investigation = choose(n, odd.getKey(), w);
        }
        // Continue the original lead, not whichever unrelated sound happens to rank highest now.
        w = n.aware.get(v.subject);
        double patience = v.stimulus == Investigation.Stimulus.VIOLENCE || v.plan == Investigation.Plan.HIDE ? 50 : 20;
        if (g.time - v.startedAt > patience) v.stage(Investigation.Stage.DONE, g.time);
        // A nearby figure identified in clear sight settles an ordinary glimpse or footstep, rather than a full search.
        Actor identified = g.actor(v.subject);
        Memory charge = identified == null ? null : n.crimeKnown(identified.id);
        if (v.stimulus != Investigation.Stimulus.VIOLENCE && w != null && w.exposure >= Stealth.CLEAR && w.seenAt >= w.heardAt
                && (identified instanceof Npc person && !person.hostileToPlayer && !person.sneaking
                    // (0.3.6, gamefixes: NPC routines) the player plainly in view, close, not creeping and not wanted here,
                    // is as plainly harmless: townsfolk looked into an idle player all morning instead of getting on with it
                    || identified == g.player && !g.player.sneaking && g.law.bounty(g.player.id, n.homeJurisdiction) <= 0)
                // (0.3.7) after dark a figure is only made out near: they come close enough to see a face before it is settled
                && n.distTo(identified) < (g.state.hourOfDay() >= 21 || g.state.hourOfDay() < 5.5 ? 3.8f : 6)
                && (charge == null || charge.settled)) v.stage(Investigation.Stage.DONE, g.time);
        // a fresh clue moves the spot; heard again, a timid plan gives way to fetching help
        if (w != null && Math.max(w.heardAt, w.seenAt) > v.lastClue + 0.05) {
            v.x = w.x; v.y = w.y; v.z = w.z; v.lastClue = Math.max(w.heardAt, w.seenAt); v.repeats++;
            if (v.repeats == 2 && (v.plan == Investigation.Plan.CALL_OUT || v.plan == Investigation.Plan.PEEK) && ai.guardFor(n) != null && !n.combatant() && !tight(n)) {
                v.plan = Investigation.Plan.FETCH_HELP; v.why += ", heard it again"; v.stage(Investigation.Stage.FETCHING, g.time);
                { String line = ai.fresh(n, "There it is again. I'm getting an officer.", "No, I'm calling somebody.", "That's it, I'm telling the police."); if (line != null) ai.say(n, line); }
            }
        }
        double t = v.inStage(g.time);
        float toward = (float) Math.atan2(-(v.x - n.x), -(v.z - n.z));
        boolean law = n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER;
        double hour = g.state.hourOfDay();
        boolean night = hour >= 21 || hour < 5.5;
        n.lastOutcome = v.label();
        switch (v.stage) {
            case NOTICED -> {
                ai.desire(n, AiSystem.A_HOLD);
                n.wantYaw = toward;
                if (t < reactTime(n)) return;
                switch (v.plan) {
                    case HIDE -> v.stage(Investigation.Stage.HIDING, g.time);
                    case FETCH_HELP -> { if (tight(n)) { v.stage(Investigation.Stage.HIDING, g.time); return; } g.ai.say(n, v.courage < 0.1f ? "I'm not going over there. Police!" : "I'd better call the police."); v.stage(Investigation.Stage.FETCHING, g.time); }
                    case CALL_OUT -> v.stage(Investigation.Stage.CALLING, g.time);
                    case SEARCH -> v.stage(night || v.stimulus == Investigation.Stimulus.GLIMPSE ? Investigation.Stage.CALLING : Investigation.Stage.APPROACHING, g.time);
                    case CONFRONT -> { g.ai.say(n, callLine(n, v)); v.stage(Investigation.Stage.APPROACHING, g.time); }
                    default -> v.stage(Investigation.Stage.APPROACHING, g.time);
                }
            }
            case CALLING -> {
                ai.desire(n, AiSystem.A_HOLD);
                n.wantYaw = toward;
                if (t < 0.05) g.ai.say(n, callLine(n, v));
                if (t > (night ? 3.5 : 2.5)) {
                    // no answer: heard again, the timid fetch the guard; otherwise they creep up near enough to see for
                    // themselves what made it (they called out, and nothing came of it)
                    if (v.plan == Investigation.Plan.CALL_OUT) {
                        if (v.repeats > 0 && ai.guardFor(n) != null && !tight(n)) v.stage(Investigation.Stage.FETCHING, g.time);
                        else { v.plan = Investigation.Plan.PEEK; v.why += ", no answer"; v.stage(Investigation.Stage.APPROACHING, g.time); }
                    }
                    else v.stage(Investigation.Stage.APPROACHING, g.time);
                }
            }
            case APPROACHING -> {
                // the spot itself, or - placed in a wall or a hedge by an ear's guess - the nearest ground beside it
                if (!standable(v.x, v.y, v.z)) { float[] near = nearestStandable(v.x, v.y, v.z); if (near != null) { v.x = near[0]; v.z = near[1]; } }
                float stop = v.plan == Investigation.Plan.PEEK ? 3.5f : 1.3f;
                boolean run = v.plan == Investigation.Plan.CONFRONT || law && v.stimulus == Investigation.Stimulus.VIOLENCE;
                if (Math.hypot(v.x - n.x, v.z - n.z) < 6) n.wantYaw = toward;
                // creeping up to it: a peeker keeps low; a guard at night goes carefully, weapon ready
                n.sneaking = v.plan == Investigation.Plan.PEEK;
                if (law && night) g.combat.setBlock(n, false);
                // (0.3.5) a spot there is no way to (over a wall, up on a roof) is looked at from as near as they got
                if (goTo(n, v.x, v.y, v.z, run, stop) || stalled(n, v.x, v.z) || t > 25) { n.sneaking = false; v.stage(Investigation.Stage.LOOKING, g.time); n.arrivedAt = g.time; }
            }
            case LOOKING -> {
                ai.desire(n, AiSystem.A_HOLD);
                n.wantYaw = toward + (float) Math.sin(t * 0.9) * 1.4f;
                if (t > 3) {
                    boolean search = (v.plan == Investigation.Plan.SEARCH || v.plan == Investigation.Plan.CONFRONT) && v.checked < (night ? 3 : 2);
                    v.stage(search ? Investigation.Stage.SEARCHING : Investigation.Stage.DONE, g.time);
                }
            }
            case SEARCHING -> {
                if (!v.hasSpot) {
                    java.util.Random rnd = new java.util.Random(n.id * 31 + v.checked * 7919L + (long) (v.startedAt * 10));
                    for (int i = 0; i < 12 && !v.hasSpot; i++) {
                        double a = rnd.nextDouble() * Math.PI * 2, d = 2.5 + rnd.nextDouble() * 4;
                        float x = v.x + (float) (Math.cos(a) * d), z = v.z + (float) (Math.sin(a) * d);
                        if (!standable(x, z)) continue;
                        v.px = (float) Math.floor(x) + 0.5f; v.pz = (float) Math.floor(z) + 0.5f; v.hasSpot = true;
                    }
                    if (!v.hasSpot) { v.stage(Investigation.Stage.DONE, g.time); return; }
                }
                if (goTo(n, v.px, v.pz, false, 0.9f) || stalled(n, v.px, v.pz) || t > 14) {
                    if (n.arrivedAt < v.stageAt) { n.arrivedAt = g.time; v.lookYaw=n.yaw; }
                    n.wantYaw = v.lookYaw + (float) Math.sin((g.time - n.arrivedAt) * 2.4) * 0.65f;
                    if (g.time - n.arrivedAt > 1.4 || t > 14) { v.checked++; v.hasSpot = false; v.stage(v.checked >= (night ? 3 : 2) ? Investigation.Stage.DONE : Investigation.Stage.SEARCHING, g.time); }
                }
            }
            case FETCHING -> {
                Npc guard = v.helper != 0 && g.actor(v.helper) instanceof Npc h && h.alive ? h : ai.guardFor(n);
                if (guard == null) { v.plan = Investigation.Plan.HIDE; v.stage(Investigation.Stage.HIDING, g.time); return; }
                v.helper = guard.id;
                if (meet(n, guard, 1.1f, 1.8f)) {
                    // the lead handed over: the guard now has it, from their account (where, and what it was)
                    n.wantYaw = (float) Math.atan2(-(guard.x - n.x), -(guard.z - n.z));
                    g.ai.say(n, v.stimulus == Investigation.Stimulus.VIOLENCE ? "Come quick - fighting, over in " + place(v.x, v.z) + "!" : "I heard someone creeping about in " + place(v.x, v.z) + ".");
                    handOver(guard, v);
                    g.state.commit("LeadReported", n.id, guard.id, Places.jurisdiction(n.x, n.z), 0, String.format("%s at (%.0f, %.0f)", v.stimulus, v.x, v.z));
                    v.stage(Investigation.Stage.DONE, g.time);
                }
            }
            case HIDING -> {
                if (!n.hideSet) { float[] h = hideSpot(n, v.x, v.z); n.hideX = h[0]; n.hideZ = h[1]; n.hideSet = true; }
                n.sneaking = true;
                if (goTo(n, n.hideX, n.hideZ, t < 4, 0.9f)) { ai.desire(n, AiSystem.A_HOLD); n.wantYaw = toward; }
                // out again once it has been quiet a while - or, in a street that is never quiet, after a long minute of it
                if (t > 12 && g.time - v.lastClue > 8 || t > 60) { n.sneaking = false; n.hideSet = false; v.stage(Investigation.Stage.DONE, g.time); }
            }
            case DONE -> {
                if (w != null) { w.settledAt = g.time; w.level = Math.min(w.level, Stealth.CURIOUS); }
                n.vigilantUntil = Math.max(n.vigilantUntil, g.time + 60);
                if (n.speech == null) g.ai.say(n, settleLine(n, v));
                n.investigation = null;
                n.sneaking = false;
                n.nextThink = 0;
            }
        }
    }

    /** A guard given a lead by someone who came to him: it is his to look into now (his own search, in his own way). */
    private void handOver(Npc guard, Investigation from) {
        if (g.law.settled(from.subject, from.startedAt) && g.law.bounty(from.subject, guard.homeJurisdiction) == 0) return;
        if (guard.investigation != null) { g.ai.reply(guard, "I heard it too. I'm on it."); return; }
        Stealth.Aware w = guard.aware.computeIfAbsent(from.subject, k -> new Stealth.Aware());
        // (0.3.0) the same lead brought again by one neighbour after another, after he has just looked into it: he says so
        // and stays on his round (a guard spent the morning searching the same corner for every resident who came to him)
        if (g.time - w.settledAt < 150 && from.stimulus != Investigation.Stimulus.VIOLENCE || g.time - w.settledAt < 45) { g.ai.reply(guard, "I've looked already. Nothing there."); return; }
        w.level = Math.max(w.level, Stealth.INVESTIGATING + 0.1f);
        w.x = from.x; w.z = from.z; w.heardAt = g.time; w.settledAt = -99;
        Investigation v = new Investigation(from.subject, from.x, from.z, from.stimulus, g.time);
        v.y = from.y;
        v.plan = Investigation.Plan.SEARCH; v.courage = ai.bravery(guard); v.why = "told of it";
        v.stage(Investigation.Stage.APPROACHING, g.time);
        guard.investigation = v;
        g.ai.reply(guard, "I'll take a look.");
        guard.nextThink = 0;
    }

    /** A plain name for a spot (the street or block it is on), for what people tell each other. */
    private String place(float x, float z) {
        String j = Places.jurisdiction(x, z);
        return j == null || Places.OUTSIDE.equals(j) ? "the street" : j;
    }

    /**
     * Somewhere to hide from a spot (or a person): home, if it is near and night or a killer is about; else a cell out of
     * sight of the spot, with cover round it, some way off from it.
     */
    private float[] hideSpot(Npc n, float fx, float fz) {
        java.util.Random rnd = new java.util.Random(n.id * 977 + (long) g.time);
        float bestScore = -1e9f, bx = n.x, bz = n.z;
        for (int i = 0; i < 24; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 5 + rnd.nextDouble() * 17;
            float x = n.x + (float) (Math.cos(a) * d), z = n.z + (float) (Math.sin(a) * d);
            if (!standable(x, z)) continue;
            x = (float) Math.floor(x) + 0.5f; z = (float) Math.floor(z) + 0.5f;
            // Cover beyond the threat is not safety: do not cross its reach to get there.
            if (!safeRetreat(n,fx,fz,x,z) || g.city != null && g.city.smart.exits.stayOut(n, x, z)) continue;
            float score = 0;
            if (!g.vox.sight(fx, rpg.world.Ground.at(fx, fz) + 1.5f, fz, x, rpg.world.Ground.at(x, z) + 1.0f, z)) score += 9;   // out of sight comes first, twenty metres off in the open is only a head start
            score += (float) Math.hypot(x - fx, z - fz) * 0.25f;
            // Jim: a bush two steps from the man with the knife isn't a hiding place, it's where they find you
            score -= (float) Math.max(0, HIDE_ROOM - Math.hypot(x - fx, z - fz)) * .8f;
            // twenty metres clear of him already, and the best bush was eight metres back his way
            score -= (float) Math.max(0, Math.hypot(n.x - fx, n.z - fz) - Math.hypot(x - fx, z - fz)) * .8f;
            int cover = 0;
            for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++) if ((ox != 0 || oz != 0) && g.vox.solid((int) Math.floor(x) + ox, rpg.world.Ground.cell((int) Math.floor(x) + ox, (int) Math.floor(z) + oz), (int) Math.floor(z) + oz)) cover++;
            score += Math.min(3, cover) * 0.7f;
            if (score > bestScore) { bestScore = score; bx = x; bz = z; }
        }
        return new float[]{bx, bz};
    }

    /**
     * Running from something they dread (not a fight they are in): away from it to somewhere they could stand, toward
     * town and home rather than into the wild where it can be helped, re-aimed as it moves.
     */
    /**
     * Whoever (other than the mark) stands in the line from the muzzle to the mark, within a shoulder's width of it and short
     * of the mark: a round sent through there could take them. Null when the line is clean.
     */
    private Actor inLineOfFire(Npc n, Actor t) { return blocker(n, t); }

    /** Shooting on the way to cover or while waiting to go: slower and wilder than stood still, but the gun's not for show. */
    private void onTheMove(Npc n, Actor t, float targetY) {
        if (!dark.item.CityItems.firearm(n.main()) || tactics.quiet(n) || n.sheathed || n.reacting || !g.combat.armsReady(n) || n.gunReloadU(g.time) >= 0 || n.cs.busy() || n.distTo(t) > 40) return;
        float[] aim = g.combat.leadAim(n, t, targetY);
        if (Math.abs(Actor.wrap(aim[0] - n.yaw)) > 0.3f || !g.vox.sight(n.x, n.eyeY(), n.z, t.x, t.chestY(), t.z)) return;
        n.cs.aim = Math.min(1, n.cs.aim + CombatTactics.RAISE);   // it comes up first. nobody shoots his own foot on the way
        if (n.cs.aim < .85f || n.cs.reload > 0 || g.time - n.gunShotAt < 0.65 + (n.id % 5) * 0.12) return;
        if (blocker(n, t) != null || g.combat.inLineOfFire(n, t) != null || g.city.firearms.unsafeShot(n, t) != null) return;
        long seed = n.id * 31 + g.combat.shots + (long) (g.time * 60);
        float ey = ((seed * 2654435761L >>> 16) % 1000 / 1000f - 0.5f) * 0.09f, ep = ((seed * 40503L >>> 8) % 1000 / 1000f - 0.5f) * 0.05f;
        g.combat.shootCrossbow(n, aim[0] + ey, aim[1] + ep);
    }

    private Actor blocker(Npc n, Actor t) {
        float dx = t.x - n.x, dz = t.z - n.z, len2 = dx * dx + dz * dz;
        if (len2 < 0.01f) return null;
        for (Actor o : g.actors()) {
            if (o == n || o == t || !o.alive || o instanceof rpg.animal.Animal || o instanceof Npc on && !on.loaded) continue;
            if (g.city != null && g.city.firearms.armedThreat(n, o)) continue;   // another gunman in the crew, not a bystander
            float ox = o.x - n.x, oz = o.z - n.z, along = (ox * dx + oz * dz) / len2;
            if (along <= 0.02f || along >= 1) continue;
            float px = ox - dx * along, pz = oz - dz * along;
            // a body's width up close, a bit more further out where the rounds have spread. Any wider and a crew stood
            // shoulder to shoulder spends the whole fight shuffling out of each other's way
            float room = along * (float) Math.sqrt(len2) < 10 ? 0.5f : 0.65f;
            if (px * px + pz * pz < room * room && Math.abs(o.y - t.y) < 2.2f) return o;
        }
        return null;
    }

    private boolean safeRetreat(Npc n,float fx,float fz,float x,float z) {
        float dx=x-n.x,dz=z-n.z,length=dx*dx+dz*dz;
        float t=length>0?Math.max(0,Math.min(1,((fx-n.x)*dx+(fz-n.z)*dz)/length)):0;
        double distance=Math.hypot(n.x+dx*t-fx,n.z+dz*t-fz);
        return distance>=Math.min(3,Math.hypot(n.x-fx,n.z-fz)-.1)
            && g.vox.navigation.validLeg(n.x,n.y,n.z,x,n.y,z,d->d.open && !d.locked);
    }

    private boolean knows(Npc n, Actor f) { return g.city == null ? g.vox.sight(f.x, f.eyeY(), f.z, n.x, n.chestY(), n.z) : g.city.smart.exits.knows(n, f); }
    /** Jim: out of the door, or if that's where they're stood, away from them till it's clear. False when neither applies. */
    private boolean leave(Npc n, Actor f) {
        if (g.city == null || n.watch() || n.soldier) return false;
        var ex = g.city.smart.exits; float[] to = ex.leave(n, f);
        if (ex.stopped(n)) {   // out of the door and there he is. Nobody's legs go straight on
            n.sneaking = false; ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(-(f.x - n.x), -(f.z - n.z)); n.lastOutcome = "stopped dead, there's " + f.name; return true;
        }
        if (to == null) return false;
        n.sneaking = false;
        if (!ex.stuck(n)) { ex.used++; goTo(n, to[0], n.y, to[1], true, .8f); n.lastOutcome = "getting out of there"; return true; }
        n.lastOutcome = "waiting for a way out";
        if (goTo(n, to[0], n.y, to[1], true, .6f)) {
            ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(-(n.fearX - n.x), -(n.fearZ - n.z));
            n.sneaking = !g.vox.sight(n.fearX, n.y + 1.5f, n.fearZ, n.x, n.y + 1, n.z);   // no use ducking when they're looking at you
        }
        return true;
    }
    /** Down where they are, or in through a door. False: legs or a bush, same as ever. */
    private boolean drawn(Npc n, float fx, float fz) {
        if (g.city == null || n.combatant() || n.duty != null) return false;
        var p = g.city.life.flight.plan(n, fx, fz);
        if (p.way == dark.ai.Flight.Way.COWER) { n.sneaking = false; n.duckUntil = g.time + .5; ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(n.x - fx, n.z - fz) + (float) Math.PI; n.lastOutcome = "down, hands over their head"; return true; }
        if (p.way != dark.ai.Flight.Way.INSIDE) return false;
        n.sneaking = false; n.lastOutcome = "getting indoors";
        if (goTo(n, p.x, n.y, p.z, true, .8f)) { ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(-(fx - n.x), -(fz - n.z)); n.lastOutcome = "indoors, watching the door"; }
        return true;
    }
    private void runFrom(Npc n, Actor f) {
        if (n.speech == null && g.time - n.goalSince < 0.5) g.ai.say(n, f instanceof rpg.animal.Animal an ? beastCry(n, an) : "Stay away from me!");
        n.sneaking = false;
        // a scene with nobody to blame (the body, the blood) is feared as a place: away from where it was seen
        // Jim: and somebody he can't see or hear is where he saw them last
        boolean lost = f == n || n.fearOf == f.id && !knows(n, f);
        float fx = lost ? n.fearX : f.x, fz = lost ? n.fearZ : f.z;
        if (drawn(n, fx, fz)) return;
        // Jim: indoors you go for the door, not the far corner
        if (leave(n, f)) return;
        float ax = n.x - fx, az = n.z - fz, al = Math.max(0.1f, (float) Math.hypot(ax, az));
        ax /= al; az /= al;
        float bx = n.x, bz = n.z, best = -1e9f;
        for (int i = -4; i <= 4; i++) {
            double a = Math.atan2(az, ax) + i * 0.32;
            for (float d : new float[]{10, 7, 4.5f}) {
                float x = n.x + (float) Math.cos(a) * d, z = n.z + (float) Math.sin(a) * d;
                if (!standable(x, n.y, z) && !standable(x, z) || !safeRetreat(n,fx,fz,x,z)) continue;
                float score = (float) Math.hypot(x - fx, z - fz) - Math.abs(i) * 0.4f;
                if (n.homeX != 0) score -= (float) Math.hypot(x - n.homeX, z - n.homeZ) * 0.05f;
                if (!g.vox.clear(n.x, n.eyeY(), n.z, x, rpg.world.Ground.at(x, z) + 1, z)) score -= 3;
                if (score > best) { best = score; bx = x; bz = z; }
                break;
            }
        }
        // (0.5.0, gamefixes: the large map's sexton stood frozen at the chapel counter "running from" the player for minutes) no
        // straight line away - pews, walls - and no floor counted at a raised floor's height: then the farthest floor from
        // it any way round, walked by the route (out of the door)
        if (best == -1e9f) {
            float far = (float) Math.hypot(n.x - fx, n.z - fz) + 1;
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                for (float d : new float[]{10, 7, 4.5f}) {
                    float x = n.x + (float) Math.cos(a) * d, z = n.z + (float) Math.sin(a) * d, away = (float) Math.hypot(x - fx, z - fz);
                    if (away <= far || !standable(x, n.y, z) && !standable(x, z)) continue;
                    far = away; bx = x; bz = z; break;
                }
            }
        }
        goTo(n, bx, bz, true, 0.6f);
        n.lastOutcome = f == n ? "running from the scene" : "running from " + f.name;
    }


    /** Keeping hidden from what they fled (crouched where they cannot be seen), until it has been out of sight a while. */
    private void hide(Npc n) {
        if (drawn(n, n.fearX, n.fearZ)) return;
        if (!n.hideSet) {
            float[] h = hideSpot(n, n.fearX, n.fearZ);
            n.hideX = h[0]; n.hideZ = h[1]; n.hideSet = true; n.hideAt = g.time;
        }
        // (0.3.7) a hiding place is one only while it hides: with what they fear in plain view and close, they are found -
        // up and away from it, and somewhere else is looked for once there is room again
        Actor feared = g.actor(n.fearOf);
        // Jim: only hiding because the door was taken. Keep an eye on it
        if (feared != null && feared != n && feared.alive && g.city != null && (g.city.smart.exits.stuck(n) || g.city.smart.exits.leaving(n)) && leave(n, feared)) { n.hideSet = false; return; }
        if (feared != null && feared != n && feared.alive && n.distTo(feared) < HIDE_BLOWN && knows(n, feared)) {
            n.fearX = feared.x; n.fearZ = feared.z; n.fearSeenAt = g.time; n.hideSet = false;
            n.lastOutcome = "found by " + feared.name + "; running";
            runFrom(n, feared);
            return;
        }
        // Jim: he's moved and he can see them again. Not on top of them yet, so they find somewhere better instead of stood there hoping
        if (feared != null && feared != n && feared.alive && g.time - n.hideAt > .7 && n.distTo(feared) < 30 && Math.hypot(n.x - n.hideX, n.z - n.hideZ) < 1.5
                && knows(n, feared)) {
            n.fearX = feared.x; n.fearZ = feared.z; float[] h = hideSpot(n, n.fearX, n.fearZ); n.hideX = h[0]; n.hideZ = h[1]; n.hideAt = g.time;
        }
        // Jim: nowhere found, so "hide" meant stood in the middle of the road. Then it's legs, not luck
        if (feared != null && feared != n && feared.alive && n.distTo(feared) < HIDE_ROOM && Math.hypot(n.x - n.hideX, n.z - n.hideZ) < 1.5
                && knows(n, feared)) { n.fearX = feared.x; n.fearZ = feared.z; n.hideSet = false; runFrom(n, feared); return; }
        // Jim: you creep from a man with a gun. A dead one you just walk away from, quickly
        n.sneaking = n.fearOf != n.id || g.city.firearms.shotsNear(n.fearX, n.fearZ, 45, 20) > 0;
        // and nobody creeps while he can still see them. Get out first, be quiet after
        if (Math.hypot(n.x - n.fearX, n.z - n.fearZ) < HIDE_ROOM && Math.hypot(n.x - n.hideX, n.z - n.hideZ) > 1.5) n.sneaking = false;
        if (n.sneaking && n.fearOf != n.id && g.vox.sight(n.fearX, n.y + 1.5f, n.fearZ, n.x, n.y + 1, n.z)) n.sneaking = false;   // ducking where they can see you isn't hiding
        n.lastOutcome = n.fearOf == n.id ? "hiding from the scene" : "hiding from " + g.nameOf(n.fearOf);
        if (goTo(n, n.hideX, n.hideZ, true, 0.9f)) { ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(-(n.fearX - n.x), -(n.fearZ - n.z)); }
        if (n.speech == null && (n.id + (long) g.time) % 23 == 0) { String l = g.city.life.motives.hiding(n); if (l != null) g.ai.say(n, l); }
    }

    /** Safe again, off to the nearest guard to tell him about the beast (he takes it up as a search for it). */
    /**
     * (0.3.3, gamefixes: NPC pathfinding) goes to speak to someone: beside them on the same footing, or - when they are
     * up where this person cannot climb (an officer on the wall-walk, a ladder's top) - to the ground below them, to call
     * up. Townsfolk spent whole mornings "reconsidering a blocked route" to a officer five blocks up on the walls.
     */
    boolean meet(Npc n, Actor other, float offset, float within) {
        boolean above = other.y - n.y > 1.4f;
        if (above) return goTo(n, other.x, Float.NaN, other.z, true, 2.4f);
        // beside them where there is floor to stand on: the side facing the one coming first (a fixed corner offset put
        // the spot inside the wall of the officer's office, and the nearest footing to it was the roof)
        float dx = n.x - other.x, dz = n.z - other.z, dl = (float) Math.hypot(dx, dz);
        float[][] spots = {dl > 0.01f ? new float[]{dx / dl * offset * 1.2f, dz / dl * offset * 1.2f} : new float[]{offset, offset},
                {offset, offset}, {-offset, offset}, {offset, -offset}, {-offset, -offset}, {offset * 1.3f, 0}, {-offset * 1.3f, 0}, {0, offset * 1.3f}, {0, -offset * 1.3f}};
        for (float[] o : spots) {
            float x = other.x + o[0], z = other.z + o[1];
            if (g.vox.navigation.validPoint(x, other.y, z, d -> !d.locked || d.keeps(n.id)) && Math.abs(g.vox.navigation.standY(x, other.y, z) - other.y) < 0.8f)
                return goTo(n, x, other.y, z, true, within);
        }
        return goTo(n, other.x, Float.NaN, other.z, true, within + 0.8f);
    }

    private void warn(Npc n) {
        Npc guard = ai.guardFor(n);
        Actor beast = g.actor(n.fearOf);
        if (guard == null || beast == null || !beast.alive) { n.fearOf = 0; n.nextThink = 0; return; }
        if (meet(n, guard, 1.1f, 1.8f)) {
            g.ai.say(n, "There's a " + (beast instanceof rpg.animal.Animal an ? an.kind().toLowerCase() : beast.name) + " loose over by " + place(n.fearX, n.fearZ) + "! It nearly had me!");
            // a beast among the townsfolk comes before an old trail (but not before a live chase after the player)
            boolean busy = guard.hunt != null && guard.hunt.target == g.player.id && g.time - guard.hunt.clueAt < 20;
            if (!busy) {
                guard.hunt = new Hunt(beast.id, n.name + " saw a beast", n.fearX, n.fearZ, g.time, 55);
                g.state.commit("SearchStarted", guard.id, beast.id, Places.jurisdiction(n.fearX, n.fearZ), 0, "told by " + n.name);
            }
            g.ai.reply(guard, "Stay here. I'll deal with it.");
            guard.nextThink = 0;
            n.fearOf = 0;
            n.nextThink = 0;
        }
    }

    /**
     * A tip-off (gamefixes: good people who know the player is wanted report where they saw them). A law-abiding
     * civilian who has just seen the player with their own eyes, knowing them wanted here (a crime of theirs witnessed
     * or heard of, not settled, and a bounty on the books), carries that sighting to the nearest officer of the town who
     * is not already on the player - by walking to him, so stopping the messenger stops the word. The officer searches
     * where the player was seen. Once told, the same person waits a couple of minutes before telling again.
     */
    private boolean tight(Npc n) { return g.city != null && g.city.roles.tight(n.id); }
    private Npc tipFor(Npc n) {
        if (n.combatant() || !n.lawAbiding() || n.asleep() || g.time - n.tippedAt < 120 || g.city != null && g.city.roles.tight(n.id)) return null;
        Actor p = g.player;
        String jur = n.homeJurisdiction;
        if (!p.alive || Places.OUTSIDE.equals(jur) || g.law.bounty(p.id, jur) <= 0 || g.law.inCustody(p)) return null;
        Memory known = n.crimeKnown(p.id);
        if (known == null || known.settled) return null;
        var seen = n.playerSighting;
        if (n.tip == null || seen != null && seen.witness() == n.id && seen.at() > n.tip.at()) n.tip = seen != null && seen.witness() == n.id && g.time - seen.at() < 20 ? seen : null;
        if (n.tip == null || g.time - n.tip.at() > 90 || !jur.equals(Places.jurisdiction(n.tip.x(), n.tip.z()))) { n.tip = null; return null; }
        // too close to the wanted one to slip away and tell: it waits until out of their sight
        if (n.distTo(p) < 6 && ai.canSee(n, p)) return null;
        Npc officer = null; float best = 45;
        for (Npc o : g.npcs) if (o.alive && o.loaded && o.watch() && jur.equals(o.homeJurisdiction) && o.fightTarget != p.id && !(o.hunt != null && o.hunt.target == p.id && o.hunt.clueAt >= n.tip.at())) {
            float d = n.distTo(o);
            if (d < best) { best = d; officer = o; }
        }
        return officer;
    }
    private void tipOff(Npc n) {
        Npc officer = tipFor(n);
        if (officer == null) { n.tip = null; n.nextThink = 0; return; }
        if (!meet(n, officer, 1.1f, 1.9f)) { n.lastOutcome = "hurrying to tell " + officer.name; return; }
        var seen = n.tip;
        String name = g.city.reportName(n, g.player.id);
        g.ai.say(n, "I saw " + (name == null ? "the person you're looking for" : name) + " in " + place(seen.x(), seen.z()) + ".");
        Hunt h = officer.hunt != null && officer.hunt.target == g.player.id ? officer.hunt : new Hunt(g.player.id, n.name + " saw them", seen.x(), seen.z(), seen.at(), 60);
        if (h == officer.hunt) h.clue(seen.x(), seen.z(), seen.vx(), seen.vz(), seen.at()); else { h.vx = seen.vx(); h.vz = seen.vz(); officer.hunt = h; }
        if (officer.playerSighting == null || officer.playerSighting.at() < seen.at()) officer.playerSighting = seen;
        g.ai.reply(officer, "Good. I'll look into it.");
        officer.nextThink = 0;
        g.state.commit("WantedReported", n.id, g.player.id, officer.homeJurisdiction, 0, String.format("told %s: seen at (%.0f, %.0f) %.0fs ago", officer.name, seen.x(), seen.z(), g.time - seen.at()));
        n.tippedAt = g.time; n.tip = null; n.nextThink = 0;
        n.lastOutcome = "told " + officer.name + " where the wanted player was";
    }

    /** A beast that kills: a hunter, or a bear (people keep away from one whatever it is doing). */
    static boolean predator(rpg.animal.Animal an) { return !an.baby && (an.species.diet == rpg.animal.Species.Diet.HUNTER && an.species != rpg.animal.Species.FOX || an.species == rpg.animal.Species.BROWN_BEAR); }

    /** What this NPC fears and is close enough to run from (not to fight): a known killer of theirs, or a beast. */
    private Actor fearFor(Npc n) {
        if (n.combatant()) return null;
        java.util.Map<Long, Integer> murders = new java.util.HashMap<>();
        for (Memory m : n.memories) if (m.kind.equals("MURDER") && m.witnessed() && g.state.minutes - m.minutes < 30) murders.merge(m.subject, 1, Integer::sum);
        for (var e : murders.entrySet()) if (e.getValue() >= 2) { Actor killer = g.actor(e.getKey()); if (killer != null && killer.alive && killer.ragdoll == 0 && !g.law.inCustody(killer) && !ai.allies(n, killer) && n.distTo(killer) < 24 && ai.canSee(n, killer)) return killer; }
        Actor p = g.player;
        if (p.alive && n.distTo(p) < 12 && ai.rumors.afraid(n) && ai.canSee(n, p)) return p;
        if (g.animals != null) for (rpg.animal.Animal an : g.animals.all())
            if (an.alive && an.loaded && (an.threatens(n) || predator(an) && n.distTo(an) < 11) && n.distTo(an) < 16 && ai.canSee(n, an)) return an;
        return null;
    }

    /**
     * The search (gamefixes): first to where the quarry was last placed - a little along the way they were going - at a
     * run; then spot after spot in the area they could have reached by now, choosing the ones it cannot see from where
     * it stands (round corners, behind cover) and that no one else searching is already checking, looking round each.
     */
    private void search(Npc n) {
        Hunt h = n.hunt;
        if (h == null) { ai.desire(n, AiSystem.A_IDLE); n.nextThink = Math.min(n.nextThink, g.time + 0.2); return; }
        if (n.watch() && g.time - n.offPatch < 1.5) { n.hunt = null; n.offPatch = -99; n.nextThink = 0; n.lastOutcome = "let them go at the line"; return; }   // somebody else's now
        // a known quarry behind a locked door: no searching the street for them - stack on the door and take it
        if (g.city != null && h.target != 0 && g.actor(h.target) instanceof rpg.actor.Actor q && q.alive && g.city.breaches.hold(n, q)) return;
        if (g.gore != null) g.gore.followTrail(n);
        if (n.watch() && h.target != 0 && !Squads.busy(g, n) && !Squads.hunting(g, n) && !(g.city != null && dark.law.Command.force(g, n) == dark.law.Command.Force.SWAT) && askAround(n, h)) return;   // SWAT didn't come for directions
        if (n.stuck && g.time-h.startedAt>3) { h.reachedLkp=true;h.hasPoint=false; }
        if (g.city != null && tactics.lost(n, g.actor(h.target), h)) return;
        searchBark(n, h);
        if (!h.reachedLkp) {
            float lead = (float) Math.min(2.5, Math.hypot(h.vx, h.vz) * 0.7);
            float sp = (float) Math.hypot(h.vx, h.vz);
            float lx = h.x + (sp > 0.3f ? h.vx / sp * lead : 0), lz = h.z + (sp > 0.3f ? h.vz / sp * lead : 0);
            if (!standable(lx, h.y, lz)) { lx = h.x; lz = h.z; }
            if (Math.hypot(lx - n.x, lz - n.z) < 5) n.wantYaw = (float) Math.atan2(-(lx - n.x), -(lz - n.z));
            if (goTo(n, lx, h.y, lz, true, 1.3f)) {
                h.reachedLkp = true;
                h.lookYaw = n.yaw; h.lookUntil = g.time + 1.6;
                n.lastOutcome = "reached the last known location; nobody there";
            } else if (stalled(n, lx, lz)) {
                // (0.3.5, gamefixes: searchers stood in place) no way to the spot itself: search round it from here
                h.reachedLkp = true; h.tried(lx, lz);
                h.lookYaw = (float) Math.atan2(-(lx - n.x), -(lz - n.z)); h.lookUntil = g.time + 1.2;
                n.lastOutcome = "can't get to where they were last seen; searching round it";
            }
            return;
        }
        if (g.time < h.lookUntil) {
            ai.desire(n, AiSystem.A_HOLD);
            n.wantYaw = h.lookYaw + (float) Math.sin((h.lookUntil - g.time) * 2.1) * 0.65f;
            return;
        }
        if (!h.hasPoint && !pickSearchSpot(n, h)) { h.lookYaw = n.yaw; h.lookUntil = g.time + 1.0; return; }
        // the spot's way: a quick walk, a jog when it is far
        boolean far = Math.hypot(h.px - n.x, h.pz - n.z) > 9;
        if (goTo(n, h.px, h.pz, far, 0.9f)) {
            h.hasPoint = false;
            h.checked++; h.tried(h.px, h.pz);
            // looked round from the spot: into the cover there first (the bush, the doorway, the corner)
            h.lookYaw = h.coverYaw != 0 ? h.coverYaw : n.yaw; h.coverYaw = 0;
            h.lookUntil = g.time + 1.3 + (n.id % 3) * 0.35;
            n.lastOutcome = "checked a spot (" + h.checked + "); nobody";
        } else if (stalled(n, h.px, h.pz)) {
            h.hasPoint = false; h.tried(h.px, h.pz);
            n.lastOutcome = "couldn't reach a spot; trying another";
        }
    }

    /**
     * A dispatched assignment carried out (rpg.ai.Duty). The way there is run when the call is urgent, walked otherwise.
     * A response arriving looks over the scene (a slow turn) and then searches round it for whoever did it, as anyone on a
     * fresh lead does. A cordon post is held facing out along its line, the head sweeping that way. A room of a sweep: the
     * team stacks at the door in its order, goes in together and looks the room over; its state is then investigated.
     */
    private void duty(Npc n) {
        Duty d = n.duty;
        if (d == null) { ai.desire(n, AiSystem.A_IDLE); return; }
        if (g.city != null && g.city.alarm.shock.acting(n)) return;
        if (g.city != null && g.city.raids.hauling(n) instanceof float[] back) { n.legs = null; ai.combatGoal(n, back[0], back[1]); n.wantYaw = back[2]; n.lastOutcome = "dragging one of ours clear"; return; }
        if (g.city != null && g.city.raids.goingIn(n) instanceof float[] in) { n.legs = null; ai.combatGoal(n, in[0], in[1]); n.wantYaw = (float) Math.atan2(-(in[0] - n.x), -(in[1] - n.z)); n.lastOutcome = "going in"; return; }
        // the suspect went to ground behind a locked door: the stack comes before walking circles round the block
        if (d.kind == Duty.Kind.APPREHEND && g.city != null) {
            float[] last = g.city.apprehension.lastPlace(n);
            if (last != null && g.city.breaches.hold(n, last[0], n.y, last[1])) {
                if (!d.arrived() && g.city.breaches.stacking(n)) d.arrivedAt = g.time;
                return;
            }
        }
        if (d.kind == Duty.Kind.CLEAR && g.city != null && g.city.raids.clearing(n) && g.city.breaches.hold(n, d.x, n.y, d.z)) return;
        boolean inspecting=d.kind==Duty.Kind.CLEAR && "ASSIGNED".equals(d.room);
        boolean withinReach=Math.hypot(n.x-d.x,n.z-d.z)<=(d.within > 0 ? d.within + 0.1f : 1.5f) && (!Float.isFinite(d.y) || Math.abs(n.y-d.y)<1.5);
        if (inspecting && withinReach) withinReach=g.vox.clear(n.x,n.eyeY(),n.z,d.x,d.y+1.4f,d.z);
        if ((d.kind==Duty.Kind.CLEAR || d.kind==Duty.Kind.RECOVER_BODY || d.kind==Duty.Kind.TREAT) && !withinReach) d.arrivedAt=-1;
        if (!d.arrived()) {
            boolean atPost = inspecting && withinReach && Math.hypot(n.x-d.x,n.z-d.z)<=0.7
                    || goTo(n, d.x, d.y, d.z, d.run, d.within > 0 ? d.within : d.kind == Duty.Kind.CLEAR ? 0.7f : d.kind == Duty.Kind.ESCORT ? 0.45f : d.kind == Duty.Kind.MOVE_ASIDE && d.incident == 0 ? 0.35f : 1.2f);   // Chris: Simon, a step aside is a metre and a half and "close enough" was 1.2. They all shuffled and called it moving
            boolean requireArrival = d.within > 0 || d.kind == Duty.Kind.RECOVER_BODY || d.kind == Duty.Kind.ESCORT || d.kind == Duty.Kind.RETURN_POST || d.kind == Duty.Kind.TREAT || d.kind == Duty.Kind.CLEAR || d.kind == Duty.Kind.MOVE_ASIDE || d.kind == Duty.Kind.CORDON || d.kind == Duty.Kind.CHECK_CALL || d.kind == Duty.Kind.SCENE;
            if (atPost && (!requireArrival || withinReach)) {
                d.arrivedAt = g.time;
                if (inspecting && d.focusUntil==0) {
                    d.focusUntil=g.time+4;
                    d.until=Math.max(d.until,d.focusUntil);
                }
                if (d.kind == Duty.Kind.RESPOND) ai.say(n, pickLine(n, "On scene. Nobody in sight.", "I'm here. Checking the area.", "Dispatch, on scene."));
                n.lastOutcome = "arrived: " + d.why;
            } else if (!requireArrival && stalled(n, d.x, d.z)) {
                // no way to the point itself: the nearest place reached will do (the trace says why)
                d.arrivedAt = g.time; d.shortBy = (float) Math.hypot(n.x - d.x, n.z - d.z); n.lastOutcome = "couldn't reach the assigned point; holding nearest";
            }
            return;
        }
        ai.desire(n, AiSystem.A_HOLD);
        if (d.kind == Duty.Kind.EVENT && g.city != null && g.city.life.onBreak(n)) return;
        double held = g.time - d.arrivedAt;
        switch (d.kind) {
            case RESPOND -> {
                n.wantYaw = n.yaw + (float) Math.sin(held * 1.3) * 0.9f;
                // looked over: the scene is searched round for whoever did it (an unknown culprit's trail, kept fresh a while)
                if (held > 3) { n.hunt = new Hunt(0, d.why, d.x, d.z, g.time, 50); n.hunt.reach = 22; n.hunt.reachedLkp = true; n.duty = null; n.nextThink = 0; }
            }
            // treating: facing the patient (knelt beside them), else the point they were sent to
            case TREAT -> n.wantYaw = d.target != 0 && g.actor(d.target) instanceof rpg.actor.Actor pt ? (float) Math.atan2(n.x - pt.x, n.z - pt.z) : (float) Math.atan2(n.x - d.x, n.z - d.z);
            case CHECK_CALL -> n.wantYaw = d.faceYaw + (float)(held * 0.85);
            // (dark.law.Forensics) a word with the player: kept close and facing them; if they move off, followed
            case STANDOFF -> {
                // covering: square on to the suspect, the gun on them, the order repeated by the standoff itself
                n.wantYaw = (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z));
                n.watchTarget = g.player.id; n.watchUntil = g.time + 2;
                if (Math.hypot(d.x - n.x, d.z - n.z) > 1.6f) d.arrivedAt = -1;
            }
            case EVENT, APPREHEND -> {
                // facing whoever it is about; walked to again if they move off
                if (d.target != 0 && g.actor(d.target) instanceof rpg.actor.Actor t) n.wantYaw = (float) Math.atan2(-(t.x - n.x), -(t.z - n.z));
                // as near as it gets still counts. it used to say "good enough" and "not there yet" by turns, till the end of fucking time
                if (Math.hypot(d.x - n.x, d.z - n.z) > Math.max(d.within > 0 ? d.within + 0.5f : 1.8f, d.shortBy + 1)) d.arrivedAt = -1;
                else if (d.within > 0 && !Float.isNaN(d.faceYaw) && d.target == 0) n.wantYaw = d.faceYaw;
            }
            case QUESTION, ADVERSARY, FOLLOW_UP -> {
                n.wantYaw = d.kind==Duty.Kind.QUESTION ? (float)Math.atan2(n.x-d.x,n.z-d.z)
                        : (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z));
                if (Math.hypot(d.x - n.x, d.z - n.z) > 2.4f) d.arrivedAt = -1;
            }
            case RECOVER_BODY -> { if (g.time < n.lookUntil && g.actor(n.lookAt) instanceof rpg.actor.Actor body) n.wantYaw = (float) Math.atan2(n.x - body.x, n.z - body.z); }
            case SCENE -> n.wantYaw = d.faceYaw + (g.time < d.focusUntil ? 0 : (float)(held * 0.8 % (2 * Math.PI)));
            case RETURN_POST -> {
                if (!withinReach) d.arrivedAt=-1;
            }
            case MOVE_ASIDE -> {
                n.wantYaw = d.faceYaw;
                if (held > 4 && (g.city.enforcement.perimeters.stream().noneMatch(pm -> pm.incident == d.incident && pm.active() && pm.type.equals("SCENE")))) { n.duty = null; n.nextThink = 0; }
                // Jim: sent out of a shop he was only browsing in. He has a look and goes, he doesn't stand to attention till they're done
                else if (d.incident != 0 && n.routine != null && n.routine.visitor != null && held > 1.5 + 2.5 * g.roll(n.id, d.incident)) { n.duty = null; n.nextThink = 0; }
            }
            case CORDON -> {
                float face = Float.isNaN(d.faceYaw) ? n.yaw : d.faceYaw;
                n.wantYaw = face + (float) Math.sin(held * 0.7 + n.id) * 0.55f;
                if (n.speech == null && g.time > n.barkAt) { n.barkAt = g.time + 14 + (n.id % 5) * 2; ai.say(n, pickLine(n, "Holding the corner.", "Nobody's come through here.", "Eyes on the street.", "In position.")); }
            }
            // (dark.law.Military) a pair set in bounding overwatch: rifle toward the last known position, sweeping its sector
            case PURSUE -> {
                n.wantYaw = (Float.isNaN(d.faceYaw) ? n.yaw : d.faceYaw) + (float) Math.sin(held * 1.6 + n.id) * 0.45f;
                n.lastOutcome = "set, covering the advance";
            }
            case CLEAR -> {
                n.wantYaw = (Float.isNaN(d.faceYaw) ? n.yaw : d.faceYaw) + (float) Math.sin(held * 2.2) * 0.8f;
                if (held > 2.5 && d.room.equals("ASSIGNED")) { d.room = "INVESTIGATED"; ai.say(n, d.call != null ? d.call : pickLine(n, "Clear!", "Room clear!", "Clear here!")); n.lastOutcome = "cleared a room"; }
            }
        }
    }

    /**
     * (0.3.5) Whether a walk to a spot has stalled: the agent reports itself stuck, or it has not come a half metre
     * nearer in three seconds (a spot behind a fence, on a roof, across water). A new goal starts a new watch.
     */
    boolean stalled(Npc n, float x, float z) {
        float d = (float) Math.hypot(x - n.x, z - n.z);
        int key = Math.round(x * 2) * 7919 + Math.round(z * 2);
        // a lot further off than he'd got: that's a new trip to the same place, not the old one still going nowhere
        if (n.searchKey != key || d > n.searchBest + 6) { n.searchKey = key; n.searchBest = d; n.searchAt = g.time; return false; }
        if (d < n.searchBest - 0.5f) { n.searchBest = d; n.searchAt = g.time; return false; }
        return n.stuck && g.time - n.searchAt > 1 || g.time - n.searchAt > 3.0;
    }

    /** Their gun's lying a few steps off and there are bullets flying: they go for it. Not if the other one's stood on it. */
    private boolean scramble(Npc n, Actor t) {
        var gun = n.lostGun;
        if (gun == null) return false;
        if (gun.removed || g.time - n.lostGunAt > 12 || dark.item.CityItems.firearm(n.main())) { n.lostGun = null; return false; }
        double off = Math.hypot(gun.x - n.x, gun.z - n.z);
        if (off > 7 || Math.abs(gun.y - n.y) > 1.5f || Math.hypot(gun.x - t.x, gun.z - t.z) < 2.5) return false;
        if (off > 0.9) {
            if (n.speech == null && g.time - n.lostGunAt < 1.5) ai.say(n, n.watch() ? "Lost my weapon! Cover me!" : "Shit, my gun!");
            n.lastOutcome = "going for the gun they dropped";
            goTo(n, gun.x, gun.z, true, 0.7f);
            return true;
        }
        ItemStack held = n.eq.get(ItemDef.Slot.MAIN);
        n.eq.set(ItemDef.Slot.MAIN, null);
        if (held != null && !n.store(held)) g.objects.drop(held, n.x, n.y + 0.1f, n.z);
        n.lift(g.time, gun); gun.vanish(g);
        n.eq.set(ItemDef.Slot.MAIN, gun.stack);
        n.sheathed = false; n.cs.draw = 0; n.cs.aim = 0; n.lostGun = null;
        g.state.commit("ItemTaken", n.id, gun.id, rpg.world.Places.jurisdiction(n.x, n.z), 0, gun.stack + " picked up again by " + n.name);
        n.lastOutcome = "got their gun back";
        return false;
    }

    /** (0.3.5) A searcher talks now and then - to the one hiding, to the others searching, to themself. */
    private void searchBark(Npc n, Hunt h) {
        if (g.time < n.barkAt || n.speech != null) return;
        n.barkAt = g.time + 9 + (n.id % 5) * 1.7;
        if (g.time - h.startedAt < 3) return;
        Actor sought = h.target == 0 ? null : g.actor(h.target);
        boolean law = n.watch();
        // a name is only called out when the searcher actually knows it: the police from a confirmed identity or warrant
        boolean known = sought != null && (law ? g.city.enforcement.named(sought.id) : sought instanceof Npc);
        String who = known ? sought.name : law ? "whoever you are" : "whoever did this";
        boolean company = false;
        for (Npc o : g.npcs) if (o != n && o.hunt != null && o.hunt.target == h.target && o.distTo(n) < 14) { company = true; break; }
        // under somebody's roof you check rooms, not alleys
        boolean inside = g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY()), (int) Math.floor(n.z)) < 0.3f, stale = g.time - h.clueAt > h.patience * 0.6f;
        String line = switch ((int) Math.floorMod(n.id * 13 + h.checked * 7 + (long) (g.time / 9), 8)) {
            case 0 -> law ? "Come out, " + who + ". You'll only make it worse." : "I know you're here somewhere.";
            case 1 -> company ? "Check behind there - I'll take this side." : "Where did they get to?";
            case 2 -> inside ? company ? "Watch that doorway." : "They're in here somewhere." : "They can't have gone far.";
            case 3 -> law ? "Police! Come out where I can see you!" : "Show yourself!";
            case 4 -> company ? "Anything over there?" : "Nothing here...";
            case 5 -> company ? "Keep your eyes open." : "Where the hell did they go?";
            case 6 -> stale ? law ? "No sign of them. They could be long gone." : "They're gone. Son of a bitch."
                    : law ? inside ? "Police! Anybody in here, make yourself known!" : "We've got the area covered. Give it up!" : "You can't hide forever!";
            default -> "I heard something over this way.";
        };
        ai.say(n, line);
    }

    /**
     * The police asks after the one it is searching for (gamefixes): an officer on a search stops someone nearby and asks
     * whether they have seen them. The answer is that person's own memory - where and when they last saw them, if they
     * did - and a newer sighting than the officer's own moves the search there. Someone who thinks well of the one sought
     * may say they saw nothing; someone who fears or loathes them tells all. Each person is asked once a while.
     */
    private boolean askAround(Npc n, Hunt h) {
        if (g.time < n.askAgain) return false;
        Actor sought = g.actor(h.target);
        if (sought == null) return false;
        Npc best = null; float bd = 7;
        for (Npc w : g.npcs) {
            if (w == n || w.id == h.target || !w.alive || !w.loaded || w.asleep() || w.reacting || w.watch() || w.hostileToPlayer) continue;
            if (w.goal == Goal.FLEE || w.goal == Goal.FIGHT || w.goal == Goal.HIDE || g.law.inCustody(w)) continue;
            Double asked = n.questioned.get(w.id);
            if (asked != null && g.time - asked < 90) continue;
            float d = n.distTo(w);
            if (d < bd && ai.canSee(n, w)) { bd = d; best = w; }
        }
        if (best == null) { n.askAgain = g.time + 2; return false; }
        if (bd > 2.6f) { goTo(n, best.x, best.y, best.z, false, 2.2f); n.lastOutcome = "going to ask " + best.name + " about " + sought.name; return true; }
        Npc w = best;
        n.questioned.put(w.id, g.time);
        n.askAgain = g.time + 6;
        ai.desire(n, AiSystem.A_HOLD);
        n.wantYaw = (float) Math.atan2(-(w.x - n.x), -(w.z - n.z));
        w.wantYaw = (float) Math.atan2(-(n.x - w.x), -(n.z - w.z));
        String name = g.city.reportName(n, sought.id);
        boolean named = name != null;
        String who = named ? name : "anyone suspicious";
        ai.say(n, pickLine(n, "Have you seen " + who + "?", "I'm looking for " + who + ". Seen them?", "You there - " + (named ? who + ". Have they been by?" : "seen anyone suspicious come by?")));
        // what they remember: their last clear sight of the player (kept), or of anyone else the passing awareness
        Npc.Sighting last = sought == g.player ? w.playerSighting : null;
        Stealth.Aware glimpse = w.aware.get(h.target);
        float sx = last != null ? last.x() : glimpse != null ? glimpse.x : 0, sz = last != null ? last.z() : glimpse != null ? glimpse.z : 0;
        double seenAt = last != null ? last.at() : glimpse != null ? glimpse.seenAt : -99;
        boolean saw = seenAt > -90 && g.time - seenAt < 900;
        // what they think of the one sought decides whether they say: a friend covers for them
        boolean covers = sought == g.player && ai.rumors.opinion(w) > 0.55f && w.crimeKnown(sought.id) == null;
        if (!saw || covers) {
            ai.say(w, covers ? pickLine(w, "No. Haven't seen anyone like that.", "Can't say I have.") : pickLine(w, "No, sorry.", "Not that I've noticed.", "Haven't seen them today."));
            n.lastOutcome = "asked " + w.name + " about " + sought.name + ": " + (covers ? "nothing (covering for them)" : "not seen");
            g.state.commit("WitnessQuestioned", n.id, w.id, n.homeJurisdiction, 0, sought.name + ": nothing");
            return true;
        }
        float ago = (float) (g.time - seenAt);
        String when = ago < 30 ? "just now" : ago < 120 ? "a minute or two ago" : ago < 420 ? "a few minutes ago" : "a while back";
        float dx = sx - w.x, dz = sz - w.z;
        String where = Math.hypot(dx, dz) < 4 ? "right around here" : "off to the " + compass(dx, dz) + " of here";
        ai.say(w, pickLine(w, "Yeah, " + when + " - " + where + ".", "I saw them " + when + ", " + where + ".", "Yes! " + where.substring(0, 1).toUpperCase() + where.substring(1) + ", " + when + "."));
        boolean newer = seenAt > h.clueAt;
        if (newer) {
            h.clue(sx, sz, 0, 0, seenAt);
            h.patience = Math.max(h.patience, (float) (g.time - seenAt) + 60);
            h.source = w.id;
        }
        n.lastOutcome = "asked " + w.name + " about " + sought.name + ": seen " + when + " at (" + (int) sx + ", " + (int) sz + ")" + (newer ? " - searching there" : " - no newer than what I had");
        g.state.commit("WitnessQuestioned", n.id, w.id, n.homeJurisdiction, 0, String.format("%s seen %.0fs ago at (%.0f, %.0f)%s", sought.name, ago, sx, sz, newer ? ", search moved" : ""));
        return true;
    }


    private static String compass(float dx, float dz) {
        // the test map's north is -z
        double a = Math.toDegrees(Math.atan2(dx, -dz));
        String[] names = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
        return names[(int) Math.floorMod(Math.round(a / 45), 8)];
    }

    private String pickLine(Npc n, String... lines) { String line = ai.fresh(n, lines); return line != null ? line : lines[(int) Math.floorMod(n.id * 31 + (long) (g.time / 7), lines.length)]; }

    /** Whether someone could stand at a spot: open cells at body height, ground beneath, inside the map. */
    /** The nearest ground one can stand on within three metres of a spot (rings outward), or null. */
    /** (0.3.1) The same on a given floor (NaN: the ground floor). */
    private float[] nearestStandable(float x, float y, float z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int ring = 1; ring <= 3; ring++)
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                if (standable(bx + dx + 0.5f, y, bz + dz + 0.5f)) return new float[]{bx + dx + 0.5f, bz + dz + 0.5f};
            }
        return null;
    }

    private boolean standable(float x, float z) { return standable(x, Float.NaN, z); }
    private boolean standable(float x, float y, float z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), f = Float.isFinite(y) ? Math.round(y) : rpg.world.Ground.cell(x, z);
        if (bx < 1 || bz < 1 || bx >= rpg.world.WorldMap.active().sizeX - 1 || bz >= rpg.world.WorldMap.active().sizeZ - 1) return false;
        return !g.vox.solid(bx, f, bz) && !g.vox.solid(bx, f + 1, bz) && g.vox.solid(bx, f - 1, bz);
    }

    /** The next spot to check: inside the area, reachable, out of its present sight, by cover, not already being checked. */
    private boolean pickSearchSpot(Npc n, Hunt h) {
        float r = h.radius(g.time);
        float sp = (float) Math.hypot(h.vx, h.vz);
        // the search drifts the way they were going
        float cx = h.x + (sp > 0.3f ? h.vx / sp * Math.min(r * 0.5f, 5) : 0), cz = h.z + (sp > 0.3f ? h.vz / sp * Math.min(r * 0.5f, 5) : 0);
        java.util.Random rnd = new java.util.Random(n.id * 31 + h.checked * 7919L + (long) (h.startedAt * 10));
        float bestScore = -1e9f, bx = 0, bz = 0;
        float ey = n.eyeY();
        for (int i = 0; i < 18; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * r;
            float x = cx + (float) (Math.cos(a) * d), z = cz + (float) (Math.sin(a) * d);
            if (!standable(x, z)) continue;
            x = (float) Math.floor(x) + 0.5f; z = (float) Math.floor(z) + 0.5f;
            float score = 0;
            if (h.triedNear(x, z, 2.5f)) continue;
            // somewhere it cannot see from here is somewhere they could be
            if (!g.vox.sight(n.x, ey, n.z, x, rpg.world.Ground.at(x, z) + 1.0f, z)) score += 3;
            // (0.3.5) where someone would hide: tall grass and bushes, under a roof
            if (g.foliage != null && (g.foliage.tallGrassAt(x, z) || g.foliage.plantAt(x, z, 0.9f) != null)) score += 2.2f;
            if (g.vox.solid((int) Math.floor(x), rpg.world.Ground.cell((int) Math.floor(x), (int) Math.floor(z)) + 3, (int) Math.floor(z)) || g.vox.solid((int) Math.floor(x), rpg.world.Ground.cell((int) Math.floor(x), (int) Math.floor(z)) + 4, (int) Math.floor(z))) score += 1.4f;
            // cover: walls, bushes and trees round the spot
            int cover = 0;
            for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++) if ((ox != 0 || oz != 0) && g.vox.solid((int) Math.floor(x) + ox, rpg.world.Ground.cell((int) Math.floor(x) + ox, (int) Math.floor(z) + oz), (int) Math.floor(z) + oz)) cover++;
            score += Math.min(4, cover) * 0.6f;
            score -= (float) Math.hypot(x - n.x, z - n.z) * 0.06f;
            // not where another searcher is already looking
            for (Npc o : g.npcs) if (o != n && o.hunt != null && o.hunt.target == h.target && o.hunt.hasPoint && Math.hypot(o.hunt.px - x, o.hunt.pz - z) < 4) score -= 3;
            if (Math.hypot(x - n.x, z - n.z) < 2) score -= 2;
            if (score > bestScore) { bestScore = score; bx = x; bz = z; }
        }
        if (bestScore <= -1e8f) { h.triedN = 0; return false; }   // every near spot has been tried: the next pass looks again
        h.px = bx; h.pz = bz; h.hasPoint = true;
        // the cover beside it, to look into on arrival
        h.coverYaw = 0;
        for (int ox = -1; ox <= 1 && h.coverYaw == 0; ox++) for (int oz = -1; oz <= 1; oz++)
            if ((ox != 0 || oz != 0) && g.vox.solid((int) Math.floor(bx) + ox, rpg.world.Ground.cell((int) Math.floor(bx) + ox, (int) Math.floor(bz) + oz), (int) Math.floor(bz) + oz)) { h.coverYaw = (float) Math.atan2(-ox, -oz); if (h.coverYaw == 0) h.coverYaw = 1e-3f; break; }
        return true;
    }

    public void resetJob(Npc n) { if(n.job!=null)n.job.cancel();n.job=null; if (g.repairs != null) g.repairs.release(n); }

    /**
     * Mending (gamefixes: broken fences, windows and the like put back by the people whose trade it is): the next thing
     * broken that this person can mend (Repairs.claim) - walk to it, work at it a few seconds with the hands busy at the
     * spot, and put it back. Returns false when there is nothing for them to mend.
     */
    boolean mend(Npc n) {
        if(n.working!=null && n.working.action.equals("repair")){ai.desire(n,AiSystem.A_HOLD);return true;}
        var d = g.repairs.claim(n);
        if (d == null) return false;
        float[] at = g.repairs.standSpot(n, d);
        if (at == null) { g.repairs.abandon(n); return false; }
        // (0.4.5, gamefixes: broken glass was never mended - a window past the mender's daily round turned them back
        // to their own door, where they "mended" it from a hundred metres off) a repair is an errand: it goes where it must
        n.errand = true;
        boolean there;
        try { there = goTo(n, at[0], at[1], false, 0.9f); } finally { n.errand = false; }
        if (!there) {
            // (0.4.5, gamefixes: broken glass was never mended) a side of the wall that will not be walked to is given up
            // for the other: the next spot to work from, inside or out, until none is left
            String o = n.lastOutcome == null ? "" : n.lastOutcome;
            n.routeNote = o;
            if (o.startsWith("no traversable") || o.startsWith("no way there") || o.startsWith("looking for supported")) { g.repairs.tryOtherSpot(n, d); return true; }
            n.lastOutcome = "on the way to mend the broken " + (d.glass() ? "window" : "timber") + " at (" + d.x() + ", " + d.z() + ")"; return true;
        }
        n.wantYaw = (float) Math.atan2(-(d.x() + 0.5f - n.x), -(d.z() + 0.5f - n.z));
        ai.desire(n, AiSystem.A_HOLD);
        n.lootStarted=g.time;n.lootUntil=g.time+3.5;n.reachX=d.x()+0.5f;n.reachY=d.y()+0.5f;n.reachZ=d.z()+0.5f;
        float dx=n.x-n.reachX,dy=n.eyeY()-n.reachY,dz=n.z-n.reachZ;
        float distance=Math.max(Math.abs(dx),Math.max(Math.abs(dy),Math.abs(dz)));
        if(distance>.52f){n.reachX+=dx*.52f/distance;n.reachY+=dy*.52f/distance;n.reachZ+=dz*.52f/distance;}
        var site=new rpg.interact.WorldObject(d.key()^(1L<<62),"repair_site","Damaged building",n.reachX,n.reachY,n.reachZ) {
            public java.util.List<rpg.interact.Option> options(Rpg world,Actor actor){return java.util.List.of();}
            public rpg.interact.Result perform(Rpg world,Actor actor,String action,long request){return rpg.interact.Result.no("Repair work is already assigned.");}
            public boolean exists(){return g.repairs.contains(d.key());}
        };
        g.interact.begin(new rpg.interact.Work(n,site,"repair","Repairing",3.5f,false,g.time,()->{
            boolean done=g.repairs.mend(n,d);n.lootUntil=-99;n.nextThink=0;
            if(!done)g.repairs.abandon(n);
            n.lastOutcome=done?"completed a repair":"repair interrupted";
            return done?rpg.interact.Result.ok():rpg.interact.Result.no("The repair is no longer available.");
        }));
        n.lastOutcome="mending the "+(d.glass()?"window":"timber");
        return true;
    }

    private void work(Npc n,float dt) {
        if(n.profession!=null) { jobs.tick(n,dt); return; }
        switch (n.role) {
            case WORKER -> { if (!mend(n) && goTo(n, n.postX, n.postZ, false, 0.8f)) { holdFacingPlayer(n); n.lastOutcome = "at their post"; } }
            case VAGRANT -> {
                Npc neighbor = ai.partnerFor(n);
                if (neighbor != null && n.hunger > 0.3f) { if (goTo(n, neighbor.x, neighbor.y, neighbor.z, false, 1.7f)) { holdFacingPlayer(n); if (g.time - n.lastDialogAt > 30) { ai.say(n, "Spare a little change for something to eat?"); n.lastDialogAt = g.time; } } }
                else if (goTo(n, n.postX, n.postZ, false, 1)) ai.desire(n, AiSystem.A_IDLE);
            }
            // (0.4.8) there: at their post (the word "on the way" lingered on someone long since arrived)
            default -> { if (goTo(n, n.postX, n.postZ, false, 0.8f)) { holdFacingPlayer(n); n.lastOutcome = "at their post"; } }
        }
    }




    private void holdFacingPlayer(Npc n) {
        ai.target(n, g.player.body);
        ai.desire(n, Math.hypot(g.player.x - n.x, g.player.z - n.z) < 6 ? AiSystem.A_HOLD : AiSystem.A_IDLE);
    }


    private void patrol(Npc n) {
        if (n.seatFurniture != 0) seating.stand(n);
        n.leisure = Npc.Leisure.NONE;
        n.leisureBlend = 0;
        if (n.routine != null) {
            n.routine.beatSeat = 0;
            n.routine.beatUntil = -1;
            n.routine.doing = "walking the beat";
        }
        float[][] round = Places.patrol(n.homeJurisdiction);
        float[] p = round[n.patrolIndex % round.length];
        // (0.4.6, gamefixes: NPC AI must work 100% - a guard stood "reconsidering a blocked route" to a patrol point no
        // route reaches) a point of the round that cannot be reached is passed over for the next
        if (n.lastOutcome != null && (n.lastOutcome.startsWith("no traversable") || n.lastOutcome.startsWith("no way there")) && Math.hypot(n.failX - p[0], n.failZ - p[1]) < 1.5f) {
            n.patrolIndex++; n.failStreak = 0; n.navPauseUntil = 0; n.legs = null; n.lastOutcome = "passed over an unreachable patrol point";
            return;
        }
        if (g.time < n.navPauseUntil && n.failStreak > 0 && Math.hypot(n.failX - p[0], n.failZ - p[1]) < 1.5f) { n.patrolIndex++; n.failStreak = 0; n.navPauseUntil = 0; n.legs = null; return; }
        if (goTo(n, p[0], p[1], false, 1.0f)) {
            if (n.busyUntil < g.time - 3) {
                n.busyUntil = g.time + 2;
                int check = Math.floorMod(n.id + n.patrolIndex, 3);
                if (check == 0 && n.speech == null) ai.say(n, "Dispatch, checking in on foot.");
                else if (check == 1) {
                    for (Npc other : g.npcs) {
                        if (other == n || !other.loaded || !other.alive || other.watch() || other.distTo(n)>5 || !ai.canSee(n,other)) continue;
                        n.wantYaw = (float)Math.atan2(n.x-other.x,n.z-other.z);
                        if (n.speech == null) ai.say(n, "Everything all right here?");
                        break;
                    }
                } else n.wantYaw = n.yaw + 1.2f;
            }
            if (g.time > n.busyUntil) { int was = n.patrolIndex % round.length; n.patrolIndex = nextPatrol(n, round); n.busyUntil = g.time - 10; n.lastOutcome = "reached patrol point " + was; }
        }
    }
    /**
     * the next point of the round: in order, except that a district where local control has just changed hands
     * draws the patrol - from a quiet point they head for the next point of the round that lies in it.
     */
    private int nextPatrol(Npc n, float[][] round) {
        int next = n.patrolIndex + 1;
        var ops = g.city.factionOps;
        float[] here = round[n.patrolIndex % round.length];
        if (ops.hot(dark.law.Enforcement.district(here[0], here[1]))) return next;
        for (int k = 0; k < round.length; k++) {
            float[] p = round[(next + k) % round.length];
            if (ops.hot(dark.law.Enforcement.district(p[0], p[1]))) { n.lastOutcome = "heading for a district in trouble"; return next + k; }
        }
        return next;
    }

    /** Food in hand is eaten where they stand; with none, a drink and a bite at home. */
    private void eat(Npc n) {
        // (0.3.3, gamefixes: the simulation running dynamically) fed is fed: the meal ends the errand
        if (n.hunger <= 0.01f) { ai.desire(n, AiSystem.A_IDLE); n.goal = Goal.IDLE; n.nextThink = 0; return; }
        ItemStack food = null;
        for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (food == null && s.def.heal > 0) food = s;
        if (food == null) {
            if (!goTo(n, n.homeX, homeLevel(n), n.homeZ, false, 1.2f)) return;
            ai.desire(n, AiSystem.A_IDLE);
            n.lastOutcome = "ate at home";
            n.hunger = 0;
            return;
        }
        ai.desire(n, AiSystem.A_IDLE);
        n.takeItems(food.def, 1);
        g.state.burn(food.def, 1);
        g.state.commit("NpcAte", n.id, 0, Places.jurisdiction(n.x, n.z), 0, food.def.name);
        n.lastOutcome = "ate " + food.def.name.toLowerCase();
        rpg.render.Faces.react(g, n, rpg.render.Faces.Mood.HAPPY, 2);
        n.hunger = 0;
    }

    /** (0.4.7) How far from home a seat is looked for (m), and from a talk a bench (m). */
    static final float HOME_SEAT_REACH = rpg.Tuning.f("ai.homeSeatReach", 9f), BENCH_REACH = rpg.Tuning.f("ai.benchReach", 7f);

    /** (0.5.0) How long, in game minutes, a conversation partner is walked after before they are let go on their way. */
    static final float SOCIAL_CHASE = rpg.Tuning.f("ai.socialChase", 30f), SOCIAL_STALL = rpg.Tuning.f("ai.socialStall", 10f);

    private void socialize(Npc n) {
        Npc p = ai.partnerFor(n);
        if (p == null) { n.lastOutcome = "no one to talk to"; n.social = 0.3f; return; }
        if (n.socialPartner != p.id || n.socialSide == 0) n.socialSide = n.x > p.x ? 1.4f : -1.4f;
        if (n.socialPartner != p.id) { n.socialSince = g.state.minutes; n.socialStallX = n.x; n.socialStallZ = n.z; n.socialStallAt = g.time; }
        n.socialPartner = p.id;
        // (0.4.7) a bench close by the two of them: they sit on it to talk
        rpg.objects.Furniture bench = n.seatFurniture != 0 && g.objects.get(n.seatFurniture) instanceof rpg.objects.Furniture held ? held : null;
        if (bench == null && n.distTo(p) < BENCH_REACH * 1.5f) {
            var near = seatNear(n, (n.x + p.x) / 2, n.y, (n.z + p.z) / 2, BENCH_REACH, false);
            if (near != null && near.kind != rpg.objects.Furniture.Kind.CHAIR) bench = near;
        }
        if (bench != null && seating.sitOn(n, bench)) {
            if (n.chatUntil < g.time - 1) { n.chatUntil = g.time + 6; open(n, p); }
            if (g.time >= n.chatUntil) { int told = ai.share(n, p) + ai.share(p, n); n.social = 0; p.social = 0; n.lastOutcome = "talked with " + p.name + " on a bench" + (told > 0 ? "; exchanged " + told + " pieces of news" : ""); n.chatUntil = -9; n.socialSince = g.state.minutes; }
            return;
        }
        if (!goTo(n, p.x + n.socialSide, p.y, p.z, false, 0.9f)) {
            // (0.5.2, found by the whole-world probe: an armourer stood a dozen paces from her post for half an hour,
            // her way to him stalling every six seconds) no headway toward them in ten seconds lets them be
            if (Math.hypot(n.x - n.socialStallX, n.z - n.socialStallZ) > 1.5f) { n.socialStallX = n.x; n.socialStallZ = n.z; n.socialStallAt = g.time; }
            boolean noHeadway = g.time - n.socialStallAt > SOCIAL_STALL && n.socialStallAt > 0;
            // (0.5.0, found by WeeklyLifeTest: the Provisioners' master followed a fisherman up and down the town all morning,
            // her shift and her union left behind) someone on their way somewhere is let go on it, not walked after for hours
            if (noHeadway || g.state.minutes - n.socialSince > SOCIAL_CHASE) {
                n.socialStallAt = 0;
                n.unreachable.put(p.id, g.time + 150);
                n.social = 0.3f; n.socialPartner = 0; n.nextThink = 0;
                n.lastOutcome = "let " + p.name + " go on their way";
                return;
            }
            if (g.time < n.navPauseUntil) {
                n.social = 0.3f;
                n.socialPartner = 0;
                n.nextThink = 0;
                n.lastOutcome = "postponed a conversation; no safe route to the partner";
            }
            return;
        }
        if (n.chatUntil < g.time - 1) { n.chatUntil = g.time + 5; open(n, p); }
        n.wantYaw = (float) Math.atan2(-(p.x - n.x), -(p.z - n.z));
        if (g.time >= n.chatUntil) {
            int told = ai.share(n, p) + ai.share(p, n);
            n.social = 0; p.social = 0;
            n.lastOutcome = "talked with " + p.name + (told > 0 ? "; exchanged " + told + " pieces of news" : "");
            n.chatUntil = -9; n.socialSince = g.state.minutes;
        }
    }

    /** David: Simon, your "Beats me." guy retired. The whole back-and-forth comes out of data/talk now, and they stand there till it's done. */
    private void open(Npc n, Npc p) {
        if (listens(p) && g.city.banter.meet(n, p)) { p.lookAt = n.id; n.chatUntil = Math.max(n.chatUntil, g.city.banter.until(n)); p.lookUntil = n.chatUntil; }
    }
    private boolean listens(Npc p) {
        return p.alive && p.loaded && (g.city == null || !g.city.smart.counters.queued(p)) && p.duty == null && p.hunt == null && p.fightTarget == 0 && p.investigation == null && g.interact.of(p) == null
                && (p.goal == Goal.CITY || p.goal == Goal.SOCIALIZE || p.goal == Goal.IDLE || p.goal == Goal.WANDER);
    }

    /** (DarkProject) Beyond this an officer is phoned rather than walked to (m); how long the call takes (s). */
    static final float PHONE_REPORT = 25, PHONE_CALL = 8;
    private void report(Npc n) {
        Memory m = unreportedCrime(n);
        if (m == null) return;
        Npc officer = ai.lawmanTo(m.jurisdiction, n);
        if (officer == null) { n.lastOutcome = "no officer to take word of it to"; return; }
        // the officer saw it himself: his own word is the report, made where he stands
        if (officer == n) { Result r = g.law.report(n, m, n); n.lastOutcome = "recorded " + m.kind.toLowerCase() + " he saw himself -> " + r.status(); return; }
        // (DarkProject) in the city a witness phones it in from where they stand, as people do, rather than walking off to
        // find an officer: a short call (stopped, phone to the ear), then the report reaches the department
        if (n.distTo(officer) > PHONE_REPORT || g.time-n.goalSince > PHONE_CALL && n.distTo(officer)>2.5f
                || n.distTo(officer)<=2.5f && !g.vox.sight(n.x, n.eyeY(), n.z, officer.x, officer.eyeY(), officer.z)) {   // Simon: right behind a wall isn't next to her. She stood there telling the bricks
            ai.desire(n, AiSystem.A_HOLD);
            String told = g.city == null ? null : g.city.alarm.shock.onThePhone(n, m, g.time - n.goalSince);
            String call = told != null ? told : switch ((int) Math.floorMod(n.id, 4L)) { case 0 -> "Police? I want to report a crime."; case 1 -> "Officer! Officer, over here!"; case 2 -> "Excuse me. You need to hear this."; default -> "I need to talk to somebody. Something's happened."; };
            if (n.speech == null && g.time - n.lastSaid(call) > 20) ai.say(n, call);
            n.lastOutcome = "on the phone to the police";
            if (g.time - n.goalSince < PHONE_CALL) return;
            Result r = g.law.report(n, m, officer, true);
            if (g.city != null && m.reported) g.city.alarm.shock.gotThrough(n, m);
            if (r.rejected()) { m.tryAgain = g.time + 120; n.nextThink = 0; if (g.scripted) System.out.printf("      (phone) %.1f %s hangs up on %s: %s%n", g.time, n.name, m.kind, r.reason()); }   // Simon: told no, hang up. One of them stood there on hold for a minute
            n.lastOutcome = "phoned in " + m.kind.toLowerCase() + " by " + g.nameOf(m.subject) + " -> " + r.status() + (r.reason() == null ? "" : " (" + r.reason() + ")");
            return;
        }
        if (meet(n, officer, 1.3f, 1.6f)) {
            // (0.5.0) the spot beside him counts as met a step further off than an officer is spoken to from (2.8 m): the
            // last step taken up to him, not the report refused again and again where they stood
            if (n.distTo(officer) > 2.5f && !goTo(n, officer.x, officer.y, officer.z, true, 1.4f)) return;
            Result r = g.law.report(n, m, officer);
            n.lastOutcome = "reported " + m.kind.toLowerCase() + " by " + g.nameOf(m.subject) + " to " + officer.name + " -> " + r.status() + (r.reason() == null ? "" : " (" + r.reason() + ")");
        }
    }

    /** A pickpocket at work: up to the mark unseen, a hand in their pocket, then away (a crime if anyone sees it). */
    private void steal(Npc n) {
        Npc mark = ai.stealMark(n);
        if (mark == null || ai.stealOpportunity(n) < 0.3f) { ai.desire(n, AiSystem.A_WANDER); return; }
        if (!goTo(n, mark.x, mark.y, mark.z, false, 1.2f)) return;
        if (g.interact.of(n) == null) {
            Result r = g.interact.request(n, mark, "pickpocket-direct");
            n.lastOutcome = "picking " + mark.name + "'s pocket -> " + r.status() + (r.reason() == null ? "" : " (" + r.reason() + ")");
        }
    }

    // ------------------------------------------------------------------ fighting
    /** Tactical choices each moment: close in, strike when the opening is there, guard or dodge a telegraphed blow, back off to recover, retreat when beaten. */
    /** Bare hands: the melee controller owns the guard, the brain keeps its hands off it. */
    private void block(Npc n, boolean on) {
        if (g.city != null && g.city.melee.handles(n)) return;
        g.combat.setBlock(n, on);
    }
    private void fight(Npc n, float dt) {
        Actor t = g.actor(n.fightTarget);
        if (t == null || !t.alive || (t == g.player && !g.player.alive) || ai.threatFor(n) != t) { n.fightTarget = 0; n.goal = Goal.IDLE; n.nextThink = 0; block(n, false); return; }
        // the flee lever: hurt past what they'll take, or their crew mostly down round them - they break off and run
        if (g.city != null && dark.item.CityItems.firearm(t.main()) && dark.combat.FightStyle.breaks(g, n, t)) {
            if (!"breaking off".equals(n.lastOutcome) && n.speech == null) g.ai.say(n, n.watch() ? "I'm pulling back! I'm hit bad!" : g.city.roles.crew(n.id) != null ? "Forget this - I'm out!" : "I'm getting out of here!");
            runFrom(n, t);
            n.lastOutcome = "breaking off";
            return;
        }
        float d = n.distTo(t);
        // the leash is for a chase: somebody stood a few metres off with a gun on you isn't one, wherever home is
        if (n.hostileToPlayer && d > 8 && Math.hypot(n.x - n.spawnX, n.z - n.spawnZ) > 26 && !(n.cs.lastAttacker == t.id && g.time - n.cs.lastHurt < 12)) { n.fightTarget = 0; n.goal = Goal.RETURN; n.lastOutcome = "gave up the chase (leash)"; ai.giveUp(n, t.id); return; }
        // out of sight for a heartbeat: it heads for where it last saw them, not for where they really are
        boolean visible = ai.canSee(n, t);
        // through the door first, shooting as he goes (dark.law.Raids)
        float[] in = g.city == null ? null : g.city.raids.goingIn(n);
        if (in != null) {
            block(n, false); n.legs = null;
            if (g.city.policeArms.lethal(t)) g.city.policeArms.ready(n, t);
            ai.combatGoal(n, in[0], in[1]);
            if (visible) { n.wantYaw = (float) Math.atan2(-(t.x - n.x), -(t.z - n.z)); n.pitch = (float) Math.atan2(t.chestY() - n.chestY(), Math.max(0.3f, d)); onTheMove(n, t, t.chestY()); }
            else n.wantYaw = (float) Math.atan2(-(in[0] - n.x), -(in[1] - n.z));
            n.lastOutcome = "going in, gun on them"; return;
        }
        if (!visible) {
            if (tactics.lost(n, t, null)) return;
            if (n.tactic != null && tactics.move(n, t, false)) return;
            float[] lk = ai.lastKnown(n, t);
            if (lk != null) {
                block(n, false);
                n.wantYaw = (float) Math.atan2(-(lk[0] - n.x), -(lk[1] - n.z));
                // holding a house means letting them come to you, you daft sod
                if (tactics.squads().leaves(n, lk[0], lk[1])) { ai.desire(n, AiSystem.A_HOLD); n.legs = null; n.hasGoalPos = false; n.lastOutcome = "holdout: let them come"; return; }
                ai.combatGoal(n, lk[0], lk[1]);
                n.lastOutcome = "after them - where they were last seen";
                return;
            }
            block(n, false); ai.desire(n, AiSystem.A_HOLD); return;
        }
        n.wantYaw = (float) Math.atan2(-(t.x - n.x), -(t.z - n.z));
        boolean facing = Math.abs(Actor.wrap(n.wantYaw - n.yaw)) < 0.45f;   // a blow is thrown only at what the body faces
        float targetY = t.chestY();
        if (t.reacting && t.ragdoll != 0) {
            var body = g.lastBodies.ragdoll(t.ragdoll);
            if (body != null) targetY = body.comY;
        }
        n.pitch = (float) Math.atan2(targetY - n.chestY(), Math.max(0.3f, d));
        ai.target(n, t.body);
        // cops arrest, not beat. beat/caught (or just in reach at one star) = grab. others back off while one has hold.
        if (n.watch() && g.city != null) {
            if (t == g.player && g.city.arrests.busy()) {
                block(n, false);
                ai.desire(n, AiSystem.A_HOLD);
                if (d < 2.2f) backOff(n, t, 2.6f);
                n.lastOutcome = "covering the arrest";
                return;
            }
            if (t == g.player && g.city.arrests.mayTakeHold(n, d)) {
                g.city.melee.stand(n);
                g.city.arrests.player(n, false);
                g.city.arrests.takedownsStarted++;
                n.lastOutcome = "taking the player down";
                return;
            }
            // one star: no baton. close in and go for the hold.
            if (t == g.player && g.city.enforcement.stars() == 1 && !g.city.policeArms.lethal(t) && Math.abs(t.y - n.y) < 0.8f
                    && !(g.law.bounty(t.id, n.homeJurisdiction) > 0 && !g.law.resisting(t.id, n.homeJurisdiction) && !n.provokedBy(t.id, g.time))) {
                var pf = g.city.melee.of(g.player);
                g.city.melee.stand(n);
                block(n, pf != null && pf.busy() && d < 2.2f);
                if (n.speech == null && g.time - n.lastSaid("Police! Get on the ground!") > 6) g.ai.say(n, "Police! Get on the ground!");
                if (d > 1.1f) ai.closeIn(n, t.x + (n.x - t.x) / Math.max(0.1f, d) * 0.8f, t.z + (n.z - t.z) / Math.max(0.1f, d) * 0.8f);
                else ai.desire(n, AiSystem.A_HOLD);
                n.lastOutcome = "closing in for the arrest";
                return;
            }
            if (t instanceof Npc s && g.city.apprehension.takeHold(n, s)) {
                n.lastOutcome = "taking " + s.name + " in";
                return;
            }
        }
        // the law talks before it fights: a wanted player is first told to halt, unless they resist or struck first
        // (in a lockdown there is no talking: the police attacks on sight)
        if (t == g.player && (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) && g.law.bounty(t.id, n.homeJurisdiction) > 0
                && !g.law.lockdown(n.homeJurisdiction)
                && !g.law.resisting(t.id,n.homeJurisdiction) && !(n.cs.lastAttacker == t.id && g.time - n.cs.lastHurt < 12)
                && !(n.provokedBy(t.id, g.time))) {
            block(n, false);
            // (gamefixes) an armed suspect is not handed a ticket: the officer draws and holds them at gunpoint,
            // ordering the weapon down, and only talks once it is put away. No shot unless the gun is turned on someone.
            if (g.city.policeArms.lethal(t) && !g.city.policeArms.firedRecently(t)) {
                g.city.policeArms.ready(n, t);
                if (d > 7f) { goTo(n, t.x, t.y, t.z, true, 6f); n.lastOutcome = "closing in on an armed suspect"; return; }
                ai.desire(n, AiSystem.A_HOLD);
                if (n.speech == null && g.time - n.lastSaid("Put the gun down! Now!") > 4) g.ai.say(n, "Put the gun down! Now!");
                n.lastOutcome = "holding the suspect at gunpoint";
                return;
            }
            // (0.3.5, gamefixes: the police spoke to players nowhere near them) a halt is spoken face to face - near on the
            // ground, on the same level, nothing between them - never across a wall, up to a roof or down from a ledge
            if (!g.law.withinSpeech(n, t)) { goTo(n, t.x, t.y, t.z, true, 2.2f); n.lastOutcome = "closing in to arrest"; return; }
            ai.desire(n, AiSystem.A_HOLD);
            g.law.halt(n, t);
            n.lastOutcome = "ordering the player to halt";
            return;
        }
        // (DarkProject) the police: the baton in hand, a firearm only against a lethal threat (dark.ai.PoliceArms). Chosen
        // before any manoeuvre - picked after it, a squad flanking a firing gang did it with nightsticks the whole way
        g.city.policeArms.ready(n, t);
        if (scramble(n, t)) return;
        // a locked door between them and the target: stack on it and breach it as a team (dark.law.Breaches)
        if (g.city.breaches.hold(n, t)) return;
        if (d > 3.5f && tactics.move(n, t, true)) { onTheMove(n, t, targetY); return; }
        ItemDef main = n.main();
        // (a firearm is held as a crossbow is, but loads from its own magazine, not the ammunition slot)
        if (main != null && (main.family == ItemDef.Family.BOW || main.family == ItemDef.Family.CROSSBOW) && n.eq.get(ItemDef.Slot.AMMO) == null && !(dark.item.CityItems.firearm(main))) {
            ItemStack weapon = n.eq.get(ItemDef.Slot.MAIN);
            if (n.canStore(weapon)) { n.eq.set(ItemDef.Slot.MAIN, null); n.store(weapon); }
            else { n.eq.set(ItemDef.Slot.MAIN, null); g.objects.drop(weapon, n.x, n.y + 0.1f, n.z); }
            for (var grid : n.grids()) for (ItemStack spare : grid.stacks()) if (n.main() == null && spare.def.equippable() && spare.def.slot == ItemDef.Slot.MAIN && spare.def.reach > 0 && spare.def.family != ItemDef.Family.BOW && spare.def.family != ItemDef.Family.CROSSBOW)
                g.items.equipFirst(n, spare.def, ItemDef.Slot.MAIN, g.state.newRequestId());
            main = n.main(); n.cs.draw = 0; n.cs.aim = 0;
        }
        boolean archer = main != null && (main.family == ItemDef.Family.BOW || main.family == ItemDef.Family.CROSSBOW);
        float reach = main == null || archer ? 0.6f : main.reach;
        boolean hasGuard = main == null && n.off() == null || n.off() != null && n.off().family == ItemDef.Family.SHIELD || main != null && main.guard > 0 && !archer;
        // what the opponent is doing, as an eye would read it
        boolean telegraph = t.cs.phase == Actor.Combat.Phase.WINDUP && d < 3.2f;
        float reaction = Math.max(0.05f, 0.22f - n.skills.level(rpg.skill.Skill.DEFENSE) * 0.002f);
        boolean readIt = (telegraph && t.cs.t >= reaction) || t.cs.phase == Actor.Combat.Phase.ACTIVE && d < 3.2f;
        // bare-handed NPCs defend through the melee controller, not the old weapon dodge
        boolean fists = g.city != null && g.city.melee.handles(n);
        boolean opening = (t.cs.phase == Actor.Combat.Phase.RECOVER || t.cs.staggered > 0) && (!fists || g.city.melee.pounces(n, t));   // Chris: everybody jumped on every miss, so everybody fought the same
        float[] temper = fists ? g.city.melee.temper(n) : null; float hangs = fists ? g.city.melee.hangs(n) : 0;
        // (0.4.9, gamefixes: fighters a step apart in height swung at the air) a blow is thrown only at someone within
        // the arm's reach up or down; further above or below, the way up (or down) to them is taken first
        boolean level = Math.abs(t.y - n.y) < LEVEL_REACH + reach * 0.4f;
        String choice;
        float[] flank;
        if (archer) {
            n.pitch=(float)Math.atan2(targetY-n.eyeY(),Math.max(0.3f,d));
            // Todd: in somebody's front room with a gun on him there's no tidying up the angle. If nobody's stood right in front of it, he fires
            boolean pushing = d < 6 && g.city != null && g.city.raids.pushing(n) && t.cs.aim > .35f && !g.city.raids.mateInLine(n, t);
            Actor between = d < 5 ? null : g.combat.inLineOfFire(n, t);
            // (DarkProject) a trained shooter checks the whole danger zone, the backstop included, at any range
            boolean disciplined = (n.watch() || n.soldier) && dark.item.CityItems.firearm(main);
            if (between == null && disciplined && !pushing) between = g.city.firearms.unsafeShot(n, t);
            // (dark.law.Military) soldiers shoot from their own spot on the line. no barging about looking for an angle
            float[] line = n.soldier && disciplined ? g.city.military.station(n, t) : null;
            float offLine = line == null ? 0 : (float) Math.hypot(line[0] - n.x, line[1] - n.z);
            if (line != null) n.shotsHere = 0;
            if (line != null && offLine > 1.5f && !n.cs.busy() && (d < 7 || offLine > 9 || between != null || inLineOfFire(n, t) != null)) {
                choice = "onto the firing line"; n.cs.draw = 0; n.asideSince = -1;
                goTo(n, line[0], line[1], true, 0.8f);
            }
            else if (line != null && between != null && !ai.hostile(n, between)) {
                choice = "on the line, " + between.name + " in the way"; n.cs.draw = 0; n.asideSince = -1;
                ai.desire(n, AiSystem.A_HOLD);
                n.wantYaw = (float) Math.atan2(-(t.x - n.x), -(t.z - n.z));
            }
            else if (d < 5 && !(g.city != null && (g.city.raids.pushing(n) || g.city.raids.standing(n))) && !backsOut(n, t, 9)) { choice = "back off to shooting range"; backOff(n, t, 9); }
            else if (between != null && !ai.hostile(n, between) && n.asideSince >= 0 && g.time - n.asideSince > 8) {
                // (0.3.3, gamefixes: everyone performing their duties) no clear line to be had: a hunter spent a whole
                // afternoon stepping round a wolf lying behind its packmate. A mark that is not coming for them is let be;
                // one that is, is met at close quarters
                n.asideSince = -1;
                if (n.cs.lastAttacker == t.id && g.time - n.cs.lastHurt < 15 || t.cs.phase != Actor.Combat.Phase.IDLE && d < 8) { choice = "close the distance"; goTo(n, t.x, t.y, t.z, true, 1.5f); }
                // (0.3.7, gamefixes: bounty hunters stood and stared) only a beast that is not coming for them is let be.
                // A person they are after is not given up because their own side stands in the line: they go round the
                // crowd to the side the blocker is not on, and shoot from there
                else if (!(t instanceof rpg.animal.Animal)) {
                    choice = "round the crowd for a clear shot";
                    float side = ((between.x - n.x) * (t.z - n.z) - (between.z - n.z) * (t.x - n.x)) > 0 ? 1 : -1;
                    float ang = (float) Math.atan2(n.z - t.z, n.x - t.x) + side * FRESH_ANGLE, r = Math.max(7, Math.min(13, d));
                    float gx = t.x + (float) Math.cos(ang) * r, gz = t.z + (float) Math.sin(ang) * r;
                    if (!standable(gx, gz)) { ang -= side * FRESH_ANGLE * 2; gx = t.x + (float) Math.cos(ang) * r; gz = t.z + (float) Math.sin(ang) * r; }
                    goTo(n, gx, gz, true, 0.8f);
                }
                else { n.fightTarget = 0; n.goal = Goal.IDLE; n.nextThink = 0; block(n, false); ai.giveUp(n, t.id); n.lastOutcome = "no clear shot; let it be"; return; }
            }
            else if (between != null && !ai.hostile(n, between)) {
                // someone of no quarrel stands in the line: hold the shot and step aside to a clear one (the side away
                // from them), rather than loose through them
                if (n.asideSince < 0) n.asideSince = g.time;
                choice = "step aside for a clear shot";
                n.cs.draw = Math.max(0, n.cs.draw - dt);
                float lx = t.z - n.z, lz = -(t.x - n.x), ll = (float) Math.max(0.01, Math.hypot(lx, lz));
                float side = (between.x - n.x) * lx + (between.z - n.z) * lz > 0 ? -1 : 1;
                goTo(n, n.x + lx / ll * side * 2.5f, n.z + lz / ll * side * 2.5f, false, 0.4f);
            }
            else if (!pushing && n.shotsHere >= 2 && n.cs.draw <= 0 && Math.hypot(n.x - n.shotFromX, n.z - n.shotFromZ) < 2.5f) {
                // two loosed from here: a fresh angle before the next (a mark that has dodged twice from one spot will
                // again) - round the mark at the range one has, to the side one is already moving
                choice = "move for a fresh angle";
                float ang = (float) Math.atan2(n.z - t.z, n.x - t.x) + ((n.id & 1) == 0 ? 0.75f : -0.75f), r = Math.max(7, Math.min(13, d));
                float gx = t.x + (float) Math.cos(ang) * r, gz = t.z + (float) Math.sin(ang) * r;
                if (!standable(gx, gz)) { ang -= ((n.id & 1) == 0 ? 1.5f : -1.5f); gx = t.x + (float) Math.cos(ang) * r; gz = t.z + (float) Math.sin(ang) * r; }
                if (tactics.squads().leaves(n, gx, gz) || goTo(n, gx, gz, true, 0.8f) || !standable(gx, gz)) n.shotsHere = 0;
            }
            else if (!n.cs.busy() && inLineOfFire(n, t) instanceof Actor blocked && (n.watch() || n.soldier || blocked instanceof Npc mate && Squads.crew(n, mate))) {
                // (gamefixes: no police round strikes another officer) someone between the muzzle and the mark - a partner, a
                // bystander: the finger off the trigger and a step to the side for a clean line, calling it once
                Actor inWay = inLineOfFire(n, t);
                choice = "hold fire - " + inWay.name + " in the line";
                n.cs.draw = 0;
                if (n.speech == null && (n.id + (long) (g.time * 2)) % 7 == 0) g.ai.say(n, inWay instanceof Npc w && (w.watch() || w.soldier) ? "You're in my line! Move!" : "Get down! Out of the way!");
                float ang = (float) Math.atan2(n.z - t.z, n.x - t.x) + ((n.id & 1) == 0 ? 0.5f : -0.5f), r = Math.max(4, Math.min(12, d));
                float gx = t.x + (float) Math.cos(ang) * r, gz = t.z + (float) Math.sin(ang) * r;
                if (!standable(gx, gz)) { ang -= ((n.id & 1) == 0 ? 1.0f : -1.0f); gx = t.x + (float) Math.cos(ang) * r; gz = t.z + (float) Math.sin(ang) * r; }
                goTo(n, gx, gz, true, 0.6f);
            }
            else if (n.cs.draw > 0 || (!n.cs.busy() && g.vox.sight(n.x, n.eyeY(), n.z, t.x, t.chestY(), t.z))) {
                choice = "draw and shoot"; n.asideSince = -1;
                ai.desire(n, AiSystem.A_HOLD);
                // the mark led, the drop allowed for; loosed only once the body is round to it, with a hand as steady as
                // the shooter's Archery makes it
                float[] aim = g.combat.leadAim(n, t, targetY);
                n.wantYaw = aim[0];
                float wobble = (1 - Math.min(99, n.skills.level(Skill.ARCHERY)) / 99f) * 0.035f;
                long seed = n.id * 31 + g.combat.shots;
                float ey = ((seed * 2654435761L >>> 16) % 1000 / 1000f - 0.5f) * 2 * wobble, ep = ((seed * 40503L >>> 8) % 1000 / 1000f - 0.5f) * 2 * wobble;
                boolean onIt = Math.abs(Actor.wrap(aim[0] - n.yaw)) < 0.12f;
                if (Math.hypot(n.x - n.shotFromX, n.z - n.shotFromZ) > 2.5f) { n.shotFromX = n.x; n.shotFromZ = n.z; n.shotsHere = 0; }
                if (main.family == ItemDef.Family.CROSSBOW) {
                    // (0.3.7, gamefixes: NPCs did not aim a crossbow) brought up to the cheek over a moment and loosed only
                    // from there - it snapped level and shot in the same frame
                    if (g.combat.armsReady(n)) n.cs.aim = Math.min(1, n.cs.aim + dt * AIM_EASE * 2);
                    if (n.cs.reload <= 0 && onIt && n.cs.aim >= 0.85f && g.combat.shootCrossbow(n, aim[0] + ey, aim[1] + ep)) n.shotsHere++;
                } else n.cs.draw = Math.min(1, n.cs.draw + dt / 1.1f);
                if (n.cs.draw >= 1 && onIt) { if (g.combat.shoot(n, aim[0] + ey, aim[1] + ep, 1)) n.shotsHere++; n.cs.draw = 0; }
            } else { choice = "find a line of sight"; goTo(n, t.x, t.y, t.z, false, 6); }
        } else if (n.hp < n.maxHp() * 0.45f && hasFood(n) && d > 3.5f && !n.cs.busy()) {
            choice = "eat to recover";
            eatInFight(n);
        } else if (d < (fists ? .72f : Math.min(0.55f, reach * 0.5f)) && !n.cs.busy()) {
            // pressed chest to chest: no blow can be thrown from there - a step back makes room for one (to well past
            // reach: the way back in passes through striking distance; a target nearer than a cell would not move him)
            choice = "make room";
            block(n, false);
            backOff(n, t, fists ? 1.4f : Math.max(1.6f, reach + 0.9f));
        } else if (readIt && hasGuard && n.stamina > 15 && (t.cs.move != Move.HEAVY || n.off() != null) && !fists) {
            choice = "guard against " + t.cs.move;
            block(n, true);
            ai.desire(n, AiSystem.A_HOLD);
        } else if (readIt && n.stamina > g.cfg.staminaDodge + 5 && !fists) {
            choice = "dodge the " + t.cs.move;
            block(n, false);
            float ax = n.x - t.x, az = n.z - t.z, l = Math.max(0.01f, (float) Math.hypot(ax, az));
            float side = (n.id & 1) == 0 ? 1 : -1;
            g.combat.dodge(n, ax / l * 0.6f - az / l * side, az / l * 0.6f + ax / l * side);
        } else if (!opening && !n.cs.busy() && (flank = flankSpot(n, t, reach)) != null) {
            // (0.3.7, gamefixes: people in a group should flank and come at the player from behind) the foe is squared up
            // to one of their side: round to its back, out of its eyeline, and strike from there
            choice = "round behind " + t.name;
            block(n, false);
            ai.combatGoal(n, flank[0], flank[1]);
            if (Math.hypot(n.x - t.x, n.z - t.z) > 4.5f) ai.desire(n, ai.pace(n, flank[0], flank[1], 0));
        } else if (d < reach + 4 && !opening && !behind(t, n) && !ai.mayPress(n, t, reach)) {
            // (0.3.0) two already press it: wait a turn on the ring round it, guard up, each at their own place on it
            choice = "wait my turn on the ring";
            block(n, hasGuard && d < reach + 2.5f);
            float ring = reach + 2.2f, ang = (float) (Math.atan2(n.z - t.z, n.x - t.x) + Math.sin(g.time * 0.7 + n.id) * 0.35);
            ai.combatGoal(n, t.x + (float) Math.cos(ang) * ring, t.z + (float) Math.sin(ang) * ring);
        } else if (!level && d < reach + 2.5f && !archer) {
            choice = "find a way " + (t.y > n.y ? "up" : "down") + " to " + t.name;
            block(n, hasGuard);
            if (!goTo(n, t.x, t.y, t.z, true, Math.max(1.0f, reach))) ai.desire(n, ai.pace(n, t.x, t.z, 0));
        } else if (fists && d < 2.2f && !n.cs.busy() && !g.city.melee.finishes(n, t)) {
            choice = "let them get up";   // Chris: not everybody puts the boot in
            block(n, false);
            if (d < 1.4f) backOff(n, t, 1.8f); else ai.desire(n, AiSystem.A_HOLD);
        } else if (fists && facing && d <= 1.5f && !n.cs.busy() && !opening && g.city.melee.baits(n, t)) {
            choice = "wait for theirs";
            block(n, false);
            circle(n, t, hangs);
        } else if (facing && d <= Math.max(reach + (fists ? .95f : .55f), hangs + .45f) && !n.cs.busy() && !opening && g.time < n.nextSwingAt) {
            // (0.3.0) between blows: a step to the side, guard up - not a blow the instant one is ready, nor standing still
            choice = "measure the next blow";
            block(n, hasGuard && t.cs.phase != Actor.Combat.Phase.IDLE);
            // Chris: arm's length plus a step. A pushy one walks straight at you, a quiet one straight away from you, the rest go round
            if (fists && temper[0] > .5f) ai.closeIn(n, t.x + (n.x - t.x) / Math.max(.1f, d) * hangs, t.z + (n.z - t.z) / Math.max(.1f, d) * hangs);
            else if (fists && temper[1] > .5f) backOff(n, t, hangs);
            else circle(n, t, fists ? hangs : reach + 0.25f);
        } else if (facing && !n.cs.busy() && d <= reach + (fists ? .95f : .55f) && (opening || n.stamina > 12 && !t.cs.blocking)) {
            boolean heavy = opening || t.cs.blocking || n.role == Npc.Role.THUG && (n.id + (long) (g.time * 2)) % 3 == 0;
            // one star, no gun on them: cops go hands-on, they don't throw punches
            if (n.watch() && t == g.player && g.city != null && g.city.enforcement.stars() == 1 && !g.city.policeArms.lethal(t)) {
                ai.closeIn(n, t.x, t.z); ai.desire(n, AiSystem.A_HOLD);
                n.lastOutcome = "closing in for the arrest";
                return;
            }
            choice = heavy ? "heavy blow into the opening" : "quick strike";
            block(n, false);
            // (dark.melee) bare hands go through the contextual melee controller (the same as the player's); a weapon swings as before
            // fists go through the melee controller only. if it says no (tired, combo done) they just don't swing
            if (g.city != null && g.city.melee.handles(n)) g.city.melee.npcAttack(n, t, heavy);
            else g.combat.attack(n, false, heavy ? Move.HEAVY : CombatSystem.lightMove(n, false));
            ai.desire(n, AiSystem.A_HOLD);
            // the tempo: a beat before the next, shorter the better the fighter - and the turn passed on now and then
            float skill = Math.min(1, n.skills.level(Skill.ATTACK) / 80f);
            n.nextSwingAt = g.time + 0.35 + (0.55 - 0.35 * skill) * (0.5 + 0.5 * Math.abs(Math.sin(g.time * 3.1 + n.id)));
            if (fists) n.nextSwingAt = g.time + (n.nextSwingAt - g.time) * g.city.melee.tempo(n);
            if (g.time + 1.2 > n.pressUntil) ai.yieldPress(n);
        } else if (n.stamina < 22) {
            choice = "back off to catch breath";
            block(n, hasGuard && d < 2.5f);
            backOff(n, t, 3.4f);
        } else if (t.cs.blocking && d <= reach + 1.2f) {
            choice = "circle the guard";
            block(n, false);
            circle(n, t, reach + 0.3f);
        } else {
            choice = "close the distance";
            block(n, n.off() != null && n.off().family == ItemDef.Family.SHIELD && d < reach + 2 && !n.cs.busy());
            // (to striking distance - within reach, but not in the target's own cell: a goal there walks into them)
            // The mover stops short of its goal. Leave room for that tolerance when approaching unarmed.
            float stand = g.city != null && g.city.melee.handles(n) ? g.city.melee.stand(n)
                    : Math.min(reach + 0.3f, Math.max(0.9f, reach * 0.8f));
            ai.closeIn(n, t.x + (n.x - t.x) / Math.max(0.1f, d) * stand, t.z + (n.z - t.z) / Math.max(0.1f, d) * stand);
        }
        if (!choice.equals(n.lastOutcome)) n.lastOutcome = choice;
    }

    /** (0.4.9) How far above or below a foe may stand and still be struck at (m), before the weapon's reach is added. */
    static final float LEVEL_REACH = rpg.Tuning.f("combat.levelReach", 1.45f);
    /** How far round from straight ahead of a foe counts as behind it (radians): out of the cone its eyes and blows cover. */
    static final float BEHIND = 1.95f;
    /** How near the foe one of their side must be, facing it, for the foe to count as engaged with them (m); and how far a flanker swings either side of the foe's back (radians). */
    static final float ENGAGED = 3.2f, FLANK_SPREAD = 0.55f;

    /** Whether n stands behind a body: outside the cone its eyes and its blows cover. */
    private static boolean behind(Actor body, Actor n) { return !inFront(body, n, BEHIND); }

    /**
     * (0.3.7) Where a fighter goes to take a foe from behind, or null when there is no call to: it fights with others of
     * its side, one of them is right in front of the foe holding its attention, and this one is not behind it already.
     * The spot is at striking distance off the foe's back - to one side of it or the other by who this is (so two
     * flankers split), the other side when that one is walled - and never through the foe to get there.
     */
    private float[] flankSpot(Npc n, Actor t, float reach) {
        if (behind(t, n) || n.hp < n.maxHp() * 0.3f) return null;
        Npc holding = null;
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && o.fightTarget == t.id && o.distTo(t) < ENGAGED && inFront(t, o, 1.1f) && !ai.hostile(n, o)) { holding = o; break; }
        if (holding == null) return null;
        float stand = reach * 0.85f + t.radius + n.radius;
        float side = (n.id & 1) == 0 ? 1 : -1;
        for (int tries = 0; tries < 2; tries++, side = -side) {
            double back = t.yaw + side * FLANK_SPREAD;
            float x = t.x + (float) Math.sin(back) * stand, z = t.z + (float) Math.cos(back) * stand;
            if (standable(x, z) && g.vox.sight(n.x, n.y + 0.6f, n.z, x, n.y + 0.6f, z)) return new float[]{x, z};
            // round the foe rather than through it: a waypoint off its flank first
            double flankAng = t.yaw + side * (Math.PI / 2);
            float wx = t.x + (float) Math.sin(flankAng) * (stand + 1.2f), wz = t.z + (float) Math.cos(flankAng) * (stand + 1.2f);
            if (standable(wx, wz) && standable(x, z)) return new float[]{wx, wz};
        }
        return null;
    }

    /** Whether n stands within a cone (half-angle in radians) ahead of a body. */
    private static boolean inFront(Actor body, Actor n, float half) {
        float to = (float) Math.atan2(-(n.x - body.x), -(n.z - body.z));
        return Math.abs(Actor.wrap(to - body.yaw)) < half;
    }


    /** Backing away from the bloke in the front door, straight out of the back one. */
    private boolean backsOut(Npc n, Actor t, float range) {
        float ax = n.x - t.x, az = n.z - t.z, l = Math.max(0.01f, (float) Math.hypot(ax, az));
        return tactics.squads().leaves(n, t.x + ax / l * range, t.z + az / l * range);
    }
    private void backOff(Npc n, Actor t, float range) {
        float ax = n.x - t.x, az = n.z - t.z, l = Math.max(0.01f, (float) Math.hypot(ax, az));
        ai.combatGoal(n, t.x + ax / l * range, t.z + az / l * range);
    }

    private void circle(Npc n, Actor t, float r) {
        double ang = Math.atan2(n.z - t.z, n.x - t.x) + ((n.id & 1) == 0 ? 0.6 : -0.6);
        ai.combatGoal(n, t.x + (float) Math.cos(ang) * r, t.z + (float) Math.sin(ang) * r);
    }

    private static boolean hasFood(Npc n) { for (ItemStack s : n.inv.stacks()) if (s.def.heal > 0) return true; return false; }

    private void eatInFight(Npc n) {
        for (ItemStack s : n.inv.stacks()) if (s.def.heal > 0) {
            n.takeItems(s.def, 1);
            g.state.burn(s.def, 1);
            n.hp = Math.min(n.maxHp(), n.hp + s.def.heal);
            n.cs.castCooldown = 1.2f;
            g.state.commit("NpcAte", n.id, 0, null, 0, s.def.name + " mid-fight");
            if (g.sfx != null) g.sfx.play("eat", n.x, n.y + 1.5f, n.z, 0.5f);
            return;
        }
    }

    /** Whether this NPC is a witness-capable bystander (not the culprit, not a hostile). */
    public static boolean bystander(Npc n) { return n.role != Npc.Role.MUGGER && n.role != Npc.Role.THUG && n.id != Ids.PLAYER; }

    /** Something with teeth coming at them. Nobody announces the species like a park ranger. */
    private static String beastCry(Npc n, rpg.animal.Animal beast) {
        if (beast.species != rpg.animal.Species.DOG) return "Oh God, a " + beast.kind().toLowerCase() + "! Run!";
        String[] l = beast.working ? new String[]{"They've got a dog! Shit, they've got a dog!", "Dog! No, no, no!", "Call it off! Call the dog off!", "Oh God, not the dog!"}
                : new String[]{"Whose dog is that? Get it away!", "Get back! Good boy. Good boy! Shit!", "That dog's gone mad! Run!", "Somebody grab that dog!"};
        return l[(int) Math.floorMod(n.id / 3, (long) l.length)];
    }
}
