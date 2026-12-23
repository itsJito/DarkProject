package dark.story;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Things that have happened once and stay happened: a name and the world minute it went up. Missions, story beats and
 * one-time grants raise one here instead of every system growing its own little boolean and its own way to lose it.
 */
public final class Flags {
    private final Map<String, Double> raised = new TreeMap<>();

    public boolean has(String name) { return raised.containsKey(name); }
    /** Puts it up; true only the first time, so a one-time thing is one line: {@code if (flags.raise("x", now)) ...}. */
    public boolean raise(String name, double minute) { return raised.putIfAbsent(name, minute) == null; }
    /** The world minute it went up, or NaN when it hasn't. */
    public double since(String name) { return raised.getOrDefault(name, Double.NaN); }

    public Map<String, Object> save() { return new LinkedHashMap<>(raised); }
    public void load(Map<String, Object> m) {
        raised.clear();
        m.forEach((name, minute) -> raised.put(name, minute instanceof Number n ? n.doubleValue() : 0d));
    }
}
