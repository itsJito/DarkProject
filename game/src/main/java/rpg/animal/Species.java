package rpg.animal;

import java.util.EnumSet;
import java.util.Set;
import rpg.item.ItemDef.DamageType;

/**
 * The fourteen land animals (GDD 3.9) as data: one shared animal mind reads these numbers, so the species differ by what
 * they are - their size (the gamefixes hitboxes, width x height in metres), their gaits, what they eat and what eats
 * them, how they keep together, how they meet a threat, how they fight (their own skill levels, as people have), how
 * they breed and grow, and what is left when one dies. Babies are the same model at half scale (a foal at its own).
 */
public enum Species {
    //            name          baby        w       h     baby  plan          walk  run   diet               group             size  dom    night
    CHICKEN("Chicken", "Chick", 0.4f, 0.7f, 0.5f, Plan.BIRD, 0.9f, 3.2f, Diet.FORAGER, Group.FLOCK, 4, 8, true, false),
    PIG("Pig", "Piglet", 0.9f, 0.9f, 0.5f, Plan.QUAD, 1.1f, 3.6f, Diet.FORAGER, Group.HERD, 2, 5, true, false),
    HORSE("Horse", "Foal", 1.3965f, 1.6f, 0.62f, Plan.QUAD, 1.6f, 7.5f, Diet.GRAZER, Group.HERD, 2, 6, true, false),
    RABBIT("Rabbit", "Kit", 0.4f, 0.5f, 0.5f, Plan.HOPPER, 1.0f, 5.6f, Diet.GRAZER, Group.FAMILY, 2, 5, false, false),
    FOX("Fox", "Kit", 0.6f, 0.7f, 0.5f, Plan.QUAD, 1.3f, 5.8f, Diet.HUNTER, Group.SOLO, 1, 2, false, true),
    COYOTE("Coyote", "Pup", 0.6f, 0.85f, 0.5f, Plan.QUAD, 1.4f, 6.2f, Diet.HUNTER, Group.FAMILY, 1, 3, false, true),
    WOLF("Wolf", "Pup", 0.6f, 0.85f, 0.5f, Plan.QUAD, 1.5f, 6.6f, Diet.HUNTER, Group.PACK, 3, 6, false, true),
    MOUNTAIN_LION("Mountain lion", "Cub", 0.7f, 0.8f, 0.5f, Plan.QUAD, 1.3f, 7.2f, Diet.HUNTER, Group.SOLO, 1, 1, false, true),
    BROWN_BEAR("Brown bear", "Cub", 1.35f, 1.4f, 0.5f, Plan.QUAD, 1.2f, 5.4f, Diet.OMNIVORE, Group.SOLO, 1, 1, false, false),
    DUCK("Duck", "Duckling", 0.4f, 0.7f, 0.5f, Plan.BIRD, 0.8f, 2.8f, Diet.FORAGER, Group.FLOCK, 3, 7, true, false),
    COW("Cow", "Calf", 0.9f, 1.4f, 0.5f, Plan.QUAD, 1.0f, 4.2f, Diet.GRAZER, Group.HERD, 2, 6, true, false),
    SHEEP("Sheep", "Lamb", 0.9f, 1.3f, 0.5f, Plan.QUAD, 1.0f, 4.4f, Diet.GRAZER, Group.FLOCK, 3, 8, true, false),
    DOG("Dog", "Puppy", 0.7f, 0.9f, 0.5f, Plan.QUAD, 1.5f, 6.0f, Diet.SCAVENGER, Group.SOLO, 1, 3, true, false),
    CAT("Cat", "Kitten", 0.5f, 0.6f, 0.5f, Plan.QUAD, 1.0f, 5.0f, Diet.SCAVENGER, Group.SOLO, 1, 1, true, true),
    /** (0.3.4, gamefixes) the Deer: a light, long-legged grazer of the woods - wary, quick to bolt, the bears' and wolves' prey; a buck carries antlers. */
    DEER("Deer", "Fawn", 0.8f, 1.45f, 0.5f, Plan.QUAD, 1.4f, 7.0f, Diet.GRAZER, Group.HERD, 2, 5, false, false),
    /**
     * (0.4.7, gamefixes: new animals that fly) the Crow: a glossy black corvid of the fields, woods and towns, in small
     * noisy flocks - quick to lift and wheel off cawing, back down to peck once the fright has passed; a scavenger first,
     * at any carcass it can find.
     */
    CROW("Crow", "Fledgling", 0.35f, 0.45f, 0.5f, Plan.BIRD, 0.8f, 2.4f, Diet.SCAVENGER, Group.FLOCK, 3, 7, false, false),
    /** (0.4.7) the Pigeon: a grey town bird of the squares and the rooftops, in flocks that clatter up together and settle on the eaves. */
    PIGEON("Pigeon", "Squab", 0.3f, 0.4f, 0.5f, Plan.BIRD, 0.7f, 2.0f, Diet.FORAGER, Group.FLOCK, 4, 9, false, false),
    /**
     * (0.4.7) the Vulture: a great dark bird of the open country with a bare head on a long neck, that circles high on
     * the warm air for hours and comes down to the dead.
     */
    VULTURE("Vulture", "Chick", 0.75f, 0.85f, 0.5f, Plan.BIRD, 0.6f, 2.2f, Diet.SCAVENGER, Group.FAMILY, 1, 3, false, false),
    // (0.5.0, gamefixes: new animals for the ecosystem) the hills' goat, the north's moose, the plains' bison, the marsh's
    // snake and alligator: each a part of the wild's food web, and each a Hunting skill's quarry, capture and tame
    /** (0.5.0) the Goat: a sure-footed, curious grazer of the hills and crags, in small herds; a billy carries curved horns and a beard. */
    GOAT("Goat", "Kid", 0.7f, 1.0f, 0.5f, Plan.QUAD, 1.1f, 5.4f, Diet.GRAZER, Group.HERD, 2, 6, false, false),
    /** (0.5.0) the Moose: the tallest beast of the woods - long-legged, humped at the shoulder, a bull broad-antlered; solitary and short-tempered. */
    MOOSE("Moose", "Calf", 1.4f, 2.15f, 0.5f, Plan.QUAD, 1.3f, 6.6f, Diet.GRAZER, Group.SOLO, 1, 2, false, false),
    /** (0.5.0) the Bison: a massive, shaggy-fronted grazer of the open plains in herds; it stands its ground and charges. A white coat is rare. */
    BISON("Bison", "Calf", 1.3f, 1.85f, 0.5f, Plan.QUAD, 1.1f, 6.0f, Diet.GRAZER, Group.HERD, 3, 7, false, false),
    /** (0.5.0) the Snake: a long, low hunter of the grass and the marsh; it strikes with venom and slips away. */
    SNAKE("Snake", "Hatchling", 0.4f, 0.25f, 0.5f, Plan.SERPENT, 0.6f, 1.9f, Diet.HUNTER, Group.SOLO, 1, 1, false, true),
    /** (0.5.0) the Alligator: an armoured ambusher of the marsh and the river's edge, slow on land, sudden at the water. */
    ALLIGATOR("Alligator", "Hatchling", 0.95f, 0.6f, 0.4f, Plan.QUAD, 0.7f, 3.4f, Diet.HUNTER, Group.SOLO, 1, 2, false, true);

    /** Body plan: how the model is built and how it walks. */
    public enum Plan { QUAD, BIRD, HOPPER,
        /** (0.5.0) no legs: a long body in segments that winds as it goes (the snake). */
        SERPENT }
    /** What it eats: grass and browse, scraps and seeds, other animals, or a little of everything. */
    public enum Diet { GRAZER, FORAGER, HUNTER, OMNIVORE, SCAVENGER }
    /** How it keeps company. */
    public enum Group { SOLO, FAMILY, PACK, HERD, FLOCK }

    public final String label, babyLabel;
    /** The adult hitbox (metres): width (the body's capsule diameter) and height. */
    public final float w, h;
    /** A baby's scale of the adult model and hitbox. */
    public final float babyScale;
    public final Plan plan;
    /** Walking and running speeds (m/s), adult. */
    public final float walk, run;
    public final Diet diet;
    public final Group group;
    public final int groupMin, groupMax;
    /** Kept by people (may be owned); wild species are never anyone's. */
    public final boolean domestic;
    /** Most active by night (rests by day). */
    public final boolean nocturnal;

    // ---- filled in below, species by species
    /** Skill levels, as people have them: Attack, Strength, Defense, Health, Agility. */
    public int attack = 1, strength = 1, defense = 1, health = 1, agility = 1;
    /** Its natural weapon (bite, kick, peck, claw): base damage, impact, the type, how far it reaches, and its name. */
    public float damage = 1, impact = 4, reach = 0.4f;
    public DamageType damageType = DamageType.PIERCE;
    public String weapon = "bite";
    /** How sharp its senses are (the stealth exposure's acuity) and how far it hears (a multiple of a noise's radius). */
    public float acuity = 1, hearing = 1;
    /** How close a stranger may come before it is uneasy (m), and before it flees (m). 0: it does not mind people. */
    public float wary = 0, flight = 0;
    /** Whether it stands its ground: defends its young (or itself when cornered) instead of fleeing. */
    public boolean defends;
    /** What it hunts (when hungry) and what it will scavenge. */
    public final Set<Species> prey = new java.util.HashSet<>();
    /** Breeding: gestation or incubation (game minutes), young per birth, game minutes to grow up, minutes before it breeds again. */
    public float gestation = 600, mature = 1440, rest = 900;
    public int litterMin = 1, litterMax = 2;
    /** Lays a clutch in a nest (birds) rather than giving birth. */
    public boolean lays;
    /** What a carcass gives when butchered: meat, hide, the kind of bones, feathers. */
    public int meat, hide, feathers;
    public boolean bigBones;
    /** The noises it makes: when idle (a moo, a cluck), when alarmed, when hurt, when it dies (sound keys). */
    public String idleSound, alarmSound, hurtSound, deathSound;
    /** Builds the model at this scale per voxel (shared with people: about 5.6 cm). */
    public final float px = 1.8f / 32f;
    /**
     * How readily it goes into shallow water of its own accord (gamefixes: a cow could not go into water at all): a
     * duck takes to its pond as often as not; cattle, horses and bears stand in the shallows now and then to drink or
     * cool off; the rest only cross water when it is the way.
     */
    public float wades;
    /** (0.3.9) Whether it can be broken in and ridden (a saddle fits it, the Riding rules carry it). */
    public boolean mount;
    /** (0.3.4) Whether it swims: crosses deep water, held up at the surface (a duck sits on any water). */
    public boolean swims;
    /**
     * (0.3.6, gamefixes: deer sprinted through water) how fast it swims (m/s): a body afloat goes no faster than this, and
     * one wading no faster than a walk and a half - whatever its legs would manage on land.
     */
    public float swim;
    /**
     * (0.4.7) A flier: it takes to the air when frightened or going any distance, cruises 'cruise' metres over the ground
     * at 'airspeed' m/s, a soarer circling on the warm air most of the day; a rooster settles high (a roof's ridge, a
     * tree's crown) rather than on the ground.
     */
    public boolean flies, soars, roostsHigh;
    public float cruise, airspeed;
    /** How much of a walk's pace the deepest wading keeps (the water to the belly). */
    public static final float WADE_PACE = 1.5f;
    static {
        for (Species s : new Species[]{DUCK, WOLF, DOG, FOX, COYOTE, BROWN_BEAR, HORSE, COW, DEER}) s.swims = true;
        for (Species s : new Species[]{HORSE}) s.mount = true;
        for (Species s : values()) s.swim = Math.max(0.5f, Math.min(1.6f, s.run * 0.2f));
        DUCK.swim = 0.9f;
        DUCK.wades = 0.55f; COW.wades = 0.2f; HORSE.wades = 0.15f; BROWN_BEAR.wades = 0.2f; PIG.wades = 0.12f; DOG.wades = 0.1f; SHEEP.wades = 0.04f;
    }

    Species(String label, String babyLabel, float w, float h, float babyScale, Plan plan, float walk, float run, Diet diet, Group group, int gMin, int gMax, boolean domestic, boolean nocturnal) {
        this.label = label; this.babyLabel = babyLabel; this.w = w; this.h = h; this.babyScale = babyScale; this.plan = plan;
        this.walk = walk; this.run = run; this.diet = diet; this.group = group; this.groupMin = gMin; this.groupMax = gMax;
        this.domestic = domestic; this.nocturnal = nocturnal;
    }

    private Species skills(int att, int str, int def, int hp, int agi) { attack = att; strength = str; defense = def; health = hp; agility = agi; return this; }
    private Species weapon(String name, float dmg, float imp, float reach, DamageType type) { weapon = name; damage = dmg; impact = imp; this.reach = reach; damageType = type; return this; }
    private Species senses(float acuity, float hearing, float wary, float flight) { this.acuity = acuity; this.hearing = hearing; this.wary = wary; this.flight = flight; return this; }
    private Species breeds(float gestation, int min, int max, float mature, float rest) { this.gestation = gestation; litterMin = min; litterMax = max; this.mature = mature; this.rest = rest; return this; }
    private Species yields(int meat, int hide, boolean bigBones, int feathers) { this.meat = meat; this.hide = hide; this.bigBones = bigBones; this.feathers = feathers; return this; }
    private Species sounds(String idle, String alarm, String hurt, String death) { idleSound = idle; alarmSound = alarm; hurtSound = hurt; deathSound = death; return this; }

    static {
        CHICKEN.skills(1, 1, 1, 3, 6).weapon("peck", 1, 2, 0.3f, DamageType.PIERCE).senses(1.25f, 1.1f, 2.5f, 1.4f).breeds(480, 3, 5, 1440, 960).yields(1, 0, false, 6).sounds("animal.chicken", "animal.chicken.alarm", "animal.chicken.alarm", "animal.chicken.alarm");
        CHICKEN.lays = true;
        PIG.skills(5, 8, 4, 10, 3).weapon("bite", 3, 18, 0.45f, DamageType.BLUNT).senses(0.9f, 1.1f, 2.5f, 1.4f).breeds(600, 2, 4, 2160, 1200).yields(4, 1, true, 0).sounds("animal.pig", "animal.pig.alarm", "animal.pig.alarm", "animal.pig.alarm");
        HORSE.skills(10, 22, 12, 25, 25).weapon("kick", 7, 70, 0.7f, DamageType.BLUNT).senses(1.2f, 1.3f, 4, 2).breeds(1200, 1, 1, 4320, 2400).yields(6, 2, true, 0).sounds("animal.horse", "animal.horse.alarm", "animal.horse.alarm", "animal.horse.alarm");
        HORSE.defends = true;
        RABBIT.skills(1, 1, 1, 3, 20).weapon("nip", 1, 2, 0.25f, DamageType.PIERCE).senses(1.4f, 1.6f, 9, 6).breeds(240, 2, 4, 1080, 600).yields(1, 1, false, 0).sounds(null, null, "animal.rabbit.hurt", "animal.rabbit.hurt");
        FOX.skills(8, 6, 6, 8, 20).weapon("bite", 3, 10, 0.4f, DamageType.PIERCE).senses(1.3f, 1.5f, 12, 7).breeds(480, 2, 4, 1440, 1440).yields(1, 1, false, 0).sounds("animal.fox", "animal.fox", "animal.fox.death", "animal.fox.death");
        FOX.prey.addAll(EnumSet.of(RABBIT, CHICKEN, DUCK));
        COYOTE.skills(12, 10, 8, 12, 18).weapon("bite", 4, 14, 0.45f, DamageType.PIERCE).senses(1.25f, 1.4f, 12, 7).breeds(480, 2, 4, 1440, 1440).yields(2, 1, false, 0).sounds("animal.coyote", "animal.coyote", "animal.dog.hurt", "animal.dog.hurt");
        COYOTE.prey.addAll(EnumSet.of(RABBIT, CHICKEN, DUCK, SHEEP, CAT));
        WOLF.skills(25, 22, 18, 25, 22).weapon("bite", 6, 26, 0.5f, DamageType.PIERCE).senses(1.3f, 1.5f, 14, 0).breeds(540, 2, 4, 2160, 1800).yields(3, 1, true, 0).sounds("animal.wolf", "animal.wolf.growl", "animal.dog.hurt", "animal.dog.hurt");
        WOLF.prey.addAll(EnumSet.of(RABBIT, SHEEP, PIG, CHICKEN, DUCK, COW, HORSE, DEER));
        MOUNTAIN_LION.skills(32, 30, 20, 30, 30).weapon("claw", 8, 40, 0.55f, DamageType.SLASH).senses(1.35f, 1.4f, 10, 0).breeds(600, 1, 2, 2160, 2160).yields(3, 1, true, 0).sounds("animal.lion", "animal.lion.growl", "animal.lion.growl", "animal.lion.growl");
        MOUNTAIN_LION.prey.addAll(EnumSet.of(RABBIT, SHEEP, PIG, DUCK, CHICKEN, DOG, COYOTE, FOX, DEER));
        BROWN_BEAR.skills(26, 28, 20, 35, 12).weapon("swipe", 6, 70, 0.75f, DamageType.SLASH).senses(1.0f, 1.2f, 9, 0).breeds(900, 1, 2, 2880, 2880).yields(8, 2, true, 0).sounds("animal.bear", "animal.bear", "animal.bear", "animal.bear");
        BROWN_BEAR.defends = true;
        BROWN_BEAR.prey.addAll(EnumSet.of(RABBIT, PIG, SHEEP, DEER));
        DUCK.skills(1, 1, 1, 3, 6).weapon("peck", 1, 2, 0.3f, DamageType.PIERCE).senses(1.25f, 1.2f, 3, 1.6f).breeds(480, 3, 6, 1440, 960).yields(1, 0, false, 5).sounds("animal.duck", "animal.duck", "animal.duck", "animal.duck");
        DUCK.lays = true;
        COW.skills(6, 18, 10, 22, 4).weapon("butt", 5, 60, 0.6f, DamageType.BLUNT).senses(1.0f, 1.0f, 2.5f, 1.4f).breeds(900, 1, 1, 2880, 2160).yields(6, 2, true, 0).sounds("animal.cow", "animal.cow", "animal.cow", "animal.cow");
        COW.defends = true;
        SHEEP.skills(2, 4, 3, 8, 6).weapon("butt", 2, 20, 0.45f, DamageType.BLUNT).senses(1.1f, 1.2f, 3, 1.8f).breeds(720, 1, 2, 2160, 1440).yields(3, 1, false, 0).sounds("animal.sheep", "animal.sheep", "animal.sheep", "animal.sheep");
        DOG.skills(12, 10, 8, 14, 18).weapon("bite", 4, 16, 0.45f, DamageType.PIERCE).senses(1.3f, 1.8f, 0, 0).breeds(480, 2, 5, 1800, 1800).yields(2, 1, false, 0).sounds("animal.dog", "animal.dog", "animal.dog.hurt", "animal.dog.hurt");
        DOG.prey.addAll(EnumSet.of(RABBIT));
        CAT.skills(6, 3, 6, 6, 28).weapon("claw", 2, 4, 0.35f, DamageType.SLASH).senses(1.4f, 1.7f, 2.5f, 1.4f).breeds(420, 2, 4, 1440, 1440).yields(1, 1, false, 0).sounds("animal.cat", "animal.cat.growl", "animal.cat.growl", "animal.cat.growl");
        CAT.prey.addAll(EnumSet.of(RABBIT));
        DEER.skills(6, 8, 6, 14, 30).weapon("kick", 4, 34, 0.55f, DamageType.BLUNT).senses(1.45f, 1.8f, 18, 11).breeds(1200, 1, 2, 4320, 2880).yields(4, 1, true, 0).sounds(null, "animal.deer", "animal.deer.hurt", "animal.deer.hurt");
        DEER.wades = 0.12f;
        // (0.4.7) the birds that fly: wary, quick to lift, light to the hand
        CROW.skills(2, 2, 2, 4, 24).weapon("peck", 1, 2, 0.3f, DamageType.PIERCE).senses(1.5f, 1.6f, 9, 7).breeds(600, 3, 5, 1440, 1440).yields(1, 0, false, 4).sounds("animal.crow", "animal.crow", "animal.crow", "animal.crow");
        PIGEON.skills(1, 1, 1, 3, 20).weapon("peck", 1, 2, 0.3f, DamageType.PIERCE).senses(1.3f, 1.3f, 5, 4).breeds(480, 2, 2, 1080, 960).yields(1, 0, false, 3).sounds("animal.pigeon", "animal.pigeon", "animal.pigeon", "animal.pigeon");
        VULTURE.skills(8, 6, 6, 12, 16).weapon("beak", 3, 8, 0.45f, DamageType.SLASH).senses(1.7f, 1.0f, 14, 10).breeds(1440, 1, 1, 4320, 2880).yields(2, 0, false, 8).sounds("animal.vulture", "animal.vulture", "animal.vulture", "animal.vulture");
        for (Species s : new Species[]{CROW, PIGEON, VULTURE}) { s.flies = true; }
        // (0.5.0) the new animals
        GOAT.skills(7, 9, 7, 14, 30).weapon("butt", 4, 40, 0.5f, DamageType.BLUNT).senses(1.3f, 1.3f, 8, 5).breeds(600, 1, 2, 2160, 1440).yields(3, 1, false, 0).sounds("animal.goat", "animal.goat", "animal.goat", "animal.goat");
        MOOSE.skills(24, 36, 22, 50, 14).weapon("kick", 10, 95, 0.8f, DamageType.BLUNT).senses(1.0f, 1.6f, 10, 0).breeds(1440, 1, 1, 5760, 2880).yields(9, 3, true, 0).sounds("animal.moose", "animal.moose", "animal.moose", "animal.moose");
        MOOSE.defends = true;
        BISON.skills(20, 40, 26, 55, 10).weapon("horns", 9, 110, 0.75f, DamageType.BLUNT).senses(1.0f, 1.2f, 6, 0).breeds(1440, 1, 1, 5760, 2880).yields(10, 3, true, 0).sounds("animal.bison", "animal.bison", "animal.bison", "animal.bison");
        BISON.defends = true;
        SNAKE.skills(16, 4, 4, 6, 24).weapon("venom bite", 3, 6, 0.55f, DamageType.PIERCE).senses(0.8f, 0.6f, 6, 4).breeds(900, 3, 6, 2160, 1440).yields(1, 1, false, 0).sounds("animal.snake", "animal.snake", "animal.snake", "animal.snake");
        SNAKE.prey.addAll(EnumSet.of(RABBIT, CHICKEN, DUCK, PIGEON));
        ALLIGATOR.skills(36, 42, 34, 46, 8).weapon("jaws", 11, 80, 0.85f, DamageType.PIERCE).senses(1.1f, 1.3f, 4, 0).breeds(1800, 3, 6, 5760, 2880).yields(6, 3, true, 0).sounds("animal.alligator", "animal.alligator", "animal.alligator", "animal.alligator");
        ALLIGATOR.prey.addAll(EnumSet.of(RABBIT, DUCK, DEER, PIG, DOG, GOAT, SHEEP, CHICKEN));
        ALLIGATOR.defends = true;
        for (Species s : new Species[]{MOOSE, BISON, ALLIGATOR, GOAT}) s.swims = true;
        MOOSE.wades = 0.3f; BISON.wades = 0.15f; ALLIGATOR.wades = 0.8f; GOAT.wades = 0.02f;
        ALLIGATOR.swim = 1.6f; MOOSE.swim = 1.2f;
        WOLF.prey.addAll(EnumSet.of(GOAT, MOOSE, BISON)); BROWN_BEAR.prey.add(GOAT); MOUNTAIN_LION.prey.add(GOAT); 
        COYOTE.prey.add(SNAKE);
        CROW.cruise = 12; CROW.airspeed = 9;
        PIGEON.cruise = 8; PIGEON.airspeed = 10; PIGEON.roostsHigh = true;
        VULTURE.cruise = 42; VULTURE.airspeed = 11; VULTURE.soars = true; VULTURE.roostsHigh = true;
    }

    /** A wild hunter: has prey and is not kept by people. */
    public boolean predator() { return !prey.isEmpty() && !domestic; }


    public String label(boolean baby) { return baby ? babyLabel : label; }
}
