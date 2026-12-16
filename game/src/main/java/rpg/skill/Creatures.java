package rpg.skill;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.animal.Animal;
import rpg.animal.Species;
import rpg.interact.Result;
import rpg.interact.Work;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.ui.Dialog;

/**
 * (0.5.0, gamefixes: the Hunting skill) The player's dealings with animals, read from {@code data/creatures.json}:
 * tracking, killing, live capture, taming, training and field dressing. Killing an animal pays Hunting XP by its kind;
 * so do a first capture of an individual, a first taming of it, each command it learns, and butchering a carcass.
 * Repeated petting, an empty trap and releasing and retaming the same animal pay nothing. Every species can be tamed at
 * its Hunting level - predators, birds, livestock, mounts - but the animal itself must trust the hand (fed, handled,
 * kindly); trained, it learns commands by its kind: guard, track, retrieve, hunt, carry, ride. Owned animals share the
 * player's creature slots, a big animal taking two.
 */
public final class Creatures {
    private static final Map<String, Object> DATA = read();

    private static Map<String, Object> read() {
        try (InputStream in = Creatures.class.getResourceAsStream("/data/creatures.json")) {
            if (in == null) return Map.of();
            return astratto.util.Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (Exception e) { throw new IllegalStateException("data/creatures.json could not be read", e); }
    }
    public static Map<String, Object> data() { return DATA; }
    private static Map<String, Object> obj(Map<String, Object> m, String k) { Map<String, Object> o = astratto.util.Json.obj(m, k); return o == null ? Map.of() : o; }
    private static double num(Map<String, Object> m, String k, double d) { return astratto.util.Json.num(m, k, d); }

    /** A species' data (empty when it has none). */
    public static Map<String, Object> species(Species s) { return obj(obj(DATA, "species"), s.name()); }
    public static int tameLevel(Species s) { return (int) num(species(s), "tame", 101); }
    public static boolean tameable(Species s) { return species(s).containsKey("tame"); }
    public static float trustNeeded(Species s) { return (float) num(species(s), "trust", 0.6); }
    public static int slots(Species s) { return (int) num(species(s), "slots", 1); }
    /** The commands a species can learn, and the Hunting level each wants. */
    public static List<String> roles(Species s) { List<String> l = new ArrayList<>(); for (Object o : astratto.util.Json.list(species(s), "roles")) l.add(String.valueOf(o)); return l; }
    public static Map<String, Object> training(String command) { return obj(obj(DATA, "training"), command); }
    public static int slotsMost() { return (int) num(DATA, "slots", 2); }

    /** The skill's own items (pelts and hides), registered with the item table. */
    @SuppressWarnings("unchecked")
    public static void registerItems(java.util.function.Function<ItemDef, ItemDef> register, java.util.function.Function<String, ItemDef> find) {
        for (Object o : astratto.util.Json.list(DATA, "items")) {
            if (!(o instanceof Map<?, ?> mm)) continue;
            Map<String, Object> m = (Map<String, Object>) mm;
            ItemDef d = new ItemDef(astratto.util.Json.str(m, "id", "?"), astratto.util.Json.str(m, "name", "?"));
            d.value = (int) num(m, "value", 5);
            d.color = m.get("color") instanceof String c && c.startsWith("#") ? Integer.parseInt(c.substring(1), 16) : 0x8A7A60;
            d.examine = astratto.util.Json.str(m, "examine", "");
            d.stackable = Boolean.TRUE.equals(m.get("stack"));
            register.apply(d);
        }
    }

    /** The pelt (or other hide) an animal gives, by its kind, sex and coat (null: the plain rawhide). */
    public static ItemDef pelt(Animal a) {
        Map<String, Object> sp = species(a.species);
        String id = astratto.util.Json.str(sp, "pelt", null);
        if (!a.baby && !a.female && sp.get("malePelt") instanceof String mp) id = mp;
        if (a.species == Species.BISON && rpg.render.AnimalModels.coats(Species.BISON) > 1 && Math.floorMod(a.variant, 40) == 7 && sp.get("rarePelt") instanceof String rp) id = rp;
        return id == null ? null : Items.find(id);
    }

    // ------------------------------------------------------------------ the instance
    private final Rpg g;
    /** Each individual tamed or captured for XP already (so retaming pays nothing). */
    private final Set<Long> tamedEver = new HashSet<>(), capturedEver = new HashSet<>();
    /** Each trained animal's sessions toward each command, and the commands it has learned. */
    public final Map<Long, Map<String, Integer>> sessions = new HashMap<>();

    public Creatures(Rpg g) { this.g = g; }

    private void award(Actor who, Skill s, long xp, String why) {
        if (who == null || xp <= 0) return;
        var ev = g.state.commit("CreatureSkill", who.id, 0, null, 0, s.title + ": " + why);

    }

    // ------------------------------------------------------------------ Hunting
    /** An animal killed: Hunting XP to its killer (the player's, the way people's skills grow only for them). */
    public void animalKilled(Animal a, Actor killer) {
        if (killer != g.player || a == null) return;
        long xp = (long) num(species(a.species), "kill", 10) * (a.baby ? 1 : 2) / 2;
        award(killer, Skill.HUNTING, xp, "killed a " + a.kind().toLowerCase());
    }
    /** A carcass butchered (field dressing): Hunting XP by its size. */
    public void butchered(Animal a, Actor who) {
        if (who != g.player) return;
        award(who, Skill.HUNTING, (long) num(species(a.species), "butcher", 6), "field-dressed a " + a.kind().toLowerCase());
    }
    /** A wild mount broken in the saddle: its first taming pays. */
    public void mountTamed(Animal a, Actor rider) {
        if (rider != g.player || !tamedEver.add(a.id)) return;
        award(rider, Skill.HUNTING, (long) num(species(a.species), "first", 60), "broke in a " + a.kind().toLowerCase());
    }

    /** Why this animal will not be tamed by them now (null: it will). */
    public String tameRefusal(Animal a, Actor who) {
        if (!a.alive) return "It's dead.";
        if (a.baby) return "It's too young to leave its mother.";
        if (!tameable(a.species)) return "It won't be anyone's.";
        if (a.owned() && a.owner != who.id) return "It belongs to someone.";
        if (a.companion && a.tamedBy == who.id) return "It's already yours.";
        int need = tameLevel(a.species);
        if (who.skills.level(Skill.HUNTING) < need) return "You need Hunting " + need + " to tame a " + a.kind().toLowerCase() + ".";
        float trust = a.trustOf(who.id), want = trustNeeded(a.species);
        if (trust < want) return trust < want / 2 ? "It doesn't trust you yet. Feed it and be kind to it." : "It's warming to you - a little more kindness.";
        String slots = slotRefusal(who, slots(a.species), a.id);
        return slots;
    }
    /** The animal tamed: it is theirs, follows them, guards them; the first time it is tamed by anyone, XP. */
    public Result tame(Animal a, Actor who, long req) {
        String why = tameRefusal(a, who);
        if (why != null) return Result.no(why);
        a.companion = true; a.tamedBy = who.id; a.owner = who.id; a.captive = false;
        a.command = Animal.Command.FOLLOW; a.commandBy = who.id; a.nextThink = 0; a.hasGoal = false;
        a.trust.merge(who.id, 0.2f, (x, y) -> Math.min(1, x + y));
        if (rpg.mount.Riding.mountable(a)) a.tame = Math.max(a.tame, 1);
        g.state.commit(req, "AnimalTamed", who.id, a.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, a.kind());
        if (tamedEver.add(a.id)) award(who, Skill.HUNTING, (long) num(species(a.species), "first", 40), "tamed a " + a.kind().toLowerCase());
        if (who == g.player) g.chat.say(tameLine(a));
        return Result.ok();
    }
    private String tameLine(Animal a) {
        return switch (a.species) {
            case DOG -> "The dog falls in at your heel. It's yours now, and you're its.";
            case CAT -> "The cat decides you'll do. It follows - at a distance it chooses.";
            default -> a.species.predator() ? "The " + a.kind().toLowerCase() + " holds your eye a long moment, then falls in beside you. It's yours - as much as it is anyone's."
                    : "The " + a.kind().toLowerCase() + " settles to your hand. It will follow you now.";
        };
    }

    /** Why a live capture fails now (null: it can be made): weakened or asleep, roped, and a slot free. */
    public String captureRefusal(Animal a, Actor who) {
        if (!a.alive || a.owned() || a.baby) return a.owned() ? "It belongs to someone." : "You can't capture that.";
        if (!tameable(a.species)) return "It can't be held.";
        int need = Math.max(1, tameLevel(a.species) - (int) num(DATA, "captureEase", 5));
        if (who.skills.level(Skill.HUNTING) < need) return "You need Hunting " + need + " to capture a " + a.kind().toLowerCase() + ".";
        ItemDef rope = Items.find("hunting_rope");
        if (rope == null || !who.has(rope, 1)) return "You need a hunting rope.";
        boolean spent = a.hp < a.maxHp() * (float) num(DATA, "captureAt", 0.35);
        boolean asleep = a.atRest && a.goal == Animal.Goal.REST;
        if (!spent && !asleep) return "It's too strong to hold. Weaken it first, or come on it asleep.";
        return slotRefusal(who, slots(a.species), a.id);
    }
    public Result capture(Animal a, Actor who, long req) {
        String why = captureRefusal(a, who);
        if (why != null) return Result.no(why);
        float time = 2.5f + a.species.w * 2 - who.skills.level(Skill.HUNTING) * 0.01f;
        g.interact.begin(new Work(who, a, "capture", "Roping it", Math.max(1.2f, time), false, g.time, () -> {
            String w2 = captureRefusal(a, who);
            if (w2 != null) return Result.no(w2);
            who.takeItems(Items.find("hunting_rope"), 1); g.state.burn(Items.find("hunting_rope"), 1);
            a.captive = true; a.owner = who.id; a.tamedBy = 0; a.companion = false;
            a.command = Animal.Command.FOLLOW; a.commandBy = who.id; a.fear = Math.max(0, a.fear - 0.5f); a.nextThink = 0;
            g.state.commit(req, "AnimalCaptured", who.id, a.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, a.kind());
            if (capturedEver.add(a.id)) award(who, Skill.HUNTING, (long) num(species(a.species), "capture", 30), "captured a " + a.kind().toLowerCase() + " alive");
            if (who == g.player) g.chat.say("The rope holds. The " + a.kind().toLowerCase() + " is yours to lead - it does not yet trust you.");
            return Result.ok();
        }));
        return Result.started();
    }

    /** What this animal can still be taught by its keeper: command, sessions done, sessions it takes, level needed. */
    public List<Object[]> lessons(Animal a, Actor who) {
        List<Object[]> l = new ArrayList<>();
        if (!a.alive || a.tamedBy != who.id) return l;
        Map<String, Integer> s = sessions.getOrDefault(a.id, Map.of());
        for (String r : roles(a.species)) {
            Map<String, Object> t = training(r);
            int need = (int) num(t, "sessions", 3);
            if (s.getOrDefault(r, 0) >= need) continue;
            l.add(new Object[]{r, s.getOrDefault(r, 0), need, (int) num(t, "level", 1)});
        }
        return l;
    }
    /** Whether an animal has learned a command. */
    public boolean knows(Animal a, String command) {
        if (command.equals("follow") || command.equals("stay")) return true;
        if (command.equals("ride")) return a.species.mount;
        return sessions.getOrDefault(a.id, Map.of()).getOrDefault(command, 0) >= (int) num(training(command), "sessions", 3);
    }
    /** A training session: a few seconds' work with the animal; a command learned pays Hunting XP once. */
    public Result train(Animal a, Actor who, String command, long req) {
        if (!a.alive || a.tamedBy != who.id) return Result.no("It isn't yours to train.");
        if (!roles(a.species).contains(command)) return Result.no("A " + a.kind().toLowerCase() + " can't learn that.");
        Map<String, Object> t = training(command);
        int level = (int) num(t, "level", 1);
        if (who.skills.level(Skill.HUNTING) < level) return Result.no("You need Hunting " + level + " to teach it to " + command + ".");
        if (a.trustOf(who.id) < (float) num(t, "trust", 0.5)) return Result.no("It doesn't trust you enough to learn yet.");
        if (knows(a, command)) return Result.no("It already knows that.");
        double last = a.trainedAt;
        if (g.time - last < num(DATA, "trainRest", 30)) return Result.no("It's had enough lessons for now. Let it rest.");
        g.interact.begin(new Work(who, a, "train_" + command, "Training", (float) num(t, "seconds", 4), false, g.time, () -> {
            a.trainedAt = g.time;
            Map<String, Integer> s = sessions.computeIfAbsent(a.id, k -> new HashMap<>());
            int done = s.merge(command, 1, Integer::sum), need = (int) num(t, "sessions", 3);
            a.trust.merge(who.id, 0.03f, (x, y) -> Math.min(1, x + y));
            g.state.commit(req, "AnimalTrained", who.id, a.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, a.kind() + ": " + command + " " + done + "/" + need);
            if (done >= need) {
                award(who, Skill.HUNTING, (long) num(t, "xp", 50), "taught a " + a.kind().toLowerCase() + " to " + command);
                if (who == g.player) g.chat.say("The " + a.kind().toLowerCase() + " has learned to " + command + ".");
            } else if (who == g.player) g.chat.say("A lesson in '" + command + "' (" + done + " of " + need + ").");
            return Result.ok();
        }));
        return Result.started();
    }

    // ------------------------------------------------------------------ the shared slots
    /** The creature slots someone's animals take: companions, captives and mounts. */
    public int slotsUsed(Actor who, long except) {
        int n = 0;
        if (g.animals != null) for (Animal a : g.animals.all()) {
            if (!a.alive || a.id == except) continue;
            boolean theirs = a.companion && a.tamedBy == who.id || a.captive && a.owner == who.id
                    || a.species.mount && a.tamedBy == who.id && (a.rider == who.id || a.command == Animal.Command.FOLLOW && a.commandBy == who.id);
            if (theirs) n += slots(a.species);
        }
        return n;
    }
    /** (0.5.0) Why this animal may not take a creature slot of theirs now (taken from a stable), or null. */
    public String slotRefusalFor(Actor who, Animal a) { return slotRefusal(who, slots(a.species), a.id); }
    private String slotRefusal(Actor who, int cost, long except) {
        int used = slotsUsed(who, except), most = slotsMost();
        if (used + cost > most) return cost > 1 ? "A creature this powerful takes both your creature slots (" + used + " of " + most + " in use)." : "Your creature slots are full (" + used + " of " + most + ").";
        return null;
    }

    // ------------------------------------------------------------------ saved
    public Map<String, Object> save() {
        Map<String, Object> m = new HashMap<>();
        m.put("tamed", ids(tamedEver)); m.put("captured", ids(capturedEver));
        Map<String, Object> ss = new HashMap<>();
        for (var e : sessions.entrySet()) ss.put(String.valueOf(e.getKey()), new HashMap<String, Object>(e.getValue()));
        m.put("sessions", ss);
        return m;
    }
    private static List<Object> ids(Set<Long> s) { List<Object> l = new ArrayList<>(); for (long v : s) l.add(String.valueOf(v)); return l; }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        if (m == null) return;
        for (var pair : List.of(new Object[]{"tamed", tamedEver}, new Object[]{"captured", capturedEver})) {
            Set<Long> s = (Set<Long>) pair[1]; s.clear();
            for (Object o : astratto.util.Json.list(m, (String) pair[0])) s.add(Long.parseLong(String.valueOf(o)));
        }
        sessions.clear();
        Map<String, Object> ss = astratto.util.Json.obj(m, "sessions");
        if (ss != null) for (var e : ss.entrySet()) if (e.getValue() instanceof Map<?, ?> mm) {
            Map<String, Integer> one = new HashMap<>();
            for (var x : mm.entrySet()) if (x.getValue() instanceof Number nn) one.put(String.valueOf(x.getKey()), nn.intValue());
            sessions.put(Long.parseLong(e.getKey()), one);
        }
    }

    /** (tests) every species' and kind's data present and its items known. */
    public static List<String> check() {
        List<String> out = new ArrayList<>();
        for (Species s : Species.values()) {
            Map<String, Object> d = species(s);
            if (d.isEmpty()) { out.add("no hunting data for " + s); continue; }
            for (String k : new String[]{"pelt", "malePelt", "rarePelt"}) if (d.get(k) instanceof String id && Items.find(id) == null) out.add(s + ": no item " + id);
            for (String r : roles(s)) if (training(r).isEmpty()) out.add(s + ": no training for " + r);
        }
        return out;
    }
}
