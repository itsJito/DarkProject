package dark.klasp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;

/** "How's it going?" and what a real person says back. David: nobody in this town reads you their paperwork no more. */
public final class SmallTalk {
    private SmallTalk() {}
    private static final Map<String, List<String>> GOALS = new HashMap<>();
    static {
        try (var in = SmallTalk.class.getResourceAsStream("/data/smalltalk.txt"); var r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] c = l.split(" \\| ");
                if (c.length != 2) throw new IllegalStateException("smalltalk.txt: " + l);
                GOALS.put(c[0].trim(), List.of(c[1].trim().split(" / ")));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    /** The checks read this: whose goal still got no words. */
    public static boolean written(String goal) { return goal == null || goal.isBlank() || GOALS.containsKey(goal); }

    /** What's on their mind, worst first. Skips anything they told somebody a minute ago. */
    public static String line(Rpg g, Npc n, String trait) {
        List<String> l = new ArrayList<>();
        // hurtin' or starvin' comes before how the job's going
        if (n.hp < n.maxHp() * .5f) return fresh(g, n, List.of("Honestly? Everything hurts.", "I've been better. I took a bad knock."));
        if (n.grief > .2f) return fresh(g, n, List.of("Not great. I lost somebody.", "I'm getting through it. Thanks for asking."));
        if (n.hunger > .75f) l.addAll(List.of("Starving. I haven't eaten all day.", "My stomach's been growling since noon."));
        if (n.fatigue > .7f) l.addAll(List.of("Beat. I need my bed.", "Running on coffee, mostly."));
        var w = g.timeSystem == null ? null : g.timeSystem.weather;
        if (w != null && w.rain > .5f) l.addAll(List.of("Wet. This rain won't quit.", "I'd be better if I'd brought an umbrella."));
        String goal = n.routine == null ? null : n.routine.ambition;
        if (goal != null && GOALS.containsKey(goal)) l.addAll(GOALS.get(goal));
        l.addAll(switch (trait) {
            case "lonely" -> List.of("It's nice to have someone to talk to.", "Most days nobody stops to chat.");
            case "talkative" -> List.of("Oh, don't get me started. How long have you got?", "Busy day! I love it.");
            case "nosy" -> List.of("Did you see who moved into the apartments?", "The police have been busy lately.");
            case "romantic" -> List.of("This city looks lovely at night.", "Do you believe in fate?");
            case "gruff" -> List.of("Hmph.", "I'm upright, aren't I?");
            default -> l.isEmpty() ? List.of("Nice day for it.", "Keeping busy?", "Same as always round here.") : List.<String>of();   // the filler's for folks with nothin' goin' on
        });
        return fresh(g, n, l);
    }
    private static String fresh(Rpg g, Npc n, List<String> l) {
        int at = Math.floorMod(n.id + n.conversations, l.size());
        for (int i = 0; i < l.size(); i++) {
            String s = l.get((at + i) % l.size());
            if (g.time - n.lastSaid(dark.ai.GangTalk.say(g, n, s)) > 240) return s;
        }
        return l.get(at);
    }
}
