package dark.talk;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Reads every line in the book without startin' the game. Y'all typed it, this proofreads it. */
class LineBookTest {
    private static final Pattern SUN = Pattern.compile("(?i)\\b(sunny|sun's out|sunshine)\\b"), RAIN = Pattern.compile("(?i)\\b(this rain|raining|umbrella|soaked)\\b");
    private static void none(String what, List<String> bad) { assertTrue(bad.isEmpty(), what + ": " + String.join(" ; ", bad)); }

    @Test void linesFitTheBubble() {
        List<String> bad = new ArrayList<>();
        // a text message wraps on the phone, so it gets more room than a bubble over somebody's head
        for (var r : LineBook.book().all()) for (String s : r.says()) if (LineBook.SLOT.matcher(s).replaceAll("something").length() > (r.topic().equals("text") ? 140 : 96)) bad.add(r.at() + " (" + s.length() + ") " + s);
        none("too long", bad);
    }
    @Test void nothingIsWrittenTwice() {
        Map<String, String> at = new HashMap<>(); List<String> bad = new ArrayList<>();
        for (var r : LineBook.book().all()) { String k = r.topic() + r.needs() + r.says(), was = at.put(k, r.at()); if (was != null) bad.add(was + " and " + r.at()); }
        none("same line, same conditions", bad);
    }
    @Test void weatherLinesAskAboutTheWeather() {
        List<String> bad = new ArrayList<>();
        for (var r : LineBook.book().all()) {
            String all = String.join(" ", r.says());
            if (SUN.matcher(all).find() && !r.about("dry") || RAIN.matcher(all).find() && !r.about("rain", "type", "goal") && !r.topic().equals("card.hi.wet")) bad.add(r.at() + " " + all);
        }
        none("talks about weather it never checked", bad);
    }
    @Test void nobodyAsksForOppositeThings() {
        List<String> bad = new ArrayList<>();
        for (var r : LineBook.book().all()) {
            var l = new ArrayList<>(r.needs()); l.addAll(r.implied());
            for (var a : l) for (var b : l) if (a.key().equals(b.key()) && a.op() == '?' && b.op() == '?' && a.not() != b.not() && a.not()) bad.add(r.at() + " " + a + " and " + b);
        }
        none("can't ever be said", bad);
    }
    /** Anybody can say an "any" line, so all three crews need their own way of puttin' it. */
    @Test void everyCrewHasTheirOwnWords() {
        Set<String> bad = new TreeSet<>();
        for (var r : LineBook.book().all()) if (r.any()) for (String s : r.says()) for (var g : List.of(dark.role.Roles.Role.KINFOLK, dark.role.Roles.Role.DEMONIOS, dark.role.Roles.Role.YAKUZA)) {
            String line = s.replace("{name}", "Dale").replace("{daypart}", "Morning"); int before = dark.ai.GangTalk.missed.size(); dark.ai.GangTalk.put(g, 7, line);
            if (dark.ai.GangTalk.missed.size() > before) bad.add(r.at() + " " + s);
        }
        none("no crew version", new ArrayList<>(bad));
    }
    @Test void aFightAlwaysHasSomethingForAnybody() {
        List<String> bad = new ArrayList<>();
        for (String t : LineBook.book().names()) if (t.startsWith("fight") && LineBook.book().topic(t).stream().noneMatch(r -> r.fits(k -> null))) bad.add(t);
        none("somebody'd be speechless", bad);
    }
    /** The closest fit really does beat the broad one, and a line about a body never gets a joke. */
    @Test void theMoodIsRespected() {
        Map<String, Object> f = new HashMap<>(Map.of("grave", true, "type", "crypto", "dry", true));
        List<String> bad = new ArrayList<>();
        for (var r : LineBook.book().topic("street")) if (r.says().size() > 1 && r.fits(f::get)) bad.add(r.at());
        none("jokes at a funeral", bad);
    }
}
