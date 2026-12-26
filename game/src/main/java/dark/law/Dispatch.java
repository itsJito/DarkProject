package dark.law;

import astratto.skaletech.Bulletin;
import astratto.util.Json;
import dark.City;
import dark.Data;
import dark.life.Wardrobe;
import dark.world.DevCity;
import java.nio.charset.StandardCharsets;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Appearance;
import rpg.audio.SpeechTrack;

/**
 * The voice on the police radio, when it's you they're on about. Somebody has to have seen you, and told somebody. What
 * gets read out is what's in the case file and nothing else: no witness, no broadcast; a mask, no face.
 */
public final class Dispatch {
    public enum Kind { REPORT, UPDATE, NAMED, CONTACT, LOST, RAISE, CLEAR }
    /** A few words that mean something, where they are, and what colour they were. part: which bit of the figure. */
    public record Mark(int from, int to, int rgb, String part) {}
    public record Part(int rgb, String type) {}
    /** One broadcast, ready to read. */
    public static final class Call {
        public final Kind kind; public final long incident; public final int tier; public final String dept, text;
        public final List<Mark> marks; public final Map<String, Part> figure;
        public SpeechTrack track; public Bulletin card; public double start = -1;
        Call(Kind kind, long incident, int tier, String dept, String text, List<Mark> marks, Map<String, Part> figure) { this.kind = kind; this.incident = incident; this.tier = tier; this.dept = dept; this.text = text; this.marks = marks; this.figure = figure; }
        /** How far into the text they've got. */
        public int read(double now) { if (track == null) return 0; int i = track.index(now); return i == 0 ? 0 : track.beats.get(i - 1).end(); }
    }
    /** What we'd told everybody about a case by the last time we looked. */
    private static final class Told { double seenAt; boolean said, named, contact; int stars; Map<String, String> desc = Map.of(); double nextAt; float x, z, px, pz; double movedAt; Enforcement.Pursuit pursuit; }

    /** Let the reports come in before opening your mouth, and leave a gap between calls (s). */
    static final double SETTLE = .5, GAP = .8, AGAIN = 14, TYPING = 3.2;
    private final Rpg g; private final City city;
    private final Map<String, Object> book;
    private final Map<Long, Told> told = new HashMap<>();
    private final Map<String, Deque<Integer>> decks = new HashMap<>();
    private final Random dice = new Random();
    private final Deque<Call> waiting = new ArrayDeque<>();
    public Call now; public final List<String> log = new ArrayList<>();
    private double next, quietTill; private boolean primed;
    /** Everything up to here is old news: you died or got booked over it. */
    private double oldNews = -1;

    public Dispatch(Rpg g, City city) {
        this.g = g; this.city = city;
        try (var in = Dispatch.class.getResourceAsStream("/data/dispatch.json")) {
            if (in == null) throw new IllegalStateException("data/dispatch.json is missing");
            book = Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new IllegalStateException("data/dispatch.json: " + e.getMessage(), e); }
    }

    /** Whatever's on file already has been read out already. */
    public void loaded() { told.clear(); waiting.clear(); now = null; primed = false; oldNews = -1; }
    private boolean done() { return !g.player.alive || city.law.state == CityLaw.State.INCARCERATED || g.law.inCustody(g.player); }
    /** Dead or in cuffs, the radio shuts up. David: hearin' about yourself at the hospital door was wild. */
    private void hush() { waiting.clear(); now = null; if (!g.player.alive || city.law.state == CityLaw.State.INCARCERATED) oldNews = g.state.minutes; }

    public void update() {
        if (done()) hush();
        if (now != null) {
            float t = (float) (g.time - now.start);
            speak(now);
            if (now.card.done(t)) { now = null; quietTill = g.time + GAP; }
        }
        if (g.time >= next) { next = g.time + .2; look(); }
        if (now == null && g.time >= quietTill && !waiting.isEmpty() && g.player.alive) begin(waiting.pollFirst());
    }
    private void begin(Call c) {
        now = c; c.start = g.time;
        // however much they got to say, it's typed out in about three seconds
        double full = new SpeechTrack(c.text, 911, 0).duration();
        c.track = new SpeechTrack(c.text, 911, g.time + Bulletin.Timing.RADIO.talkAt(), Math.min(.6, TYPING / full));
        c.card = new Bulletin(Bulletin.Timing.RADIO.reading(c.text.length()), (float) c.track.duration() - .65f);
        log.add(c.kind + ": " + c.text); if (log.size() > 80) log.removeFirst();
        city.notices.journal("Dispatch: " + c.text);
        if (g.sfx != null) g.sfx.ui("wanted_identifieradded", .5f);
    }
    private void speak(Call c) {
        var track = c.track; int visible = track.index(g.time);
        if (visible <= track.cursor || g.sfx == null) return;
        for (int j = visible - 1; j >= track.cursor; j--) {
            var beat = track.beats.get(j);
            if (beat.slice() < 0) continue;
            if (g.time - track.lastSound >= .045 && g.time - track.start - beat.at() < .085) { g.sfx.radio(beat); track.lastSound = g.time; }
            break;
        }
        track.cursor = visible;
    }

    // ------------------------------------------------------------------ what's changed
    private void look() {
        var e = city.enforcement;
        boolean quiet = done();
        told.keySet().removeIf(id -> !e.incidents.containsKey(id));
        for (var in : e.incidents.values()) {
            var l = in.links.get(city.me);
            Told t = told.get(in.id);
            // it's only news to you if it's about you
            if (in.truth() != city.me) { told.remove(in.id); continue; }   // somebody else did it. Not your problem, not your radio
            if (l == null || l.cleared || !in.discovered) { if (t != null && t.said && !quiet && in.minutes > oldNews) { queue(Kind.CLEAR, in, null, t); } told.remove(in.id); continue; }
            if (t == null) { t = new Told(); t.seenAt = g.time; t.x = t.px = in.lastX; t.z = t.pz = in.lastZ; told.put(in.id, t); if (!primed) { t.said = true; mark(in, l, t); } }
            if (Math.hypot(in.lastX - t.x, in.lastZ - t.z) > 2.5) { t.px = t.x; t.pz = t.z; t.x = in.lastX; t.z = in.lastZ; t.movedAt = g.time; }
            if (quiet) { mark(in, l, t); t.said = true; continue; }
            if (!t.said) {
                if (g.time - t.seenAt < SETTLE) continue;
                t.said = true; queue(Kind.REPORT, in, l, t); mark(in, l, t); t.nextAt = g.time + AGAIN; continue;
            }
            boolean live = in.pursuit == Enforcement.Pursuit.PURSUING || in.pursuit == Enforcement.Pursuit.CONTAINMENT;
            boolean was = t.pursuit == Enforcement.Pursuit.PURSUING || t.pursuit == Enforcement.Pursuit.CONTAINMENT;
            // an old case only comes back on the air if they're right on you again
            if (in.minutes <= oldNews && !(live && !was)) { mark(in, l, t); t.said = true; continue; }
            boolean over = in.pursuit == Enforcement.Pursuit.DORMANT || in.pursuit == Enforcement.Pursuit.RESOLVED;
            boolean wasOver = t.pursuit == Enforcement.Pursuit.DORMANT || t.pursuit == Enforcement.Pursuit.RESOLVED;
            boolean named = l.stage.ordinal() >= Enforcement.Stage.CONFIRMED.ordinal();
            if (over && !wasOver) queue(Kind.CLEAR, in, l, t);
            else if (over) { mark(in, l, t); continue; }
            else if (in.stars > t.stars && in.stars >= 2) queue(Kind.RAISE, in, l, t);
            else if (g.time < t.nextAt) continue;   // it'll keep. Say it all at once when they've drawn breath
            else if (live && !was) queue(Kind.CONTACT, in, l, t);
            else if (was && !live) queue(Kind.LOST, in, l, t);
            else if (named && !t.named) queue(Kind.NAMED, in, l, t);
            else if (news(l.desc, t.desc)) queue(Kind.UPDATE, in, l, t);
            else { t.stars = in.stars; continue; }
            mark(in, l, t); t.nextAt = g.time + AGAIN;
        }
        primed = true;
    }
    private static void mark(Enforcement.Incident in, Enforcement.Link l, Told t) { t.desc = new HashMap<>(l.desc); t.stars = in.stars; t.pursuit = in.pursuit; t.named = l.stage.ordinal() >= Enforcement.Stage.CONFIRMED.ordinal(); }
    private static boolean news(Map<String, String> a, Map<String, String> b) { for (var e : a.entrySet()) if ((e.getKey().startsWith("slot:") || e.getKey().equals("weapon")) && !e.getValue().equals(b.get(e.getKey()))) return true; return false; }

    private void queue(Kind k, Enforcement.Incident in, Enforcement.Link l, Told t) {
        // old news about the same thing doesn't get read out late
        waiting.removeIf(c -> in != null && c.incident == in.id && (k != Kind.UPDATE && c.kind != Kind.REPORT || c.kind == k));
        Call c = compose(k, in, l, t);
        if (k == Kind.RAISE) waiting.addFirst(c); else waiting.addLast(c);
        while (waiting.size() > 3) waiting.pollLast();
    }

    // ------------------------------------------------------------------ what gets said
    /** Text with the coloured bits kept track of. */
    private final class Script {
        final StringBuilder s = new StringBuilder(); final List<Mark> marks = new ArrayList<>(); final Map<String, Part> figure = new LinkedHashMap<>();
        final Map<String, String> say = new HashMap<>(); final Map<String, Object[]> tint = new HashMap<>();
        void add(String line) {
            if (line == null || line.isEmpty()) return;
            if (!s.isEmpty() && !line.startsWith(",") && !line.startsWith(" ")) s.append(' ');
            put(line);
        }
        /** Fills the holes in, holes inside holes too. */
        void put(String line) {
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i); int j = c == '{' ? line.indexOf('}', i) : -1;
                if (j < 0) { s.append(c); continue; }
                String key = line.substring(i + 1, j); int from = s.length();
                put(say.getOrDefault(key, ""));
                Object[] q = tint.get(key);
                if (q != null && s.length() > from) marks.add(new Mark(from, s.length(), (Integer) q[0], (String) q[1]));
                i = j;
            }
        }
        String done() {
            // a capital after a full stop, and none of that ".." or " ," business. Same length, so the colours stay put
            boolean cap = true;
            for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (cap && Character.isLetter(c)) { s.setCharAt(i, Character.toUpperCase(c)); cap = false; } else if (Character.isDigit(c)) cap = false; if (c == '.' || c == '!' || c == '?') cap = true; }
            return s.toString();
        }
    }

    private static String a(String w) { return ("aeiou".indexOf(w.charAt(0)) >= 0 ? "an " : "a ") + w; }
    private final java.util.LinkedHashSet<String> said = new java.util.LinkedHashSet<>();
    /** Said before, or going on a bit? Have another go. */
    private Call compose(Kind k, Enforcement.Incident in, Enforcement.Link l, Told t) {
        Call c = draft(k, in, l, t);
        for (int i = 0; i < 24 && (c.text.length() > 210 || said.contains(c.text)); i++) { Call d = draft(k, in, l, t); if (said.contains(c.text) || d.text.length() < c.text.length() && !said.contains(d.text)) c = d; }
        said.add(c.text); if (said.size() > 2000) said.remove(said.iterator().next());
        return c;
    }
    private Call draft(Kind k, Enforcement.Incident in, Enforcement.Link l, Told t) {
        Script s = new Script();
        int tier = in == null ? 1 : Math.max(1, in.stars);
        String level = tier >= 4 ? "high" : tier >= 2 ? "mid" : "low";
        int district = in == null ? Enforcement.district(g.player.x, g.player.z) : in.district;
        String dept = badge(Enforcement.department(district));
        s.say.put("dept", dept); s.say.put("district", Enforcement.districtName(district)); s.tint.put("district", new Object[]{PLACE, "place"});
        if (in != null) {
            String weapon = l == null ? null : l.desc.get("weapon");
            String crime = pick("crimes", weapon != null && Data.obj(book, "crimes").containsKey(in.kind + "+") && weapon.equals("CROSSBOW") ? in.kind + "+" : Data.obj(book, "crimes").containsKey(in.kind) ? in.kind : "*");
            s.say.put("crime", crime); s.say.put("crime:bare", crime.replaceFirst("^(a|an) ", "")); s.tint.put("crime", new Object[]{CRIME, "crime"}); s.tint.put("crime:bare", new Object[]{CRIME, "crime"});
            s.say.put("loc", where(in.x, in.z)); s.tint.put("loc", new Object[]{PLACE, "place"});
            s.say.put("near", where(in.lastX, in.lastZ)); s.tint.put("near", new Object[]{PLACE, "place"});
            s.say.put("dir", t == null ? "" : heading(t)); s.say.put("name", g.nameOf(city.me)); s.tint.put("name", new Object[]{NAME, "name"});
        }
        switch (k) {
            case REPORT -> {
                s.add(pick("open", level)); s.add(pick("report", source(l)));
                boolean known = describe(s, l, true, null);
                if (!known) s.add(pick("unknown"));
                weapon(s, l);
                if (in.badge) s.add(pick("badge"));
                if (known && dice.nextInt(3) > 0) s.add(remark(l));
                else if (Data.obj(book, "beats").containsKey(in.kind)) s.add(pick("beats", in.kind));
                s.add(pick("close", level));
            }
            case UPDATE -> {
                s.add(pick("update"));
                boolean changed = false; for (var e : l.desc.entrySet()) { String old = t.desc.get(e.getKey()); if (e.getKey().startsWith("slot:") && old != null && !old.equals(e.getValue())) changed = true; }
                describe(s, l, false, changed ? "changed" : "adds");
                if (!Objects.equals(l.desc.get("weapon"), t.desc.get("weapon"))) weapon(s, l);
                if (dice.nextBoolean()) s.add(remark(l));
            }
            case NAMED -> { s.add(pick("open", level)); s.add(pick("named")); describe(s, l, true, null); s.add(pick("close", level)); }
            case CONTACT -> { s.add(pick("contact")); describe(s, l, true, null); weapon(s, l); }
            case LOST -> { s.add(pick("lost")); describe(s, l, true, null); s.add(remark(l)); }
            case RAISE -> { s.add(pick("open", level)); s.add(pick("raise", String.valueOf(Math.clamp(tier, 2, 6)))); if (dice.nextBoolean()) describe(s, l, true, null); weapon(s, l); }
            case CLEAR -> s.add(pick("clear"));
        }
        return new Call(k, in == null ? 0 : in.id, tier, dept, s.done(), List.copyOf(s.marks), new LinkedHashMap<>(s.figure));
    }

    private static final int CRIME = 0xFF7A5A, PLACE = 0x8FC7FF, NAME = 0xFFD76A, ARMED = 0xFF5148;
    private static String badge(String department) { return DevCity.TOWN.equals(department) ? "DevTown" : "DevCity"; }
    /** Whose word it is, best first. */
    private static String source(Enforcement.Link l) {
        for (String w : new String[]{"officer:", "camera:"}) for (String s : l.sources.keySet()) if (s.startsWith(w)) return w.substring(0, w.length() - 1);
        return "witness";
    }
    /** Where that is, the way you'd say it to somebody driving there. */
    static String where(float x, float z) {
        var p = DevCity.placeAt(x, z);
        String district = Enforcement.districtName(Enforcement.district(x, z));
        if (p != null) return (p.use == DevCity.Use.UNIT ? "inside " : "at ") + the(p.name) + ", " + district;
        DevCity.Place by = null; double bd = 16;
        for (var q : DevCity.PLACES) {
            if (q.use == DevCity.Use.UNIT) continue;
            double d = Math.hypot(Math.max(0, Math.max(q.x0 - x, x - q.x1)), Math.max(0, Math.max(q.z0 - z, z - q.z1)));
            if (d == 0 && (q.use == DevCity.Use.PLAZA || q.use == DevCity.Use.PARK)) return "at " + the(q.name) + ", " + district;
            if (d < bd) { bd = d; by = q; }
        }
        return by == null ? "in " + district : (bd < 6 ? "outside " : "near ") + the(by.name) + ", " + district;
    }
    private static String the(String n) { return n.startsWith("Dev") || n.startsWith("The ") || n.startsWith("Unit") ? n : "the " + n; }
    private String heading(Told t) {
        float dx = t.x - t.px, dz = t.z - t.pz;
        if (Math.hypot(dx, dz) < 1.5 || g.time - t.movedAt > 20) return "";
        String ns = dz < 0 ? "north" : "south", ew = dx > 0 ? "east" : "west";
        return ", heading " + (Math.abs(dx) > 2.4 * Math.abs(dz) ? ew : Math.abs(dz) > 2.4 * Math.abs(dx) ? ns : ns + ew);
    }

    /** Who, and what they had on. False if nobody could say. */
    private boolean describe(Script s, Enforcement.Link l, boolean who, String way) {
        if (l == null) return false;
        String skin = l.desc.get("look:skin"), sex = l.desc.get("look:sex");
        boolean sure = l.confidence() >= .5f || !source(l).equals("witness");
        Map<String, Wardrobe.Look> on = new LinkedHashMap<>();
        for (String slot : Enforcement.ID_SLOTS) { String sku = l.desc.get("slot:" + slot); var k = sku == null ? null : city.wardrobe.lookOf(sku); if (k != null) on.put(slot, k); }
        String shoes = l.desc.get("look:shoes"); if (shoes != null && sure && city.wardrobe.lookOf(shoes) != null) on.put("shoes", city.wardrobe.lookOf(shoes));
        if (skin == null && on.isEmpty()) return false;
        boolean masked = on.containsKey("mask");
        if (skin != null) {
            int tone = Integer.parseInt(skin); String m = sex.equals("f") ? "female" : "male";
            String[] form = sex.equals("f") ? new String[]{"female", "woman", "female", "female subject"} : new String[]{"male", "man", "male", "male subject"};
            String p = tone(tone) + " " + form[dice.nextInt(form.length)];
            String build = l.desc.get("look:build"), hair = masked || on.containsKey("hat") ? null : l.desc.get("look:hair"), beard = masked ? null : l.desc.get("look:beard");
            if (build != null && !build.isEmpty() && dice.nextInt(3) == 0) p = build + " " + p;
            String more = hair != null && sure && dice.nextInt(5) < 3 ? hair : "";
            if (beard != null && sure && dice.nextInt(3) > 0) more = more.isEmpty() ? beard : more + " and " + beard;
            s.say.put("person", ("aeiou".indexOf(p.charAt(0)) >= 0 ? "an " : "a ") + p); s.tint.put("person", new Object[]{Appearance.SKIN[tone], "head"});
            s.say.put("who", "{person}" + (more.isEmpty() ? "" : " with " + more));
            s.figure.put("head", new Part(Appearance.SKIN[tone], m));
            if (hair != null) s.figure.put("hair", new Part(Integer.parseInt(l.desc.get("look:haircolor")), hair));
        } else s.say.put("who", "an unidentified suspect");
        for (var e : on.entrySet()) {
            String key = e.getKey(); var k = e.getValue();
            s.say.put("g:" + key, k.words(sure, dice.nextInt(3) == 0)); s.tint.put("g:" + key, new Object[]{k.swatch(), key});
            s.figure.put(key, new Part(k.swatch(), k.type() + " " + k.seen()));
        }
        String body = on.containsKey("outer") ? "outer" : on.containsKey("top") ? "top" : null, legs = on.containsKey("legs") ? "legs" : null;
        if (body != null) s.say.put("top", "{g:" + body + "}"); if (legs != null) s.say.put("legs", "{g:legs}");
        String wear = body != null && legs != null ? pick("wear") : body != null || legs != null ? pick("wearOne") : "";
        s.say.put("one", body != null ? "{top}" : "{legs}");
        if (!wear.isEmpty()) {
            // one more thing if it's worth having: the shirt under the coat, what's on the head, what's on the feet
            List<String> x = new ArrayList<>(); if (body != null && body.equals("outer") && on.containsKey("top")) x.add("top"); for (String q : new String[]{"hat", "eyes", "shoes"}) if (on.containsKey(q)) x.add(q);
            int n = Math.min(x.size(), sure ? 2 : 1); Collections.shuffle(x, dice);
            for (int i = 0; i < n; i++) wear += (i == n - 1 && n > 1 ? ", and " : i == 0 && n > 1 ? ", " : pick("extra").replace("{x}", "")) + "{g:" + x.get(i) + "}";
            for (String q : x.subList(n, x.size())) s.figure.remove(q);
        }
        s.say.put("wear", wear);
        if (way != null && !wear.isEmpty()) { String line = pick(way); s.add(line); }
        else if (who) s.add(pick(wear.isEmpty() ? "nowear" : "suspect"));
        if (masked) { s.say.put("mask", "{g:mask}"); s.put(pick("masked")); }
        return true;
    }
    private void weapon(Script s, Enforcement.Link l) {
        String w = l == null ? null : l.desc.get("weapon"); if (w == null) return;
        s.say.put("weapon", switch (w) { case "CROSSBOW", "BOW" -> "a firearm"; case "DAGGER", "SWORD" -> "a knife"; case "MACE", "WARHAMMER" -> "a blunt weapon"; case "AXE" -> "an axe"; case "THROWN" -> "an explosive"; default -> "a weapon"; });
        s.tint.put("weapon", new Object[]{ARMED, "weapon"}); s.figure.put("weapon", new Part(ARMED, w)); s.add(pick("armedAs"));
    }
    /** Something about how they look that'd help you find them. */
    private String remark(Enforcement.Link l) {
        List<String> tags = new ArrayList<>();
        Map<String, Wardrobe.Look> on = new HashMap<>();
        for (String slot : Enforcement.ID_SLOTS) { String sku = l.desc.get("slot:" + slot); var k = sku == null ? null : city.wardrobe.lookOf(sku); if (k != null) on.put(slot, k); }
        var body = on.getOrDefault("outer", on.get("top")); var legs = on.get("legs");
        if (body != null) {
            String t = body.type() + " " + body.seen(), c = body.color();
            if (c.matches(".*(orange|yellow|pink|fuchsia|lime|turquoise|magenta|neon).*")) tags.add("bright");
            if (dark(c) && legs != null && dark(legs.color())) tags.add("dark");
            if (t.contains("hood")) tags.add("hood"); if (t.contains("suit") || t.contains("blazer")) tags.add("suit"); if (t.contains("jersey")) tags.add("jersey");
            if (t.contains("dress ") && t.contains("short dress") || t.contains("tight dress")) tags.add("dress"); if (t.contains("print") || t.contains("plaid") || t.contains("graphic")) tags.add("loud");
            if (!body.mark().isEmpty() && !body.mark().equals("baggy") && !body.mark().equals("loose") && !body.mark().equals("oversized")) tags.add("ragged");
        }
        if (legs != null && legs.type().contains("shorts")) tags.add("shorts");
        if (body == null && legs == null && l.desc.containsKey("look:skin")) tags.add("bare");
        var mask = on.get("mask"); if (mask != null) tags.add(mask.type().contains("bandana") ? "bandana" : "fullmask");
        if (on.containsKey("hat")) tags.add("hat"); if (on.containsKey("eyes")) tags.add("shades");
        var shoes = l.desc.get("look:shoes") == null ? null : city.wardrobe.lookOf(l.desc.get("look:shoes"));
        if (shoes != null) { if (shoes.seen().contains("heels")) tags.add("heels"); if (shoes.seen().contains("boots")) tags.add("boots"); }
        String hair = l.desc.get("look:hair");
        if (hair != null && mask == null && !on.containsKey("hat")) { if (hair.contains("long")) tags.add("long"); if (hair.contains("shaved")) tags.add("bald"); if (l.desc.containsKey("look:beard")) tags.add("beard"); }
        return tags.isEmpty() ? "" : pick("remarks", tags.get(dice.nextInt(tags.size())));
    }
    private static boolean dark(String c) { return c.matches("(black|navy|charcoal|dark .*|midnight .*|indigo)"); }
    static String tone(int i) { return i < 2 ? "pale-skinned" : i < 4 ? "light-skinned" : i < 6 ? "tan-skinned" : i < 8 ? "brown-skinned" : i < 10 ? "dark brown-skinned" : "dark-skinned"; }
    /** What somebody who got a look at them could tell you, face or no face. */
    public static void looks(Appearance a, boolean masked, String shoes, Map<String, String> desc) {
        desc.put("look:skin", String.valueOf(Math.floorMod(a.skin, Appearance.SKIN_TONES))); desc.put("look:sex", a.female ? "f" : "m");
        desc.put("look:build", switch (Math.floorMod(a.bodyType, Appearance.BODY_TYPES)) { case 1 -> a.female ? "curvy" : "heavyset"; case 2 -> a.female ? "slender" : "skinny"; default -> ""; });
        if (shoes != null && !shoes.isEmpty()) desc.put("look:shoes", shoes);
        if (masked) return;
        String style = a.hairName().toLowerCase(Locale.ROOT), shade = Appearance.HAIR_NAMES[Math.floorMod(a.hairColor, Appearance.HAIR_COLORS)].toLowerCase(Locale.ROOT).replace("natural ", "").replace("medium ", "");
        desc.put("look:hair", switch (style) {
            case "bald" -> "a shaved head"; case "clipped short", "fade", "curly short" -> "short " + shade + " hair"; case "corn rows" -> shade + " cornrows"; case "medium dreads" -> shade + " dreads"; case "ponytail" -> a(shade + " ponytail");
            case "small afro" -> a(shade + " afro"); case "pompadour" -> a(shade + " pompadour"); case "flat top" -> a(shade + " flat top"); case "messy" -> "messy " + shade + " hair"; case "long and straight", "long and wavy" -> "long " + shade + " hair"; default -> "combed " + shade + " hair"; });
        desc.put("look:haircolor", String.valueOf(style.equals("bald") ? Appearance.SKIN[Math.floorMod(a.skin, Appearance.SKIN_TONES)] : Appearance.hairColor(a.hairColor)));
        int b = Math.floorMod(a.beard, Appearance.BEARDS);
        if (b > 0) { String n = Appearance.BEARD_NAMES[b].toLowerCase(Locale.ROOT); desc.put("look:beard", b == 1 ? "stubble" : n.contains("mustache") || n.equals("chevron") || n.equals("horseshoe") ? "a mustache" : n.contains("goatee") || n.equals("balbo") || n.equals("soul patch") || n.equals("hollywoodian") ? "a goatee" : n.equals("chin strap") ? "a chin strap" : n.equals("mutton chops") ? "sideburns" : "a beard"); }
        else desc.remove("look:beard");
    }

    /** A line out of the book. Every one of them gets used before any of them comes round again. */
    private String pick(String... path) {
        List<?> l = path.length == 1 ? Data.raw(book, path[0]) : Data.raw(Data.obj(book, path[0]), path[1]);
        if (l.isEmpty()) return "";
        var deck = decks.computeIfAbsent(String.join("/", path), k -> new ArrayDeque<>());
        if (deck.isEmpty()) { List<Integer> i = new ArrayList<>(); for (int k = 0; k < l.size(); k++) i.add(k); Collections.shuffle(i, dice); deck.addAll(i); }
        return l.get(deck.pollFirst()).toString();
    }
    /** (the checks) What would be said about a case right now. */
    public Call rehearse(Kind k, Enforcement.Incident in) { return compose(k, in, in.links.get(city.me), new Told()); }
}
