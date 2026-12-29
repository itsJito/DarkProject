package dark.ai;

import dark.role.Roles.Role;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * How a crew says what everybody else says. The town's lines are written once; a gang member opening their mouth goes
 * through gangtalk.txt first and comes out sounding like where they're from. Anything not in there is said as written,
 * and kept in {@link #missed} so it can be put in.
 */
public final class GangTalk {
    private GangTalk() {}

    private record Said(String[] kinfolk, String[] demonios, String[] yakuza) { String[] of(Role r) { return r == Role.KINFOLK ? kinfolk : r == Role.YAKUZA ? yakuza : demonios; } }
    private record Shape(Pattern p, Said said, int weight) {}
    private record Swap(String from, Said to) {}
    private static final Map<String, Said> EXACT = new HashMap<>();
    private static final List<Shape> SHAPES = new ArrayList<>();
    private static final List<Swap> SWAPS = new ArrayList<>();
    /** Things gang members said that nobody's written their version of. */
    public static final Set<String> missed = new LinkedHashSet<>();
    private static final Map<Role, Set<String>> OURS = Map.of(Role.KINFOLK, new java.util.HashSet<>(), Role.DEMONIOS, new java.util.HashSet<>(), Role.YAKUZA, new java.util.HashSet<>());

    static {
        try (var in = GangTalk.class.getResourceAsStream("/data/gangtalk.txt"); var r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] c = l.split(" \\| ");
                if (c.length != 4) throw new IllegalStateException("gangtalk.txt: " + l);
                Said s = new Said(c[1].trim().split(" / "), c[2].trim().split(" / "), c[3].trim().split(" / "));
                String key = c[0].trim();
                if (key.startsWith("~")) SWAPS.add(new Swap(key.substring(1).trim(), s));
                else if (key.contains("*")) {
                    StringBuilder re = new StringBuilder();
                    for (int i = 0; i < key.length(); i++) re.append(key.charAt(i) == '*' ? "(.*?)" : Pattern.quote(String.valueOf(key.charAt(i))));
                    SHAPES.add(new Shape(Pattern.compile(re.toString()), s, key.length()));
                } else EXACT.put(key, s);
                for (Role g : OURS.keySet()) OURS.get(g).addAll(List.of(s.of(g)));
            }
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        SHAPES.sort((a, b) -> b.weight - a.weight);
        SWAPS.sort((a, b) -> b.from.length() - a.from.length());
    }

    public static Role crew(Rpg g, Npc n) {
        if (g == null || g.city == null || g.city.roles == null || n == null) return null;
        var m = g.city.roles.crew(n.id);
        return m != null && m.role.gang() ? m.role : null;
    }
    /** What this one would actually say. Anybody not in a gang says it as written. */
    public static String say(Rpg g, Npc n, String text) {
        Role r = text == null ? null : crew(g, n);
        if (r == null && text != null && g != null && g.city != null && g.city.roles != null && n != null && g.city.roles.record(n.id, Role.YAKUZA) != null) r = Role.YAKUZA;
        if (r != null && g.city.factionOps.joined(n.id)) r = null;   // Hoodie: joined last week. You don't get the accent with the jacket
        String out = r == null ? text : put(r, n.id, text);
        // Simon: a made guy yelling for the cops, are you shitting me? Dies here, whoever wrote the line
        return out != null && wantsCops(out) && g != null && g.city != null && g.city.roles != null && n != null && g.city.roles.tight(n.id) ? tough(r, n.id, out) : out;
    }
    private static final Pattern COPS = Pattern.compile("(?i)\\b(call|calls|calling|phone|phoning|ring|fetch|get|need|tell|telling)\\b[^.!?]{0,20}\\b(cops?|police|policeman|satsu|law|guards?|911)\\b"
            + "|^(help[!,. ]+)?(police|officer|911)[!?.]*$|^officer[!?,]|where's a cop|\\bpolice can (deal|have)\\b|[.!] police[!.]$");
    private static final Pattern NOT = Pattern.compile("(?i)\\b(don't|do not|never|nobody|no one|no police|did you|you (call|tell|get))\\b");
    /** Asking for the law, as opposed to moaning about it. */
    static boolean wantsCops(String line) { return COPS.matcher(line).find() && !NOT.matcher(line).find(); }
    private static final String[] TOUGH = {"Back up off me.", "Stay the hell away from me!", "Not here. Not now.", "You don't want this problem."};
    private static String tough(Role r, long who, String line) { String l = pick(TOUGH, who, line); return r == null ? l : put(r, who, l); }

    public static String put(Role r, long who, String text) {
        String line = text.trim(), tail = "";
        if (OURS.get(r).contains(line) || dark.talk.LineBook.book().own.contains(line)) return text;   // wrote for them already
        Said s = EXACT.get(line);
        if (s != null) return pick(s.of(r), who, line);
        // a second sentence stuck on the end of the news
        for (Swap w : SWAPS) if (w.from.endsWith(".") && line.endsWith(" " + w.from)) { tail = " " + w.to.of(r)[0]; line = line.substring(0, line.length() - w.from.length() - 1); break; }
        for (Shape k : SHAPES) {
            Matcher m = k.p.matcher(line);
            if (!m.matches()) continue;
            String out = pick(k.said.of(r), who, line);
            for (int i = 1; i <= m.groupCount(); i++) out = out.replace("{" + i + "}", swap(r, m.group(i)));
            return out + tail;
        }
        String out = swap(r, line);
        if (out.equals(line) && tail.isEmpty() && missed.size() < 400) missed.add(line);
        return out + tail;
    }
    private static String swap(Role r, String s) {
        for (Swap w : SWAPS) if (s.contains(w.from)) return s.replace(w.from, w.to.of(r)[0]);
        return s;
    }
    /** The same person puts the same thing the same way. */
    private static String pick(String[] l, long who, String line) { return l[(int) Math.floorMod(who * 31 + line.hashCode(), (long) l.length)]; }
}
