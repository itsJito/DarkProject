package rpg;

import astratto.util.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.actor.Appearance;

/**
 * The player's profiles (gamefixes: a title screen with up to five): each a character - a name and a look - and its own
 * save. A profile lives in {@code saves/profiles/<slot>/}: {@code profile.json} (who, when made, when last played, time
 * played) and {@code save.json} (the game itself, written by {@link SaveSystem}).
 */
public final class Profiles {
    private Profiles() {}

    public static final int MAX = 5;
    // (0.5.0) RPG_PROFILES_DIR keeps an automated play run's profiles apart from the player's own
    static Path root = System.getenv("RPG_PROFILES_DIR") != null ? Path.of(System.getenv("RPG_PROFILES_DIR")) : Path.of("saves", "profiles");

    /** One profile as the title screen shows it. */
    public static final class Profile {
        public final int slot;
        public String name;
        public Appearance look;
        public long created, lastPlayed;
        // Zero identifies profiles from before seeded rosters. Their authored cast stays intact.
        public long populationSeed;
        public final Map<String,String> officerNames=new HashMap<>();
        public double playSeconds;
        private boolean saved;
        /** The game version its save was last written by (blank: before saves carried one). */
        public String version = "";
        /** (DarkProject) The legal first and last name; {@link #name} is the nickname used in ordinary play. */
        public String first = "", last = "";
        /** (DarkProject) The walk chosen at creation (a Gait.Style name). */
        public String walk = "CIVILIAN";
        Profile(int slot) { this.slot = slot; }
        public Path save() { return dir(slot).resolve("save.json"); }
        /** A save there is, that this version can play (a save from an older minor version does not carry over). */
        public boolean hasSave() { return saved && !outdated(); }
        /** A save there is, from a minor version before this one: it cannot be continued, only begun again. */
        public boolean outdated() { return saved && !SaveSystem.compatible(version, Main.VERSION); }
    }

    static Path dir(int slot) { return root.resolve(String.valueOf(slot)); }

    /** Every profile there is, by slot (1 to 5). */
    public static List<Profile> list() {
        List<Profile> out = new ArrayList<>();
        for (int s = 1; s <= MAX; s++) { Profile p = read(s); if (p != null) out.add(p); }
        return out;
    }

    public static Profile read(int slot) {
        Path f = dir(slot).resolve("profile.json");
        if (!Files.isRegularFile(f)) return null;
        try {
            Map<String, Object> m = Json.parseObject(Files.readString(f, StandardCharsets.UTF_8));
            Profile p = new Profile(slot);p.saved=Files.isRegularFile(p.save());
            p.name = Json.str(m, "name", "Resident");
            List<Object> look = Json.list(m, "look");
            int[] l = new int[look == null ? 0 : look.size()];
            for (int i = 0; i < l.length; i++) l[i] = ((Number) look.get(i)).intValue();
            p.look = l.length == 0 ? new Appearance() : Appearance.fromArray(l);
            p.created = Json.lng(m, "created", 0); p.lastPlayed = Json.lng(m, "lastPlayed", 0);
            p.playSeconds = Json.num(m, "playSeconds", 0);
            p.populationSeed=Json.lng(m,"populationSeed",0);
            if(m.get("officerNames") instanceof Map<?,?> roster)
                roster.forEach((key,value)->p.officerNames.put(key.toString(),value.toString()));
            p.version = Json.str(m, "version", "");
            p.first = Json.str(m, "first", ""); p.last = Json.str(m, "last", "");
            p.walk = Json.str(m, "walk", "CIVILIAN");
            // (0.4.2, gamefixes: characters made in 0.4 showed as made in an earlier version) a profile written before its
            // first save carries no version; its save's own stamp says which version wrote it, never the unstamped default
            if (p.version.isBlank() && p.saved) p.version = savedBy(p.save());
            return p;
        } catch (IOException | RuntimeException e) {
            System.err.println("[profiles] could not read " + f + ": " + e.getMessage());
            return null;
        }
    }

    /** The version stamped in a save file (read from its head; the stamp is written first), or this version's when it has none. */
    public static String savedBy(Path save) {
        try (var in = Files.newBufferedReader(save, StandardCharsets.UTF_8)) {
            char[] head = new char[4096];
            int n = in.read(head);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"").matcher(new String(head, 0, Math.max(0, n)));
            if (m.find()) return m.group(1);
            Map<String, Object> all = Json.parseObject(Files.readString(save, StandardCharsets.UTF_8));
            return Json.str(all, "version", Main.VERSION);
        } catch (IOException | RuntimeException e) { return Main.VERSION; }
    }

    /** A new profile in the first free slot, or null when all five are taken. */
    public static Profile create(String name, Appearance look) {
        for (int s = 1; s <= MAX; s++) {
            if (read(s) != null) continue;
            Profile p = new Profile(s);
            p.name = name; p.look = look.copy(); p.created = p.lastPlayed = System.currentTimeMillis();
            p.populationSeed=java.util.concurrent.ThreadLocalRandom.current().nextLong(1,1L<<32);
            p.version = Main.VERSION;   // (0.4.2) a new character is of the version that made it
            write(p);
            return p;
        }
        return null;
    }

    public static boolean write(Profile p) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", p.name);
        m.put("populationSeed",p.populationSeed);
        m.put("officerNames",p.officerNames);
        List<Object> look = new ArrayList<>(); for (int v : p.look.toArray()) look.add(v);
        m.put("look", look);
        m.put("created", p.created); m.put("lastPlayed", p.lastPlayed); m.put("playSeconds", p.playSeconds);
        m.put("version", p.version); m.put("first", p.first); m.put("last", p.last); m.put("walk", p.walk);
        try {
            Files.createDirectories(dir(p.slot));
            Files.writeString(dir(p.slot).resolve("profile.json"), Json.write(m), StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) { System.err.println("[profiles] could not write profile " + p.slot + ": " + e.getMessage()); return false; }
    }

    /** Removes a profile and its save, for good. */
    public static void delete(int slot) {
        Path d = dir(slot);
        try (var files = Files.list(d)) { for (Path f : files.toList()) Files.deleteIfExists(f); Files.deleteIfExists(d); }
        catch (IOException e) { System.err.println("[profiles] could not delete profile " + slot + ": " + e.getMessage()); }
    }

    /** After a save: the time played and appearance, for the title screen's cards. */
    public static void played(Profile p, Rpg g, double seconds) {
        p.saved=true; p.version = Main.VERSION; p.lastPlayed = System.currentTimeMillis();
        p.playSeconds += seconds;
        p.look = g.player.look.copy();
        if (g.player.gaitStyle != null) p.walk = g.player.gaitStyle.name();
        write(p);
    }

    /** "3 h 12 min", "8 min". */
    public static String duration(double seconds) {
        long m = (long) (seconds / 60);
        return m >= 60 ? (m / 60) + " h " + (m % 60) + " min" : m + " min";
    }
}
