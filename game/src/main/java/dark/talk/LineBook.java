package dark.talk;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything folks in this town can say, out of data/talk. Simon, Chris: y'all want a line in, type it in the .txt, no Java. street.txt says how.
 * Closest fit to the moment wins, that's Elan Ruskin's trick. Good lookin' out on that link, Hoodie, it saved me a week.
 */
public final class LineBook {
    static final List<String> FILES = List.of("street", "how", "card", "moment", "with", "react", "cops", "crime", "racket", "phone", "scenes", "haggle", "news", "fight", "rivals");
    /** One thing that's gotta be true: key, !key, key=a|b, key~part, key<n, key>n. */
    public record Need(String key, char op, String want, boolean not) {
        boolean met(Function<String, Object> f) {
            Object v = f.apply(key);
            boolean yes = switch (op) {
                case '?' -> v instanceof Boolean b ? b : v != null;
                case '<' -> v instanceof Number n && n.doubleValue() < Double.parseDouble(want);
                case '>' -> v instanceof Number n && n.doubleValue() > Double.parseDouble(want);
                case '~' -> v != null && any(p -> v.toString().contains(p));
                default -> v != null && any(p -> v.toString().equals(p));
            };
            return yes != not;
        }
        private boolean any(Predicate<String> p) { for (String s : want.split("\\|")) if (p.test(s)) return true; return false; }
        @Override public String toString() { return (not ? "!" : "") + key + (op == '?' ? "" : op + want); }
    }
    /** Something to say and what has to be so. More than one in says: they take turns. */
    public record Rule(String topic, List<Need> needs, List<Need> implied, List<String> says, String sets, boolean any, String at) {
        public int score() { return needs.size(); }
        public boolean fits(Function<String, Object> f) {
            for (Need n : needs) if (!n.met(f)) return false;
            for (Need n : implied) if (!n.met(f)) return false;
            return true;
        }
        public boolean about(String... keys) { for (Need n : needs) for (String k : keys) if (n.key.equals(k)) return true; return false; }
    }

    private final Map<String, List<Rule>> topics = new LinkedHashMap<>();
    /** Already in a crew's own words, so nobody translates it twice. */
    public final Set<String> own = new LinkedHashSet<>();
    static final Pattern SLOT = Pattern.compile("\\{([a-z.]+)}");
    private static final LineBook BOOK = new LineBook();
    public static LineBook book() { return BOOK; }

    private LineBook() {
        for (String f : FILES) try (var in = LineBook.class.getResourceAsStream("/data/talk/" + f + ".txt"); var r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) { read(f, r); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private void read(String file, BufferedReader r) throws IOException {
        String topic = null; List<Need> needs = List.of(); boolean any = false; int row = 0;
        for (String l; (l = r.readLine()) != null; ) {
            row++; l = l.trim(); String at = file + ".txt:" + row;
            if (l.startsWith("##")) { topic = l.substring(2).trim(); needs = List.of(); any = false; continue; }
            if (l.isEmpty() || l.startsWith("#")) continue;
            if (l.startsWith("[")) {
                if (!l.endsWith("]")) throw new IllegalStateException(at + " never closes its bracket");
                needs = new ArrayList<>(); any = false;
                for (String w : l.substring(1, l.length() - 1).trim().split("\\s+")) if (w.equals("any")) any = true; else if (!w.isEmpty()) needs.add(need(w, at));
                continue;
            }
            if (topic == null) throw new IllegalStateException(at + " has no topic over it");
            String sets = null; int plus = l.lastIndexOf(" +");
            if (plus > 0 && l.substring(plus + 2).matches("[a-z_]+")) { sets = l.substring(plus + 2); l = l.substring(0, plus).trim(); }
            List<String> says = List.of(l.split("\\s*>>\\s*"));
            topics.computeIfAbsent(topic, k -> new ArrayList<>()).add(new Rule(topic, List.copyOf(needs), implied(topic, needs, says, any), says, sets, any, at));
            if (!any) own.addAll(says);
        }
    }
    private static Need need(String w, String at) {
        boolean not = w.startsWith("!"); if (not) w = w.substring(1);
        for (int i = 0; i < w.length(); i++) if ("=~<>".indexOf(w.charAt(i)) >= 0) return check(new Need(w.substring(0, i), w.charAt(i), w.substring(i + 1), not), at);
        return check(new Need(w, '?', "", not), at);
    }
    private static Need check(Need n, String at) {
        String k = n.key.startsWith("o.") ? n.key.substring(2) : n.key;
        if (!k.startsWith("told.") && !Facts.KNOWN.contains(k)) throw new IllegalStateException(at + ": nobody knows what '" + n.key + "' is");
        return n;
    }
    /** What you shouldn't have to type every time: no bits over a body, no civilian jokes out of a cop, and a blank's gotta have somethin' in it. */
    private static List<Need> implied(String topic, List<Need> needs, List<String> says, boolean any) {
        List<Need> l = new ArrayList<>(); Rule r = new Rule(topic, needs, List.of(), says, null, any, "");
        if (!topic.startsWith("fight")) {
            // whoever's on this job is on it, crew or not: the racket fact says whose, Rackets says who
            if (!any && !topic.startsWith("racket") && !topic.startsWith("haggle") && !topic.startsWith("rival") && !r.about("crew", "gang", "goal", "job", "cop", "medic", "soldier", "officer", "role")) { l.add(new Need("gang", '?', "", true)); l.add(new Need("uniform", '?', "", true)); }
            if (says.size() > 1 && !any && !r.about("o.crew", "o.gang", "o.job", "o.cop", "o.medic", "o.soldier", "o.role", "samecrew", "senior")) {
                // crew business stays with the crew. First run had the Kinfolk pitchin' the logo to some lady at the bus stop
                if (r.about("crew")) l.add(new Need("samecrew", '?', "", false)); else { l.add(new Need("o.gang", '?', "", true)); l.add(new Need("o.uniform", '?', "", true)); }
            }
            // you spoke to 'em, so they owe you somethin' whatever's layin' in the street. The jokes still stay home
            if (!(topic.startsWith("rival") || topic.startsWith("mug") || topic.startsWith("racket") || topic.startsWith("moment") && !r.about("type", "tourist") || (any || r.about("officer", "medic", "crew")) && (topic.startsWith("card") || topic.equals("done"))) && !r.about("grave", "hurt", "o.hurt", "grief", "o.grief")) l.add(new Need("grave", '?', "", true));
        }
        for (String s : says) { var m = SLOT.matcher(s); while (m.find()) l.add(new Need(m.group(1), '?', "", false)); }
        return l;
    }

    public List<Rule> topic(String t) { return topics.getOrDefault(t, List.of()); }
    public Set<String> names() { return topics.keySet(); }
    public List<Rule> all() { List<Rule> l = new ArrayList<>(); topics.values().forEach(l::addAll); return l; }
    /** Whose goal still got no words. */
    public boolean written(String goal) { return goal == null || goal.isBlank() || topic("how").stream().anyMatch(r -> r.needs.stream().anyMatch(n -> n.key.equals("goal") && n.want.equals(Facts.word(goal)))); }
    /** One line picked by number, not by who said what lately: same number, same words, every time you look. Never the one right before it. */
    public String told(String topic, String tag, int tell, String not) {
        List<String> l = new ArrayList<>(); for (Rule r : topic(topic)) if (r.says.size() == 1 && r.fits(k -> k.equals("tag") ? tag : null) && !r.says.getFirst().equals(not)) l.add(r.says.getFirst());
        return l.isEmpty() ? "" : l.get(Math.floorMod(tell, l.size()));
    }
    static String fill(String s, Function<String, Object> f) {
        s = SLOT.matcher(s).replaceAll(m -> Matcher.quoteReplacement(String.valueOf(f.apply(m.group(1)))));
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);   // "the Family moved in" started small, right on film
    }
}
