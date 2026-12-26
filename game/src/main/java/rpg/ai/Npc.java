package rpg.ai;

import java.util.ArrayList;
import java.util.List;
import rpg.Ids;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.interact.Interactable;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.interact.Work;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.skill.Skill;
import rpg.ui.Dialog;
import rpg.world.Places;

/**
 * A non-player character: an actor (skills, inventory, equipment, HP - the same rules as the player) with a mind -
 * needs, a role, memories, a current goal and the reasons it was chosen - walked by an engine agent. It is also
 * interactable: Talk, Trade, Pickpocket, Pay bounty, Examine, each enabled or disabled with its reason.
 */
public class Npc extends Actor implements Interactable {
    /** Time saved up while simulated at a reduced rate far from the player (AiSystem's level of detail). */
    /** The day the player last spoke with them (Dialogue's 'you again'). */
    public int talkedDay = -1;
    public float lodDt;
    /**
     * (0.3.2) Seated on a bench or a chair: the figure sits.
     */
    public boolean seated;
    /** (0.4.8) Down on their knees (an injured traveller pleading at the roadside): drawn kneeling. */
    public boolean kneeling;
    public float seat, seatYaw;
    /**
     * (0.3.9) The seat they are in (its middle, and the floor under it; NaN x when none), where they stood to sit down
     * (and step back out to), when they sat and when their behaviour last asked for the seat (see Seating).
     */
    public float seatX = Float.NaN, seatY, seatZ, standX, standZ;
    /** (0.4.9) The point beside a chair a sitter steps round to (from behind it, between the chairs either side), or NaN; and a rise under way. */
    public float seatFrontX = Float.NaN, seatFrontZ = Float.NaN, riseFromX, riseFromZ, riseY, riseLeft;
    /** Got as far as sitting before he got up. / A seat he couldn't get to, and until when he leaves it alone. */
    public boolean riseDown;
    /** Which way he was walking when he started turning his back to it. */
    float turnFrom;
    /** Sat, and had a second to get comfortable. Nobody drinks on the way down. */
    public boolean settled() { return seated && seatDown && seatHeld - seatSince > rpg.ai.Seating.settle(this) + 0.6f; }
    public long seatNo; public double seatNoUntil;
    public double riseSince = -1;
    /** (0.4.9) Until when a stroll that found no way through is not tried again. */
    /** (0.4.9) Down in the seat (the legs bent): not while stepping round a chair to it, nor while getting up. */
    public boolean seatDown;
    /** (0.4.7) The piece of furniture they sit on (0: a seat that is not one, or none). */
    public long seatFurniture;
    /**
     * (0.3.9, gamefixes: recruitable allies) whose companion they are (0: their own), since when; the order they are under,
     * its place and its foe; what their abilities wait on (game time each is ready again), and the abilities' effects
     * pending (a power strike's heavy blow, a volley's shots left, a shield wall's end); the team they had before.
     */
    public long companionOf, orderTarget;
    public double companionSince, shieldWallUntil;
    public Companions.Order order = Companions.Order.FOLLOW;
    public float orderX, orderZ;
    public final double[] abilityReady = new double[Companions.Ability.values().length];
    public boolean powerNext;
    public int volleyLeft, homeTeam;
    public double seatSince, seatHeld;
    public enum Role { MERCHANT, OFFICER, GUARD, WORKER, CITIZEN, THIEF, DRIVER, CONTACT, MUGGER, THUG, FARMER, FENCE, VAGRANT, MEDIC, HUNTER, FISHERMAN, TRADESPERSON, CIVIC 
        ;
        /** A role by name; the old fantasy-era names (VILLAGER, LAWMAN, HEALER...) still read, so older data and mods don't blow up. */
        public static Role parse(String name, Role fallback) {
            if (name == null) return fallback;
            String n = switch (name.toUpperCase(java.util.Locale.ROOT)) {
                case "VILLAGER" -> "CITIZEN"; case "LAWMAN" -> "OFFICER"; case "HEALER" -> "MEDIC"; case "BEGGAR" -> "VAGRANT";
                case "CARTER" -> "DRIVER"; case "CRAFTSMAN" -> "TRADESPERSON"; default -> name.toUpperCase(java.util.Locale.ROOT);
            };
            try { return valueOf(n); } catch (IllegalArgumentException e) { return fallback; }
        }
    }

    /** Not final: a census may set the calling of a person it takes over. */
    public Role role;
    /** (DarkProject) A DevCity resident's day (dark.ai.CityLife): their post, home, schedule and the errand under way; null elsewhere. */
    public transient dark.ai.Routine routine;
    public enum Reply {
        WAVE(1.2f), NOD(1.2f), SHRUG(1.2f), STOP(1.2f), SHAKE(1.2f),
        /** For company: head back laughing, an arm out at something, a clap, both hands arguing, leaning in behind a hand. */
        LAUGH(2.2f), POINT(1.9f), CLAP(1.8f), ARGUE(2.4f), WHISPER(2.4f);
        public final float seconds;
        Reply(float seconds) { this.seconds = seconds; }
    }
    /** Something small they're doing while stood about (dark.ai.Habits), since when, and when the next may come. */
    public transient dark.ai.Habits.Habit habit;
    public transient double habitAt, habitNext;
    public transient Reply reply;
    public transient double replyAt=-10;
    public enum Leisure { NONE, READ, MAP, SELFIE, DRINK, SMOKE, SUNBATHE }
    public transient Leisure leisure = Leisure.NONE;
    public transient float leisureBlend, leisureTime;
    /** How quick they're going, against their usual (1). */
    public transient float pace = 1;
    /** What the engine says they're doing, what they really covered, and how long they've been trying and getting nowhere (s). */
    public transient float told, real, held;
    public transient double roundAt, waitUntil;
    /** (0.2.2) Its pack is full: off to sell what it carries, or to bank it, before the work can go on. */
    public boolean unloading;
    /** (0.5.0) A companion: when it will follow the leader's lead in drawing or sheathing (-1: in step with them). */
    public double leadArmsSeen = -1;
    /** (0.2.2) How long it has watched the player go about a town with a weapon drawn (seconds; negative: answered). */
    public float drawnFor;
    public String title;
    public Profession profession;
    astratto.ai.TaskNetwork<Npc> job;
    public long dutyTarget;
    /** (0.2.9) the node this worker is headed for or working, the cell it stands in to do it, and when it said so. */
    public long claimNode;
    public int claimCell = Integer.MIN_VALUE;
    public double claimAt = -99;
    public int dutyPhase;
    /** (0.4.4) When their duty was last reported done (game minutes), and how many rounds they have walked. */
    public double dutyDoneAt = -1;
    /** (0.4.4) The spin guard: where they stood, since when, how far their walking heading has turned there, and the last heading. */
    public float spinX = Float.NaN, spinZ, spinTurn, spinLast = Float.NaN;
    public double spinSince;
    public int spins;
    public int dutyRounds;
    public float dutyX, dutyZ;
    public double dutyUntil;
    /** The jurisdiction whose law this person answers to. */
    public String homeJurisdiction;
    /** Engine handles: the agent and its mind. */
    public long agent;
    /** Loaded: simulated in detail with a body; unloaded: resolved abstractly from the same state. */
    public boolean loaded = true;
    /** Needs, 0 (met) .. 1 (pressing). */
    public float hunger, fatigue, social;
    /** (0.2.9) an archer's footing: where it has been shooting from, and how many it has loosed there. */
    public float shotFromX, shotFromZ;
    /** When they were last shooting so somebody else could move. */
    public double coveringAt = -99;
    public int shotsHere;
    public float homeX, homeZ, postX, postZ;
    /** (0.5.0) The structure a quest moved this person's home to (sanctuary, a guest bed), else null: their census home. */
    public String homeStructure;
    /** Whether the player has greeted them (once each: a courtesy, not a farm). */
    public boolean greeted;
    /** Whether they know the player by name and repute: met them (talked or traded), or heard of them from others. */
    public boolean knowsPlayer;
    /** What it is looking into now (a noise, a glimpse), and how (see Investigation); null when nothing. */
    public Investigation investigation;
    /** Trading news until (the gossip icon), the last alarm it raised, and when it last heard violence (blows, a scream). */
    public double gossipUntil = -1, lastAlarmAt = -99, violenceHeardAt = -99;
    /** What it fears and got away from (the player, a beast), where it was last seen, and when; and where it hides. */
    public long fearOf;
    /**
     * (KLASP) Provoked into a brawl by someone, until when: for that long this resident squares up to them with their
     * fists however peaceable they usually are. A head turned toward someone (cosmetic, never stops them), until when.
     */
    public long provokedBy, lookAt;
    public double provokedUntil = -1, lookUntil = -1;
    public boolean provokedBy(long id, double now) { return provokedBy == id && now < provokedUntil; }
    public float fearX, fearZ, hideX, hideZ;
    public double fearSeenAt = -99;
    public boolean hideSet; public double hideAt = -99;
    /** A guard keeping an eye on a player he has heard bad things about, until (then a while before he does again). */
    public double watchUntil = -999;
    /**
     * (0.4.5, gamefixes: NPCs followed the player far too long) the tail budget: when this one began keeping after the
     * player in a goal that is not a fight (watching, looking, a lead, a helping hand) and from where; and until when,
     * having let it go, they will not take it up again (rpg.ai.Brain).
     */
    public double tailSince = -1, tailRestUntil = -999;
    /**
     * (0.4.5, gamefixes: NPCs still could not complete their routines - one would stand all day re-planning a way that was
     * not there) goals set aside after their route failed again and again, until when (rpg.ai.Brain).
     */
    /** (0.4.5) What the way said last while an errand that overwrites the outcome was under way (the diary's, the tests'). */
    public transient String routeNote = "";
    /** (0.4.5) Set while walking an errand that goes past the daily round (a repair): the round's leash is not applied. */
    public transient boolean errand;
    /** When they were last turned round for being somewhere they had no business policing. */
    public transient double offPatch = -99;
    public final java.util.EnumMap<Brain.Goal, Double> goalRest = new java.util.EnumMap<>(Brain.Goal.class);
    public float tailX, tailZ;
    /** (0.4.2) The last goal no route reached, and how many times running it has failed (the wait before trying again grows). */
    public float failX = Float.NaN, failZ;
    public int failStreak;
    public long watchTarget;
    /** Arms seen shown lately (Arms): how often (fading over a minute), when last, what kind, and when they last spoke of it. */
    public float armsSeen;
    public double armsAt = -999, armsSaidAt = -999;
    public Arms.Kind armsKind;
    CombatTactics.Plan tactic;
    /** When they last reached cover in a gunfight (CombatTactics). */
    double coverAt = -1e9;
    double nextTactic;
    /** What the squad has them on (null post: they're the one being guarded), what sort of fight it is, and when they were last at it. */
    public transient SquadPlan.Post squadPost; public transient SquadPlan.Play squadPlay; public transient double squadAt = -99;
    double workedAt = -1;
    /** Hands on somebody's wound in the middle of it all: whose, and when last. */
    public transient long aiding; public transient double aidingAt = -99;
    public double lastLootAt, lootStarted = -99, lootUntil = -99;
    /** (0.3.8) The crate or barrel being broken open (0: none), what has been taken from it, not again before then, and the last shove given one. */
    public long smashTarget;
    public int smashTaken;
    public double smashAfter = 60, shovedAt = -99;
    /** (0.3.8) The floor their bed is on (NaN: wherever the ground is), when they last spoke a passing word, and the day their wages were last paid. */
    public float homeY = Float.NaN;
    /** (0.4.4) The floor their post is on (NaN: wherever the ground is) - a teller's counter on a keep's top floor. */
    public float postY = Float.NaN;
    /**
     * (0.5.2) The estate this person is on the staff of and their job there (null: none), and what they were before -
     * their title and their own post - to go back to when they leave it.
     */
    public String employer, employerJob, formerTitle;
    public float[] formerPost;
    /** (0.5.2) Their own home while they lodge at the house they work for (null: they live at home). */
    public float[] formerHome;
    /** (0.5.2) A place tried again at its own ground's height, and that height if a way reached it there (Brain.goTo). */
    public float besideFromX = Float.NaN, besideFromZ = Float.NaN, besideY = Float.NaN;
    /** (0.5.2) Where and when someone last made headway toward the one they mean to talk to (Brain.socialize). */
    public float socialStallX, socialStallZ;
    public double socialStallAt;
    public double lastTalk = -99;
    public int paidOn = -1;
    /** When this NPC may next hold something out to the player (an offer is not pressed again straight after an answer). */
    public double offerAgain = -99;
    public boolean asleep() {
        return alive && !reacting && goal == Brain.Goal.SLEEP && !cs.busy()
                && Math.hypot(x - homeX, z - homeZ) <= BED_REACH && Math.hypot(vx, vz) < 0.12;
    }
    /**
     * (0.4.8, gamefixes: NPCs could not complete their daily tasks - a woman whose bed stands long side to the wall got
     * as close as its open side lets anyone, two metres from its middle, and stood there all night) how near a bed's
     * middle counts as in it (m).
     */
    static final float BED_REACH = rpg.Tuning.f("ai.bedReach", 2.4f);
    /** A confirmed identification, carried only by its eyewitness and people they actually tell. */
    public record Sighting(long witness, float x, float z, float vx, float vz, double at) {}
    public long navRevision=-1;
    public double missingBodySince=-1;
    public long damageReportTarget;
    public Sighting playerSighting;
    /** A tip-off (gamefixes): a sighting of a wanted player this NPC is carrying to the police, and when it last told one. */
    public Sighting tip;
    public double tippedAt = -999;
    /** The last knock of a mender's hammer (a sound every so often while they work). */
    public double mendKnock = -99;
    /** Law-abiding folk: people who would tell the police where a wanted person is (no crook, outlaw or hireling of the player's). */
    public boolean lawAbiding() {
        return !hostileToPlayer && switch (role) { case THIEF, MUGGER, THUG, FENCE -> false; default -> true; };
    }
    public enum EmploymentState { FREE, WORKING }
    public EmploymentState employmentState() {
        return alive && loaded && !reacting && fightTarget == 0
                && (goal == Brain.Goal.WORK || watch() && goal == Brain.Goal.PATROL)
                ? EmploymentState.WORKING : EmploymentState.FREE;
    }
    public boolean working() { return employmentState() == EmploymentState.WORKING; }
    public boolean watch() { return role == Role.GUARD || role == Role.OFFICER; }
    /**
     * (0.3.6, gamefixes: the police should chase people off past its borders before going back) whom this watchman is
     * chasing out of its territory, since when, and from where it set off after them past the border.
     */
    /** (0.3.6) Until when, and from about where, a search for high ground that found none is not made again. */
    public double highGroundAt = -99;
    public float highGroundX, highGroundZ;
    public long chaseOffOf;
    public double chaseOffSince = -99;
    public float chaseOffX, chaseOffZ;
    /** The chase-off is over (they were seen off): not taken up again until they come back in. */
    public boolean chaseOffDone;
    public int lootTaken;
    public final List<Memory> memories = new ArrayList<>();
    // the mind's current state, for the inspector
    public Brain.Goal goal = Brain.Goal.IDLE;
    public String goalReason = "", lastOutcome = "", nativeAction = "-", perceived = "";
    public final List<String> scores = new ArrayList<>();
    public double nextThink, goalSince;
    /** (0.5.1) The night watch's torch (AiSystem.nightTorch): whether one was ever issued, and the weapon put away for it. */
    public boolean torchIssued;
    public rpg.item.ItemDef torchFor;
    public double torchNext;
    public float gx, gy, gz;
    /** (0.4.6) A calling's steps that failed lately, each to the time (s) it may be tried again (Jobs.METHOD_REST). */
    public final java.util.Map<String, Double> methodRest = new java.util.HashMap<>();
    /** (0.4.6) A calling's steps' failures in a row (Jobs.METHOD_FAILS). */
    public final java.util.Map<String, Integer> methodFails = new java.util.HashMap<>();
    public final java.util.Map<String, Double> methodFailAt = new java.util.HashMap<>();
    /** (0.4.6) The last spot found to be as close as this body gets (Brain.goTo), and where the body stood then. */
    /** (0.4.6) Until when (s) a person stands where a round has brought them before going on (an officer's beat). */
    public double dwellUntil;
    /** (0.4.6) Until when a worker short of work keeps the workplace (Jobs.TEND_HOLD). */
    public double tendUntil, jobFailAt = -99;
    /** (0.4.6) The heading a route's pause began with, and when the pause was last held (Brain.goTo). */
    public float pauseYaw; public double pauseYawAt = -9;
    /** (0.4.6) When a stalled body may next take the step to its waypoint (Brain.goTo), and how often it has. */
    public double nudgeAt; public int nudges;
    /** A step back from whatever he's caught on: where to, until when, and which side he tried last. */
    float backX, backY, backZ; public double backTill; public int backs;
    /** (0.4.6) The place stalled on lately and how many times in a row (Brain.goTo). */
    public float stuckGoalX = Float.NaN, stuckGoalZ = Float.NaN; public int stuckGoalCount;
    public float nearTX = Float.NaN, nearTZ = Float.NaN, nearPX = Float.NaN, nearPZ = Float.NaN;
    /** A long trip's waypoints (indices into the map's travel graph), the next one, and the trip's end. */
    public final RouteBook routeBook=new RouteBook();
    /** A long way he's still working out. Null: he isn't. */
    RuntimeNavigation.Plan plan;
    public double navPauseUntil;
    public float goalY;
    public int[] legs;
    public int legAt;
    public float legsX, legsY, legsZ;
    public boolean hasGoalPos, seesTarget;
    /** Sprinting now (AiSystem.pace): it costs stamina, and it is given up when the breath runs short. */
    public boolean sprinting;
    public int routeCells;
    public boolean stuck;
    /** (0.3.5) The walk being watched for a stall: its goal (keyed), the nearest it has come, and when it last gained ground. */
    /** When to look again for a waypoint further on that there's a straight way to. */
    double aimAt;
    public int searchKey = Integer.MIN_VALUE;
    public float searchBest;
    public double searchAt, barkAt = -99;
    public long fightTarget, socialPartner, aidTarget;
    /** (0.5.0) When (game minutes) the walk over to the present conversation partner began (a partner on the move is let go after a while). */
    public double socialSince;
    /** (0.5.0) A place sought with no floor given, and the floor of it a way was found to (Brain.goTo). */
    public float floorAltX = Float.NaN, floorAltZ = Float.NaN, floorAltY = Float.NaN;
    public float socialSide;
    /** People they set out to talk with but could find no way to (a fence, a pen, a locked door between): until when they stop trying. */
    public final java.util.Map<Long, Double> unreachable = new java.util.HashMap<>();
    public int conversations;
    /** Under the player's Friends (they will not report the player) and Charm Person (they will not fight the player), until these times. */
    public double friendUntil = -1, charmUntil = -1;
    public int patrolIndex;
    public String arrestJurisdiction = "";
    public double busyUntil, arrestedUntil = -1, diedAt = -1, lastDialogAt = -99, chatUntil = -1;
    /** Who they opened their mouth to is due a word back at this time (under 0: had it). */
    public transient double answerAt = -1;
    /** The body to search, once dead (0: none). */
    public long corpse;
    public double collectAgain = -99;
    /** (0.5.1) lifts of the body he set out for refused in a row (out of reach, out of sight): enough of them and it is set aside a while. */
    public int liftFails;
    /** (0.3.0) The walk's progress watch (Brain.goTo): the target it is for, the nearest it has come, and since when. */
    public float stallX = -1e6f, stallZ = -1e6f, stallBest;
    /** (0.3.3) Where the body stood when the present stall window opened: real movement along a winding route is progress too. */
    public float stallPX = -1e6f, stallPZ = -1e6f;
    /** (0.4.7) The height the body had when its progress was last seen (a climb up a ladder is headway too). */
    public float stallPY = -1e6f;
    /** Routes given up for want of headway, and found missing altogether (counts, for the probes and the inspector). */
    public int stalls, noRoutes;
    /** (0.3.3) Since when an archer has been stepping aside for a clear shot without one (-1: not). */
    public double asideSince = -1;
    /** (0.3.3) The nearest roof found to shelter under from the rain, and when it was looked for. */
    public float shelterX, shelterZ; public double shelterAt = -1e9;
    /** (0.5.1) The fire gone over to on a cold day (Brain.Goal.WARM). */
    public float warmX, warmZ;
    public double stallSince;
    /** (0.3.0) What they have done today, in their own words (Diary): what they talk about when asked. */
    public final Diary diary = new Diary();
    /** (0.3.0, gamefixes: smarter combat AI) pressing the attack on its target until (an attack token), resting out of it
     *  until, and when its next blow may be thrown (a tempo, not a blow the instant it can). */
    public double pressUntil = -99, pressRestUntil = -99, nextSwingAt = -99;
    /** The gun that got away from them when they went down, and when. */
    public transient rpg.objects.GroundItem lostGun;
    public transient double lostGunAt = -99;
    /** When it reached the spot it went to look into (the investigation's clock). */
    public double arrivedAt = -99;
    /** The weapon knocked from the hand in a fall, where it lies (picked up again on getting up, if within reach). */
    /** Alive and in Sydney's hands (struck off balance): the mind waits, the body is simulated (see combat.Reactions). */
    /** Progress to the next footfall (1 = a foot comes down). */
    public float stepClock;
    public int pickpocketLevel = 1;
    /** The chance a pickpocket attempt goes unnoticed: one fixed chance, no skill. */
    public static final double PICKPOCKET_CHANCE = 0.55;
    public boolean hostileToPlayer;
    public float aggroRange = 12;
    public float spawnX, spawnZ;
    /** A line said aloud (shown over their head) until a time. */
    public String speech;
    /** (0.3.2) When the line was begun (its balloon eases in from then) and until when it is shown. */
    public transient rpg.audio.SpeechTrack speechTrack;
    public transient Object dialogueSource;
    public double speechAt = -99, speechUntil;
    /**
     * (0.3.1, gamefixes: four kinds of overhead dialogue) how the line is said, which sets its balloon: said to someone
     * (SAY), called out (SHOUT), said low (WHISPER), or thought aloud to no one (THINK).
     */
    /** Shot in the leg and awake: what he'd like to do about it (dark.ai.FloorMind). A wish, not an act, and stale after a second. */
    public enum FloorWant { NONE, CRAWL, SURRENDER, CALL, SHOOT }
    public FloorWant floorWant = FloorWant.NONE;
    public double floorWantAt = -9;
    /** CRAWL: which way, flat. SHOOT: what at, in the world. */
    public float floorX, floorY, floorZ;
    /** The body's answer: the gun arm's free and on the target. Nobody fires from the floor without it. */
    public boolean floorAimed;
    /** Wounded on the ground and awake. */
    public boolean floored(double now) { return alive && reacting && wentDown && floorWant != FloorWant.NONE && now - floorWantAt < 1; }
    public enum Voice { SAY, SHOUT, WHISPER, THINK }
    public Voice voice = Voice.SAY;
    private final java.util.LinkedHashMap<String,Double> spoken = new java.util.LinkedHashMap<>();
    public void speak(String text,double now,double duration,boolean reply){
        if(text==null || text.isBlank())return;String key=text.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+"," ");
        if(now-spoken.getOrDefault(key,-1000d)<12 || !reply && speech!=null && now<speechUntil+.75)return;
        spoken.put(key,now);while(spoken.size()>16)spoken.remove(spoken.keySet().iterator().next());speech=text;speechAt=now;
        speechTrack=new rpg.audio.SpeechTrack(text,id,now);
        speechUntil=now+Math.max(duration,speechTrack.duration());
    }
    /** (0.3.3) When this was last said aloud (game seconds; long ago if never or forgotten). */
    public double lastSaid(String text){ if(text==null)return -1000; return spoken.getOrDefault(text.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+"," "),-1000d); }
    /** What it is aware of, by actor id (stealth: Unaware -> Curious -> Investigating -> Alert). */
    public final java.util.Map<Long, Stealth.Aware> aware = new java.util.HashMap<>();
    /** An officer's questioning on a search: who was asked about the one sought, and when (asked once a while each). */
    public final java.util.Map<Long, Double> questioned = new java.util.HashMap<>();
    public double askAgain;
    /** A bounty hunter's snares set on this hunt, and when the next may be. */
    public int snaresSet;
    public double snareAgain;
    /** The heading the mind wants the body to face (NaN: wherever it is going); the engine agent's own heading. */
    public float wantYaw = Float.NaN, agentYaw;
    /** Its velocity smoothed over a few physics steps: where it is heading, as a body turns to it (not step to step). */
    float svx, svz;
    /** Placed somewhere new (a teleport): the motion it had is not carried there. */
    public void resetMotion() { svx = svz = 0; vx = vz = 0; wantYaw = Float.NaN; tactic = null; nextTactic = 0; }
    /** The search it is on (a foe lost from sight, a body found), or null; and until when it stays watchful after giving one up. */
    public Hunt hunt;
    /** Running towards gunfire until then. */
    public transient double shotsTill = -1;
    /** A dispatched police assignment (respond, cordon, building sweep), owned by its case (dark.law.Enforcement). */
    public Duty duty;
    /** (0.4.1) Living the off-stage day (rpg.ai.Offstage): beyond the fog, bodiless, their day resolved as a schedule. */
    public boolean offstage;
    /** (0.4.3) Gone in at their home's door for the night (the large map, until the interiors come): off-stage until morning. */
    public boolean indoors;
    public double vigilantUntil = -1;
    /** When the farmer last filled the trough (a full set of nest boxes is not left for ever behind a hungry herd). */
    public double lastTroughFill = -999;
    /** The desire last written to each of the agent's action facts. */
    final float[] facts = new float[AiSystem.ACTIONS];
    long targetBody = -1;

    public Npc(long id, String name, Role role, String title, float x, float z) {
        super(id, name, 28);
        this.role = role; this.title = title;
        this.x = x; this.z = z; this.y = rpg.world.WorldMap.standY(x, z);
        this.homeX = this.postX = this.spawnX = this.dutyX = x; this.homeZ = this.postZ = this.spawnZ = this.dutyZ = z;
        this.homeJurisdiction = Places.jurisdiction(x, z);
        this.team = role == Role.MUGGER || role == Role.THUG ? 3 : role == Role.THIEF ? 4 : 2;
        this.hostileToPlayer = role == Role.MUGGER || role == Role.THUG;
        this.sheathed = true;   // (0.2.2) people go about with their weapons put away until there is a use for them
        skills.setLevel(Skill.AGILITY, defaultAgility(role));
    }

    public static int defaultAgility(Role role) { return switch (role) { case GUARD -> 18; case MUGGER -> 16; case THUG -> 8; case THIEF -> 25; case WORKER, FARMER -> 6; default -> 5; }; }

    /** Everything that was on their mind or in hand, dropped. Who they are, what they own and what they remember is not in here. */
    public void forget() {
        goal = Brain.Goal.IDLE; goalReason = lastOutcome = ""; nextThink = 0; hasGoalPos = false; legs = null; goalRest.clear();
        methodRest.clear(); methodFails.clear(); methodFailAt.clear(); unreachable.clear(); aware.clear(); questioned.clear();
        fightTarget = socialPartner = aidTarget = watchTarget = fearOf = provokedBy = lookAt = dutyTarget = claimNode = smashTarget = damageReportTarget = 0;
        provokedUntil = lookUntil = vigilantUntil = busyUntil = chatUntil = gossipUntil = tailSince = chaseOffSince = -1;
        chaseOffOf = 0; navPauseUntil = dutyUntil = 0; watchUntil = tailRestUntil = -999; dutyPhase = 0; hideSet = false;
        investigation = null; playerSighting = tip = null; hunt = null; duty = null; speech = null; tactic = null;
        lostGun = null; lostGunAt = -99;
        cs.lastAttacker = 0; orderTarget = 0; order = Companions.Order.FOLLOW;
        seated = seatDown = kneeling = indoors = false; seatX = seatFrontX = seatFrontZ = Float.NaN; seatFurniture = 0; riseSince = -1;
        restraint = 0; proneTilt = 0; drawnFor = 0; leisure = Leisure.NONE; reply = null;
        hunger = (float) ((id * 37 % 100) / 100.0 * 0.4); fatigue = 0; social = (float) ((id * 53 % 100) / 100.0 * 0.5);
        resetMotion();
    }

    /** A line said aloud, over its head until a time. */
    public void say(String text, double until) { speak(dark.ai.GangTalk.say(Squads.game(), this, text),until-3.5,3.5,false); }

    public boolean combatant() { return role == Role.HUNTER || watch() || role == Role.MUGGER || role == Role.THUG || soldier || berserk || family(); }
    // the Family are citizens by trade but fighters by nature: civilian dread had a made man hiding behind a bin two
    // seconds into a shootout. Looked up in the city's books, cached for a couple of seconds - combatant() runs constantly
    private transient double familyAt = -99; private transient boolean familyCached;
    boolean family() { if (Squads.game() == null) return false; double t = Squads.game().time; if (t - familyAt > 2 || t < familyAt) { familyAt = t; familyCached = Squads.family(this); } return familyCached; }
    /** (dark.law.Military) A member of the Military's fifty posts: trained to fight, no police powers. */
    public transient boolean soldier;
    /** A gunman on a rampage (console "spawn berserker", dark.ai.Rampage): fights whoever is nearest until stopped. */
    public boolean berserk;

    /** What this NPC believes about an actor's crimes (witnessed or heard), strongest first. */
    public Memory crimeKnown(long culprit) {
        Memory best = null;
        for (Memory m : memories) if (m.crime() && m.subject == culprit && (best == null || best.settled && !m.settled || best.settled == m.settled && m.confidence > best.confidence)) best = m;
        return best;
    }

    public void remember(Memory m, int cap) {
        for (int i = memories.size() - 1; i >= 0; i--) {
            Memory old = memories.get(i);
            if (!old.sameIncident(m)) continue;
            m.influenceTried|=old.influenceTried;m.withheld|=old.withheld;
            old.influenceTried=m.influenceTried;old.withheld=m.withheld;
            m.settled |= old.settled; old.settled = m.settled;
            if (old.witnessed() && m.witnessed()) { m.reported |= old.reported; old.reported = m.reported; }
            if (old.witnessed() && !m.witnessed() || old.witnessed() == m.witnessed() && old.confidence >= m.confidence) m = old;
            memories.remove(i);
        }
        memories.add(m);
        while (memories.size() > cap) {
            // forget the oldest that is not an unreported witnessed crime
            int drop = 0;
            for (int i = 0; i < memories.size(); i++) if (!(memories.get(i).crime() && !memories.get(i).settled && memories.get(i).witnessed() && !memories.get(i).reported)) { drop = i; break; }
            memories.remove(drop);
        }
    }

    // ------------------------------------------------------------------ Interactable
    @Override public String label() { return name + (alive ? "" : " (dead)"); }
    @Override public int levelTag() { return alive && routine == null ? skills.combatLevel() : -1; }   // (DarkProject) DevCity's residents carry no combat level
    @Override public float ax() { return x; }
    @Override public float ay() { return y + 1.1f; }
    @Override public float az() { return z; }
    @Override public float focusRadius() { return 0.5f; }
    private static final float[] COLUMN = {-0.5f, 0, 0.5f, 0.75f};   // waist, chest, shoulders, head
    @Override public float[] focusColumn() { return COLUMN; }
    @Override public boolean exists() { return alive && loaded; }

    public String dist(Rpg g, Actor a, float range) {
        if (!alive) return "They're dead.";
        if (Math.hypot(a.x - x, a.z - z) > range + 0.6f || Math.abs(a.y - y) > 2.0f) return "You're too far away.";
        if (!g.vox.sight(a.x, a.eyeY(), a.z, x, y + 1.5f, z)) return "You can't reach them from here.";
        return null;
    }

    public boolean canTalk(Rpg g) {
        return alive && loaded && !asleep() && !reacting && !hostileToPlayer && fightTarget == 0 && goal != Brain.Goal.FIGHT && goal != Brain.Goal.FLEE && goal != Brain.Goal.HIDE
                && cs.staggered <= 0 && g.time - cs.lastHurt >= 3 && arrestedUntil < g.state.minutes;
    }

    /**
     * (0.3.4, gamefixes: the player could still buy from someone running from them) whether this person wants nothing to do
     * with someone right now: running or hiding, fighting them, or still frightened of them. Nobody stops to haggle, talk
     * or let a bed to the one they are getting away from.
     */
    public boolean shunning(Rpg g, Actor a) {
        if (goal == Brain.Goal.FLEE || goal == Brain.Goal.HIDE || reacting && fearOf != 0) return true;
        if (a == null) return false;
        if (!watch() && (fightTarget == a.id || hunt != null && hunt.target == a.id && goal == Brain.Goal.FIGHT)) return true;
        return fearOf == a.id && g.time - fearSeenAt < 60;
    }

    /** The exact carried loaf is checked, including its ownership, before a contextual gift is offered. */
    public String breadRefusal(Rpg g, Actor giver) {
        if (role != Role.VAGRANT || !canTalk(g)) return name + " cannot accept food now.";
        String why = dist(g, giver, g.cfg.interactRange);
        if (why != null) return why;
        for (var grid : giver.grids()) for (ItemStack stack : grid.stacks()) if (stack.def == Items.BREAD) {
            ItemStack loaf = stack.copyWhole(); loaf.amount = 1;
            return canStore(loaf) ? null : name + " has no room to carry that loaf.";
        }
        return "You need a loaf to spare.";
    }

    @Override public List<Option> options(Rpg g, Actor a) {
        List<Option> o = new ArrayList<>();
        float r = g.cfg.interactRange;
        var report=rpg.law.WitnessInfluence.pending(g,this);
        boolean shuns = shunning(g, a);
        // (0.3.5, gamefixes) Talk-to is what pressing at a person does; one who cannot talk says why rather than the
        // press falling through to their pockets
        if (!shuns && (canTalk(g) || a==g.player && report!=null)) o.add(Option.on("talk", "Talk", 10, r));
        else if (alive && !hostileToPlayer) o.add(Option.off("talk", "Talk", 10, shuns ? name + " wants nothing to do with you." : asleep() ? name + " is asleep." : "Busy", r));
        if ((role == Role.OFFICER || role == Role.GUARD) && !g.law.refusesPeace(a.id,homeJurisdiction)) {
            int b = g.law.bounty(a.id, homeJurisdiction);
            o.add(Option.when(b > 0, "pay", "Pay fine" + (b > 0 ? " ($" + b + ")" : ""), 9, "You don't owe any fines in " + homeJurisdiction + ".", r));
        }
        if (!hostileToPlayer) {
            boolean room = a.canStore(new ItemStack(Items.COINS, 1));
            // (0.3.5, gamefixes) sneaking up on someone, a press picks their pocket; otherwise it is only on the menu
            boolean sneak = (a.sneaking || a.crouched) && Math.hypot(a.x - x, a.z - z) <= 1.6f + 0.6f;
            o.add(Option.when(room,"pickpocket-direct","Pickpocket",sneak ? 12 : -1,"Your inventory is too full.",1.6f));
            o.add(Option.on("pickpocket", "Frisk", sneak ? 11 : -2, 1.6f));
        }
        return o;
    }

    @Override public Result perform(Rpg g, Actor a, String action, long req) {
        if(action.equals("witness_persuade") || action.equals("witness_threaten") || action.equals("witness_bribe"))return rpg.law.WitnessInfluence.attempt(g,this,a,action,req);
        switch (action) {
            case "give_bread" -> {
                if (g.state.alreadyCommitted(req)) return Result.no("That loaf has already been given.");
                String why = breadRefusal(g, a);
                if (why != null) return Result.no(why);
                for (ItemStack loaf : a.takeItems(Items.BREAD, 1)) store(loaf);
                g.ai.reply(this, "Thank you. A warm meal at last.");
                g.state.commit(req, "FoodGiven", a.id, id, homeJurisdiction, 0, "bread");
                return Result.ok();
            }
            case "talk" -> {
                String why = dist(g, a, g.cfg.interactRange);
                if (why != null) return Result.no(why);
                if (shunning(g, a) || !canTalk(g) && rpg.law.WitnessInfluence.pending(g,this)==null) return Result.no("Busy");
                // a wanted player who walks up to the police is dealt with, however small the bounty (gamefixes)
                if (a == g.player && (role == Role.GUARD || role == Role.OFFICER) && g.law.bounty(a.id, homeJurisdiction) > 0) {
                    g.law.confront(this, a);
                    g.state.commit(req, "Talked", a.id, id, Places.jurisdiction(x, z), 0, name + " (wanted)");
                    return Result.ok();
                }
                if (a == g.player) { g.ui.dialog(g.dialogue.talk(this)); knowsPlayer = true; }
                g.state.commit(req, "Talked", a.id, id, Places.jurisdiction(x, z), 0, name);
                lastDialogAt = g.time;
                return Result.ok();
            }
            case "pay" -> {
                String why = dist(g, a, g.cfg.interactRange);
                if (why != null) return Result.no(why);
                return g.law.payBounty(a, this, req);
            }
            case "pickpocket", "pickpocket-direct" -> {
                String why = dist(g, a, 1.6f);
                if (why != null) return Result.no(why);
                if(a==g.player && action.equals("pickpocket")) { if(g.ui!=null)g.ui.openContainer(pockets()); return Result.ok(); }
                g.interact.begin(new Work(a, this, "pickpocket", "Pickpocketing", 1.1f, false, g.time, () -> pickpocket(g, a)));
                return Result.started();
            }
            default -> { return Result.no("Can't do that"); }
        }
    }

    public rpg.objects.Container pockets() { return new Pocket(this); }

    private static final class Pocket extends rpg.objects.Container {
        private final Npc person;
        Pocket(Npc person) { super(person.id,person.name+"'s pockets","pockets",person.x,person.y,person.z,person.id,person.inv);this.person=person; }
        @Override public boolean exists(){return person.alive && person.loaded;}
        @Override public float dist(Actor actor){x=person.x;y=person.y;z=person.z;return super.dist(actor);}
        @Override public Result perform(Rpg g,Actor thief,String action,long request) {
            if(!person.alive)return Result.no("Dead");
            if(action.equals("takeall"))return Result.no("Select one item to attempt a theft.");
            if(!action.startsWith("take:"))return Result.no("Choose an item to attempt a theft.");
            int slot=Integer.parseInt(action.substring(5));ItemStack selected=contents.get(slot);
            if(selected==null)return Result.no("Gone");
            ItemStack stolen = selected.copyWhole(); stolen.markStolen(person.id);
            if(!thief.canStore(stolen))return Result.no("No room");
            String why=person.dist(g,thief,1.6f);if(why!=null)return Result.no(why);
            g.interact.begin(new Work(thief,person,"pickpocket","Lifting "+selected.def.name,1.1f,false,g.time,()->{
                if(contents.get(slot)!=selected)return Result.no("Gone");
                String range=person.dist(g,thief,1.6f);if(range!=null)return Result.no(range);
                if(!thief.canStore(stolen))return Result.no("No room");
                long attempt=g.state.newRequestId();double chance=PICKPOCKET_CHANCE;
                boolean success=g.roll(attempt,person.id)<chance;
                if(!success) {
                    var event=g.state.commit(attempt,"PickpocketFailed",thief.id,person.id,Places.jurisdiction(person.x,person.z),0,"selected "+selected.def.id);
                    if(thief.eq.def(rpg.item.ItemDef.Slot.NECK)==Items.get("dodgy_necklace") && g.roll(attempt+1,person.id)<0.25)return Result.ok();
                    g.ai.notice(person,thief,"caught pickpocketing");thief.cs.staggered=0.8f;
                    person.remember(new Memory("THEFT",thief.id,person.id,Places.jurisdiction(person.x,person.z),g.state.minutes,1,"witnessed",event.id(),selected.value(),"caught lifting an item"),24);
                    g.law.theft(thief,person.id,selected,null,event.id());return Result.ok();
                }
                if (!thief.store(stolen)) return Result.no("No room");
                contents.take(slot, selected.amount);
                var event=g.state.commit(attempt,"Pickpocketed",thief.id,person.id,Places.jurisdiction(person.x,person.z),0,"selected "+stolen.def.id);
                if (thief == g.player) {
                    g.chat.say("You lift " + stolen + " from " + person.name + ".");
                    if (g.ui != null) { g.ui.openContainer(person.pockets()); g.ui.received(stolen.def); }
                }
                g.law.theft(thief,person.id,stolen,null,event.id());
                return Result.ok();
            }));
            if (thief == g.player && g.ui != null) g.ui.closeAll();
            return Result.started();
        }
        @Override public Result take(Rpg g,Actor a,int slot,int count,long request){return perform(g,a,"take:"+slot,request);}
    }

    /** A conditional skill check: the roll is seeded by the request and stored with the event. */
    private Result pickpocket(Rpg g, Actor a) {
        long req = g.state.newRequestId();
        String why = dist(g, a, 1.6f);
        if (why != null) return Result.no(why);
        double chance = PICKPOCKET_CHANCE;
        double roll = g.roll(req, id);
        boolean ok = roll < chance;
        int coins = Math.min(inv.count(Items.COINS), 8 + pickpocketLevel);
        var ev = g.state.commit(req, ok ? "Pickpocketed" : "PickpocketFailed", a.id, id, Places.jurisdiction(x, z), 0, String.format("chance=%.2f roll=%.3f", chance, roll));
        // the dodgy necklace (Thieving): a fumble that goes unnoticed one time in four
        boolean charm = !ok && a.eq.def(rpg.item.ItemDef.Slot.NECK) == Items.get("dodgy_necklace") && g.roll(req + 1, id) < 0.25;
        if (charm) { if (a == g.player) g.chat.say("Your fingers slip - but " + name + " doesn't notice. (Dodgy necklace)"); return Result.ok(); }
        if (!ok || coins <= 0) {
            if (a == g.player) g.chat.say(ok ? name + " has nothing worth taking." : "You fail to pick " + name + "'s pocket. They noticed!");
            if (!ok) {
                g.ai.notice(this, a, "caught pickpocketing");
                remember(new Memory("THEFT", a.id, id, Places.jurisdiction(x, z), g.state.minutes, 1f, "witnessed", ev.id(), 10, "caught pickpocketing"), 24);
                a.hp = Math.max(1, a.hp - 5);
                a.cs.staggered = 0.8f;
            }
            return Result.ok();
        }
        ItemStack s = new ItemStack(Items.COINS, coins, id, true, id);
        if (!a.canStore(s)) return Result.no("No room");
        var taken = inv.remove(Items.COINS, coins);
        if (taken == null) return Result.no("Gone");
        a.store(s);
        if (a == g.player && g.ui != null) g.ui.received(s.def);
        g.law.theft(a, id, s, null, ev.id());

        if (a == g.player) g.chat.say("You pick " + name + "'s pocket.");
        return Result.ok();
    }


    @Override public String inspect(Rpg g) {
        return String.format("%s #%d (%s) at (%.1f, %.1f) hp %.0f/%.0f %s", name, id, role, x, z, hp, maxHp(), loaded ? "loaded" : "UNLOADED (abstract)");
    }

    @Override public long id() { return id; }
    @Override public long owner() { return 0; }

}
