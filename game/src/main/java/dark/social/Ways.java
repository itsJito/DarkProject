package dark.social;

import astratto.util.Json;
import dark.Data;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import rpg.ai.Npc;

/**
 * The rest of what somebody's like. The temperament says how ready they are to run or swing; this is how long they take
 * about it, what sets them off, what they do when the door's about to come in, and what comes out of their mouth.
 * Two people who'd both sooner not fight still don't go about it the same way.
 */
public record Ways(float touchy, float delay, float give, float run, float stand, float window, Plan plan, Map<String, List<String>> lines) {
    /** What they reach for first when the police are at the door. One each. */
    public enum Plan { FINISH, SLIP_OUT, CALL, RUSH, SAVE, LEAD, STAND, ODDS, REFUSE, GUARD, TALK_OUT, DUMP, LAST, LOOK, GIVE_UP, HIDE, BACK_OFF, WAIT, WATCH }

    private static final Map<Temperament, Ways> ALL = load();
    public static Ways of(Temperament t) { return ALL.get(t); }
    public static Ways of(Npc n) { return ALL.get(Temperament.of(n)); }

    /** Theirs if they've got one for it, or whatever anybody would say. Crews and coppers talk like crews and coppers. */
    public static String line(Npc n, String about, String otherwise) {
        if (n.watch() || n.soldier || rpg.ai.Squads.crewed(n)) return otherwise;
        return own(n, about);
    }
    public static String own(Npc n, String about) {
        List<String> l = of(n).lines.get(about);
        return l.get((int) Math.floorMod(n.id / 3, (long) l.size()));
    }

    private static Map<Temperament, Ways> load() {
        Map<String, Object> m;
        try (var in = Ways.class.getResourceAsStream("/data/temperaments.json")) {
            if (in == null) throw new IllegalStateException("data/temperaments.json is missing");
            m = Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new IllegalStateException("data/temperaments.json: " + e.getMessage(), e); }
        Map<Temperament, Ways> all = new EnumMap<>(Temperament.class);
        for (Temperament t : Temperament.values()) {
            Map<String, Object> d = Data.obj(m, t.code);
            Map<String, List<String>> lines = new java.util.HashMap<>();
            for (String k : List.of("shot", "close", "cops", "scene", "raid")) {
                List<String> l = Data.raw(d, k).stream().map(Object::toString).toList();
                if (l.isEmpty()) throw new IllegalStateException(t + " has nothing to say about " + k);
                lines.put(k, l);
            }
            all.put(t, new Ways((float) Data.num(d, "touchy", 1), (float) Data.num(d, "delay", .5), (float) Data.num(d, "give", 0), (float) Data.num(d, "run", 0),
                    (float) Data.num(d, "stand", 0), (float) Data.num(d, "window", .2), Plan.valueOf(Data.str(d, "plan", "STAND")), lines));
        }
        return all;
    }
}
