package dark.ai;

import rpg.Rpg;
import rpg.ai.Brain;
import rpg.ai.Npc;

/**
 * The little things people do while they're stood about: a stretch, a look at the watch, a rub of the neck, a yawn, a
 * hand over the eyes to see what the hell's going on down the street. Picked off the hour, the sky, how they feel and
 * what's happened nearby, not off a list on a timer.
 */
public final class Habits {
    public enum Habit {
        STRETCH(3.6f), WRIST(2.4f), NECK(3.2f), YAWN(2.8f), LOOKOUT(3.8f),
        // the job: thumbs in the belt, arms folded, hands in the vest, parade rest, a palm on the holster, the shoulder
        // mic, the notebook, the cap (or the helmet), a slow look down the street, a fist up for the others, kit shrugged up
        BELT(8f), FOLD(8.5f), VEST(7.5f), PARADE(9f), HOLSTER(6.5f), RADIO(4.6f, true), NOTES(8f), CAP(3.4f, true), SCAN(6f, true), SIGNAL(2.6f, true), SHRUG(2.8f, true), MAGCHECK(3f, true),
        // the Family: cuffs, lapels, the ring, that thing with the fingers
        CUFFS(3f), LAPEL(2.8f), RING(4.5f), PINCH(2.8f),
        // Yakuza: a short bow to one of their own, the tie put straight
        BOW(2.2f), TIE(2.6f),
        // Demonios: fist into the palm, shirt popped at the collar, wiping the nose with a thumb, rolling the neck
        KNUCKLES(3.4f), COLLAR(2.6f), THUMB(2f), ROLLNECK(3.4f),
        // Kinfolk: brushing the shoulder off, rubbing the hands, hitching the jeans, stroking the chin
        DUSTOFF(2.4f), HANDRUB(3.6f), HITCH(2.2f), CHIN(5f),
        /** Somebody they don't like is looking at them; one of their own is lying there. Each crew does these its own way. */
        DARE(3.2f), MOURN(5.5f);
        /** How long it takes, start to finish (s). */
        public final float seconds;
        /** Fine with a gun in the other hand. */
        public final boolean armed;
        Habit(float seconds) { this(seconds, false); }
        Habit(float seconds, boolean armed) { this.seconds = seconds; this.armed = armed; }
    }

    private final Rpg g;
    private double nextLook;
    /** Totals for the checks. */
    public final java.util.EnumMap<Habit, Integer> done = new java.util.EnumMap<>(Habit.class);

    public Habits(Rpg g) { this.g = g; }

    public void update() {
        if (g.city == null || g.time < nextLook) return;
        nextLook = g.time + 0.5;
        for (Npc n : g.npcs) {
            if (n.habit != null && (g.time - n.habitAt > n.habit.seconds || !free(n))) n.habit = null;
            if (n.habit != null || !n.loaded || !n.alive || n.routine == null && !n.watch() && !crew(n) || g.time < n.habitNext || !free(n)) continue;
            if (n.habitNext == 0) { n.habitNext = g.time + 2 + 14 * g.roll(n.id, 401); continue; }   // not the whole street at once
            long turn = (long) (g.time * 2);
            boolean badge = n.watch(), crew = crew(n);
            n.habitNext = g.time + (badge || crew ? 9 + 15 * g.roll(n.id, turn * 31 + 7) : n.companionOf != 0 ? 6 + 7 * g.roll(n.id, turn * 31 + 7) : 14 + 26 * g.roll(n.id, turn * 31 + 7));
            Habit h = badge ? cop(n, turn) : crew ? street(n, turn) : pick(n, turn);
            if (h == null || !h.armed && !handsFree(n)) continue;
            n.habit = h; n.habitAt = g.time;
            done.merge(h, 1, Integer::sum);
        }
    }

    /** Stood still with both hands empty and nothing worse to think about. */
    private boolean free(Npc n) {
        return Math.hypot(n.vx, n.vz) < 0.15 && n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.HIDE && n.goal != Brain.Goal.SLEEP
                && n.goal != Brain.Goal.HELD && n.fightTarget == 0 && n.fearOf == 0 && (n.duty == null || posted(n)) && n.hunt == null && !n.entering(g.time) && n.brace <= 0 && !n.reacting && n.ragdoll == 0 && n.restraint == 0
                && n.seatFurniture == 0 && n.carryBody == 0 && n.smoking == null && n.drugAction == null && n.phoneUp < 0.05f && n.leisure == Npc.Leisure.NONE && n.rainCover < 0.1f
                && n.working == null && (n.watch() || handsFree(n)) && n.speech == null && !(n.reply != null && g.time - n.replyAt < 3) && !n.cs.busy();
    }

    private static boolean handsFree(Npc n) { return n.main() == null || n.main().natural || n.sheathed; }
    /** Stood on a corner, or minding what's left of somebody: on the clock, but not doing much. */
    private boolean posted(Npc n) {
        return n.watch() && (n.duty.kind == rpg.ai.Duty.Kind.CORDON || n.duty.kind == rpg.ai.Duty.Kind.SCENE) && n.duty.arrived() && g.city.firearms.shotsNear(n.x, n.z, 45, 12) == 0;
    }
    private static boolean crew(Npc n) {
        return n.gaitStyle == rpg.actor.Gait.Style.MAFIA || n.gaitStyle == rpg.actor.Gait.Style.DEMONIOS || n.gaitStyle == rpg.actor.Gait.Style.KINFOLK || n.gaitStyle == rpg.actor.Gait.Style.YAKUZA;
    }
    private static Habit of(float roll, Habit... from) { return from[Math.min(from.length - 1, (int) (roll * from.length))]; }

    /** What a copper does with himself, by what he's stood there for. */
    private Habit cop(Npc n, long turn) {
        float roll = (float) g.roll(n.id, turn * 17 + 3), other = (float) g.roll(n.id, turn * 13 + 5);
        boolean tactical = n.gaitStyle == rpg.actor.Gait.Style.SWAT;
        if (!handsFree(n)) return other < .3f ? null : tactical ? of(roll, Habit.SCAN, Habit.SCAN, Habit.MAGCHECK, Habit.RADIO, Habit.CAP, Habit.SHRUG) : of(roll, Habit.SCAN, Habit.RADIO, Habit.SHRUG);
        if (n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.SCENE) return of(roll, Habit.NOTES, Habit.NOTES, Habit.RADIO, Habit.SCAN, Habit.BELT);
        if (n.duty != null) return of(roll, Habit.SCAN, Habit.HOLSTER, Habit.RADIO, Habit.BELT, Habit.SIGNAL);
        if (g.city.life.motives.stress(n) > .1f) return of(roll, Habit.HOLSTER, Habit.SCAN, Habit.RADIO, Habit.NECK);
        double hour = g.state.hourOfDay();
        if ((hour >= 21.5 || hour < 7) && other < .25f) return Habit.YAWN;
        if (other > .85f) return null;
        return tactical ? of(roll, Habit.VEST, Habit.VEST, Habit.FOLD, Habit.CAP, Habit.SHRUG, Habit.PARADE, Habit.RADIO, Habit.STRETCH)
                : of(roll, Habit.BELT, Habit.BELT, Habit.VEST, Habit.FOLD, Habit.PARADE, Habit.HOLSTER, Habit.RADIO, Habit.NOTES, Habit.SCAN, Habit.WRIST);
    }

    /** The crews. Same corner, very different manners. */
    private Habit street(Npc n, long turn) {
        float roll = (float) g.roll(n.id, turn * 17 + 3), other = (float) g.roll(n.id, turn * 13 + 5);
        for (Npc o : g.npcs) {
            if (o == n || !o.loaded || Math.hypot(o.x - n.x, o.z - n.z) > 11 || Math.abs(o.y - n.y) > 2) continue;
            if (!o.alive && o.gaitStyle == n.gaitStyle && other < .8f) { n.wantYaw = (float) Math.atan2(-(o.x - n.x), -(o.z - n.z)); return Habit.MOURN; }
            if (o.alive && other < .35f && (o.watch() || crew(o) && feels(n, o) < 0) && g.ai.canSee(n, o)) { n.wantYaw = (float) Math.atan2(-(o.x - n.x), -(o.z - n.z)); return Habit.DARE; }
        }
        if (g.city.life.motives.stress(n) > .1f) return roll < .6f ? Habit.LOOKOUT : Habit.NECK;
        if (other > .88f) return null;
        return switch (n.gaitStyle) {
            case MAFIA -> of(roll, Habit.CUFFS, Habit.LAPEL, Habit.RING, Habit.WRIST, Habit.PINCH);
            case YAKUZA -> of(roll, Habit.TIE, Habit.CUFFS, Habit.WRIST, Habit.PARADE, Habit.BOW);
            case DEMONIOS -> of(roll, Habit.KNUCKLES, Habit.COLLAR, Habit.THUMB, Habit.ROLLNECK, Habit.LOOKOUT);
            default -> of(roll, Habit.DUSTOFF, Habit.HANDRUB, Habit.HITCH, Habit.CHIN, Habit.STRETCH);
        };
    }

    private int feels(Npc a, Npc b) { var x = g.city.roles.crew(a.id); var y = g.city.roles.crew(b.id); return x == null || y == null ? a.gaitStyle == b.gaitStyle ? 1 : -1 : x.role.feels(y.role); }

    private Habit pick(Npc n, long turn) {
        double hour = g.state.hourOfDay();
        float roll = (float) g.roll(n.id, turn * 17 + 3);
        // something went on round here lately: they keep looking over that way
        for (var in : g.city.enforcement.incidents.values())
            if (in.discovered && g.state.minutes - in.minutes < 30 && n.distTo(in.x, in.z) < 40 && roll < 0.55f) { n.wantYaw = (float) Math.atan2(-(in.x - n.x), -(in.z - n.z)); return Habit.LOOKOUT; }
        // nerves shot: they can't stop looking over their shoulder
        if (g.city.life.motives.stress(n) > .1f) { n.wantYaw += roll < .5f ? 1.1f : -1.1f; return roll < .7f ? Habit.LOOKOUT : Habit.NECK; }
        if ((hour >= 21.5 || hour < 7.5) && roll < 0.5f) return Habit.YAWN;
        if (n.hp < n.maxHp() * 0.8f && roll < 0.5f) return Habit.NECK;
        // somewhere to be soon: people start checking the time before the hour turns
        double past = hour - Math.floor(hour);
        if (past > 0.7 && roll < 0.55f) return Habit.WRIST;
        if (n.routine.trait.equals("nervous") || n.routine.trait.equals("wary")) { if (roll < 0.35f) return Habit.LOOKOUT; if (roll < 0.6f) return Habit.NECK; }
        if (g.timeSystem.weather.overcast < 0.3f && hour > 10 && hour < 17 && roll > 0.8f) return Habit.LOOKOUT;
        if (roll < 0.25f) return Habit.STRETCH;
        if (roll < 0.45f) return Habit.NECK;
        if (roll < 0.6f) return Habit.WRIST;
        if (n.companionOf != 0) return roll < .8f ? Habit.LOOKOUT : Habit.HANDRUB;   // Hoodie timed him: 41 seconds like a parking meter. He's hangin' out with you, he can fidget
        return null;   // and plenty of the time they just stand there
    }
}
