package rpg.audio;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.world.Places;
import rpg.world.WorldMap;

/**
 * (0.4.2, gamefixes: configure the game's audio to each region, situation and context instead of playing them all
 * everywhere) Where the player is, as the ear hears it: the place (a jurisdiction's streets, a palace's, a wood, the open
 * country, a barren waste, a shore), the hour, whether a roof is overhead or the ground over them - read from the world
 * the player stands in, never from a list of spots. The music takes its mood from it and, where the jurisdiction or the
 * ground names pieces of its own ({@code data/audio.json}), plays those; the ambience bed takes its level from it,
 * fading between places rather than stepping. On the large map the old reading of the test map's own rectangles (its wood,
 * its counter, its palace) played the test map's wood and hymn at the same coordinates of the new world.
 */
public final class Soundscape {
    private final Rpg g;
    private final Map<String, Object> data;
    /** The jurisdiction or ground whose pieces the music plays (null: the general set). */
    private String region;
    private float bed = -1;

    public Soundscape(Rpg g) {
        this.g = g;
        Map<String, Object> m = Map.of();
        try (InputStream in = Soundscape.class.getResourceAsStream("/data/audio.json")) {
            if (in != null) m = astratto.util.Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (Exception broken) { System.err.println("[audio] audio.json could not be read: " + broken.getMessage()); }
        data = m;
    }

    /** (0.4.7) A section of the audio data (the weather beds'). */
    public Map<String, Object> section(String key) { return map(data, key); }

    /** What the place sounds like: the kinds of ground the ambience knows. */
    public enum Place { TOWN, FARMLAND, WOOD, OPEN, BARREN, COAST, INDOORS, UNDERGROUND }

    public String region() { return region; }

    // ------------------------------------------------------------------ the ambience
    /** The place as the ambience hears it. */
    public Place place() {
        float x = g.player.x, z = g.player.z;
        if (underground()) return Place.UNDERGROUND;
        if (g.vox.skyLight((int) Math.floor(x), (int) Math.floor(g.player.y + 1), (int) Math.floor(z)) < 0.2f) return Place.INDOORS;
        if (dark.world.DevCity.inCity(x, z)) return Place.TOWN;
        // outside the ring road: the woods all round, the open meadow to the east
        return x > 452 && z > 300 && z < 420 ? Place.OPEN : Place.WOOD;
    }

    /** The ambience bed's level for the place and hour, eased toward over the fade (seconds). */
    public float bedLevel(boolean night, float dt) {
        Map<String, Object> am = map(data, "ambience");
        Place p = place();
        float want = switch (p) {
            case UNDERGROUND -> num(am, "underground", 0);
            case INDOORS -> num(am, "indoors", 0.35f) * level(am, outdoorsPlace(), night);
            default -> level(am, p, night);
        };
        if (bed < 0) bed = want;
        bed += (want - bed) * Math.min(1, dt / Math.max(0.1f, num(am, "fade", 2.5f)));
        return bed;
    }
    /** The ambience file the bed loops. */
    public String bedFile() { return String.valueOf(map(data, "ambience").getOrDefault("file", "outdoorambience.ogg")); }

    private Place outdoorsPlace() {
        if (!Places.OUTSIDE.equals(Places.jurisdiction(g.player.x, g.player.z))) return Place.TOWN;
        return Place.OPEN;
    }
    private static float level(Map<String, Object> am, Place p, boolean night) {
        Map<String, Object> m = map(am, p.name().toLowerCase(java.util.Locale.ROOT));
        return num(m, night ? "night" : "day", 0.25f);
    }

    // ------------------------------------------------------------------ the world, read
    /** Under the ground: the player's feet a few cells below the ground's top here, with no sky over them. */
    private boolean underground() {
        int x = (int) Math.floor(g.player.x), z = (int) Math.floor(g.player.z);
        float depth = num(map(data, "music"), "undergroundDepth", 4);
        return g.player.y < rpg.world.Ground.at(g.player.x, g.player.z) + 1 - depth && g.vox.skyLight(x, (int) Math.floor(g.player.y + 1), z) < 0.1f;
    }
    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> m, String k) { return m.get(k) instanceof Map<?, ?> o ? (Map<String, Object>) o : Map.of(); }
    private static List<String> strings(Map<String, Object> m, String k) {
        if (!(m.get(k) instanceof List<?> l)) return List.of();
        List<String> out = new ArrayList<>();
        for (Object o : l) out.add(String.valueOf(o));
        return out;
    }
    private static float num(Map<String, Object> m, String k, float def) { return m.get(k) instanceof Number n ? n.floatValue() : def; }
}
