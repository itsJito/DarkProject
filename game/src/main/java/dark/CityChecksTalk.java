package dark;

import dark.ai.People;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import rpg.ai.Memory;
import rpg.ai.Npc;

import static dark.CityChecks.*;

/** Talking to everybody, in every state either of you could be in, and reading what comes back. */
final class CityChecksTalk {
    private CityChecksTalk() {}
    private static float px, pz;

    static void talkToEveryone() {
        t.section("Stress: talking to everybody");
        CityChecksEvents.bind(); CityChecksEvents.hour(14);
        c.loadout.holsterHand(); c.klasp.aimHeld = false;
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 5, 5);
        px = spot[0]; pz = spot[1];
        g.teleport(g.player, px, DevCity.FLOOR, pz); t.frames(10);
        g.ui.console.core.set("ai_disabled", "1");
        dress(true);
        g.player.restore(); g.player.bloodied = 0; g.player.wet = 0;
        List<People.Kind> kinds = List.of(People.Kind.CIVILIAN, People.Kind.TOURIST, People.Kind.VAGRANT, People.Kind.POLICE, People.Kind.SWAT, People.Kind.MEDIC, People.Kind.SOLDIER,
                People.Kind.MAFIA, People.Kind.DEMONIOS, People.Kind.KINFOLK, People.Kind.YAKUZA, People.Kind.HUSTLER);
        int silent = 0, asked = 0; Set<String> unheard = new TreeSet<>(), generic = new TreeSet<>();
        Map<String, Runnable> you = new LinkedHashMap<>();
        you.put("plain", () -> {});
        you.put("you're hurt", () -> g.player.hp = g.player.maxHp() * .3f);
        you.put("blood on you", () -> g.player.bloodied = .7f);
        you.put("no clothes", () -> dress(false));
        you.put("soaked", () -> g.player.wet = .9f);
        Map<String, java.util.function.Consumer<Npc>> them = new LinkedHashMap<>();
        them.put("in cuffs", n -> n.arrestedUntil = g.state.minutes + 600);
        them.put("hurt", n -> n.hp = n.maxHp() * .3f);
        them.put("saw a killing", n -> n.remember(new Memory("MURDER", 0, CityChecks.npc("omar").id, DevCity.CITY, g.state.minutes, 1, "witnessed", 0, 0, "saw it"), 24));
        them.put("running scared", n -> n.goal = rpg.ai.Brain.Goal.FLEE);
        for (var k : kinds) {
            System.out.println("    (talk) -- " + k);
            for (var y : you.entrySet()) {
                Npc n = make(k); y.getValue().run(); asked++;
                String said = press(n, "greet");
                if (said == null) { silent++; unheard.add(k + " / " + y.getKey() + " [" + c.klasp.social.last + "]"); }
                else if (!y.getKey().equals("plain") && !c.klasp.social.last.contains(y.getKey())) generic.add(k + " / " + y.getKey() + ": " + said + " [" + c.klasp.social.last + "]");
                show(y.getKey(), said);
                dress(true); g.player.restore(); g.player.bloodied = 0; g.player.wet = 0;
                away(n);
            }
            for (var s : them.entrySet()) {
                Npc n = make(k); s.getValue().accept(n); asked++;
                String said = press(n, "greet");
                if (said == null) { silent++; unheard.add(k + " / " + s.getKey() + " [" + c.klasp.social.last + "]"); }
                else if (!c.klasp.social.last.contains(s.getKey()) && !(n.watch() && s.getKey().equals("saw a killing"))) generic.add(k + " / " + s.getKey() + ": " + said + " [" + c.klasp.social.last + "]");
                show(s.getKey(), said);
                n.arrestedUntil = -1; away(n);
            }
            // the whole run with one of them: hello, small talk, a compliment twice, wind them up, push it, make up
            Npc n = make(k);
            List<String> run = new ArrayList<>();
            for (String id : List.of("greet", "small", "compliment", "compliment", "antagonize", "provoke", "defuse", "greet", "greet")) {
                n.fightTarget = 0; n.hostileToPlayer = false; n.fearOf = 0; n.goal = rpg.ai.Brain.Goal.IDLE;
                String said = id.equals("small") ? chat(n) : id.equals("compliment") ? ask(n, () -> c.klasp.social.compliment(n)) : press(n, id);
                asked++; run.add(id + ": " + said);
                if (said == null) { silent++; unheard.add(k + " / " + id); }
            }
            show("a whole conversation", String.join("  |  ", run));
            t.need(k + ": no line twice in one conversation", run.stream().map(s -> s.substring(s.indexOf(':') + 1)).filter(s -> !s.contains("null")).distinct().count() >= run.stream().filter(s -> !s.contains("null")).count() - 1);
            away(n); g.law.closeCase(g.player, DevCity.CITY);
        }
        // the wrong colours on the wrong corner
        for (var pair : List.of(new String[]{"DEMONIOS", "kinfolk_hoodie"}, new String[]{"KINFOLK", "demonios_hoodie"})) {
            var st = issued(pair[1]);
            Npc n = make(People.Kind.valueOf(pair[0]));
            var was = c.wardrobe.worn("top");
            var gm = c.wardrobe.add(st.sku, st.name, st.slot, st.index, st.color, "check"); c.wardrobe.wear(gm);
            String said = press(n, "greet"); show(pair[0] + " sees " + st.name, said);
            t.need(pair[0] + " notices the other lot's colours (" + said + ")", c.klasp.social.last.contains("wrong colours"));
            if (was != null) c.wardrobe.wear(was);
            c.wardrobe.garments.remove(gm); c.wardrobe.apply();
            away(n);
        }
        for (String s : generic) System.out.println("    (talk) missed the point: " + s);
        for (String s : dark.ai.GangTalk.missed) System.out.println("    (talk) nobody's written: " + s);
        t.need("everybody answers (" + silent + " of " + asked + " said nothing: " + unheard + ")", silent == 0);
        t.need("what they say fits what's going on (" + generic.size() + " didn't)", generic.isEmpty());
        // everyone who lives here with a name and a job
        int mute = 0, people = 0; Set<String> who = new TreeSet<>();
        for (Npc n : new ArrayList<>(g.npcs)) {
            if (n.routine == null || !n.alive) continue;
            people++;
            var d = g.dialogue.talk(n);
            if (d == null || d.text == null || d.text.isBlank() || d.choices.size() < 3) { mute++; who.add(n.name); }
            else if (people <= 70) System.out.println("    (talk) " + n.name + ", " + n.title + ": \"" + dark.ai.GangTalk.say(g, n, d.text) + "\" " + d.choices.stream().map(rpg.ui.Dialog.Choice::label).limit(3).toList());
        }
        t.need("every resident with a life has something to say (" + people + ", " + mute + " don't: " + who + ")", mute == 0);
        g.ui.console.core.set("ai_disabled", "0");
        g.player.restore();
    }
    private static dark.life.Wardrobe.Stock issued(String sku) { return c.wardrobe.issuedDefs.get(sku); }
    private static final List<dark.life.Wardrobe.Garment> off = new ArrayList<>();
    private static void dress(boolean on) {
        if (on) {
            for (var gm : off) c.wardrobe.wear(gm);
            off.clear();
            for (String[] s : new String[][]{{"top"}, {"legs"}}) if (c.wardrobe.worn(s[0]) == null)
                for (var st : c.wardrobe.shop.values()) if (st.slot.equals(s[0])) { c.wardrobe.wear(c.wardrobe.add(st.sku, st.name, st.slot, st.index, st.color, "check")); break; }
        } else for (String s : new String[]{"top", "legs", "outer"}) { var gm = c.wardrobe.worn(s); if (gm != null) { off.add(gm); gm.worn = false; } }
        c.wardrobe.apply();
    }
    private static Npc make(People.Kind k) {
        Npc n = People.make(g, k, px, pz - 1.8f, 0);
        n.duty = null; n.hunt = null; n.hostileToPlayer = false; n.fightTarget = 0; n.yaw = n.wantYaw = (float) Math.PI;
        n.observedFire = null; n.memories.clear();
        t.frames(2);
        return n;
    }
    private static void away(Npc n) { n.goal = rpg.ai.Brain.Goal.IDLE; n.fearOf = 0; n.fightTarget = 0; g.teleport(n, 16 + (n.id % 40), DevCity.FLOOR, 16); }
    private static String press(Npc n, String id) { return ask(n, () -> c.klasp.social.perform(n, id, g.state.newRequestId())); }
    private static String chat(Npc n) {
        var d = g.dialogue.talk(n);
        return ask(n, () -> g.ai.reply(n, c.services.smallTalk(n)));
    }
    private static String ask(Npc n, Runnable r) {
        t.frames(3); c.klasp.social.of(n).lastAt = -1e9;   // no waiting out the cooldown between goes
        n.speech = null;
        r.run();
        return n.speech;
    }
    private static void show(String when, String said) { System.out.println("    (talk) " + when + ": " + said); }

    // ------------------------------------------------------------------ the menu itself
    private static final java.util.regex.Pattern SHEET = java.util.regex.Pattern.compile("(?i)they regard you|\\(-?0\\.\\d|right now they want to|obligations:|\\bcitizen\\)");
    /** Presses every reply on everybody who's got a life. Each one has to do somethin' you can see or hear. */
    static void everyReply() {
        t.section("Talk: every reply does something");
        CityChecksEvents.bind(); CityChecksEvents.hour(14); g.ui.console.core.set("ai_disabled", "1"); c.loadout.holsterHand();
        try {
            int[] ran = {0, 0}; Set<String> labels = new TreeSet<>();
            for (Npc n : new ArrayList<>(g.npcs)) if (n.routine != null && n.alive && n.loaded && n.routine.visitor == null) pressAll(n, ran, labels);
            // the ones you only get with a badge, flowers, a friend or an offer
            Npc o = CityChecks.npc("omar"); float was = c.relations.of(o.id, c.me);
            enrol(dark.role.Roles.Role.LAW_ENFORCEMENT, 3); pressAll(o, ran, labels); c.roles.member(c.me).records.clear();
            c.relations.nudge(o.id, c.me, 2, "check"); g.state.mint(dark.item.CityItems.FLOWERS, 1); g.give(g.player, dark.item.CityItems.FLOWERS, 1); pressAll(o, ran, labels);
            c.relations.nudge(o.id, c.me, was - c.relations.of(o.id, c.me), "check");
            for (var of : c.roles.offers.values()) {
                Npc n = g.actor(dark.ai.Residents.IDS.getOrDefault(of.giver(), -1L)) instanceof Npc x && x.alive ? x : null; if (n == null) continue;
                stage(of.id(), dark.role.Roles.Stage.OFFERED); pressAll(n, ran, labels); c.roles.member(c.me).records.clear(); stage(of.id(), null);
            }
            System.out.println("    (talk) replies tried: " + labels);
            t.need("every reply does something you can see (" + ran[0] + " pressed, " + ran[1] + " dead)", ran[0] > 100 && ran[1] == 0);
            int unwritten = 0; for (Npc n : g.npcs) if (n.routine != null && !dark.talk.LineBook.book().written(n.routine.ambition)) { unwritten++; System.out.println("    (talk) no words for: " + n.routine.ambition); }
            t.need("everybody's goal has words (" + unwritten + " don't)", unwritten == 0);
        } finally { g.ui.closeAll(); g.ui.closeDialog(); g.ui.console.core.set("ai_disabled", "0"); }
    }
    private static void enrol(dark.role.Roles.Role r, int rank) {
        try { var m = dark.role.Roles.class.getDeclaredMethod("enrol", long.class, dark.role.Roles.Role.class, int.class, String.class); m.setAccessible(true); m.invoke(c.roles, c.me, r, rank, "police"); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    @SuppressWarnings("unchecked") private static void stage(String offer, dark.role.Roles.Stage s) {
        try { var f = dark.role.Roles.class.getDeclaredField("stages"); f.setAccessible(true); var k = dark.role.Roles.class.getDeclaredMethod("key", long.class, String.class); k.setAccessible(true);
            var m = (Map<Object, Object>) f.get(c.roles); Object key = k.invoke(java.lang.reflect.Modifier.isStatic(k.getModifiers()) ? null : c.roles, c.me, offer); if (s == null) m.remove(key); else m.put(key, s); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private static void pressAll(Npc n, int[] ran, Set<String> labels) {
        var s = c.klasp.social; float bx = n.x, by = n.y, bz = n.z;
        CityChecksPrompts.stage(n, 1.8f); n.goal = rpg.ai.Brain.Goal.IDLE; n.arrestedUntil = -1; n.fearOf = 0;
        int many = g.dialogue.talk(n).choices.size();
        for (int i = 0; i < many; i++) {
            if (!n.alive) break;
            if (n.distTo(g.player) > 2.5f) g.teleport(n, g.player.x, g.player.y, g.player.z - 1.8f);
            n.fightTarget = 0; n.hostileToPlayer = false; n.fearOf = 0; n.arrestedUntil = -1; n.goal = rpg.ai.Brain.Goal.IDLE; n.speech = null; n.speechUntil = -1;
            if (c.tasks.active != null) c.tasks.abandon();
            s.of(n).complimentedAt = -1e9; c.notices.queue.clear(); g.ui.closeAll();
            var d = g.dialogue.talk(n); if (i >= d.choices.size()) break;
            String label = d.choices.get(i).label(), hello = d.text; g.ui.dialog(d);
            if (s.conversation() == null) { ran[1]++; System.out.println("    DEAD: " + n.name + " won't even open"); break; }
            t.frames(4); s.choose(i); var screen = g.ui.screen; t.frames(3);   // a shop screen shuts itself out here on the plaza
            var up = s.conversation(); String said = n.speech, saw = "";
            if (said != null && !said.equals(hello) && !said.equals(dark.ai.GangTalk.say(g, n, hello))) saw += " says \"" + said + "\"";
            for (var q : c.notices.queue) saw += " note \"" + q.text() + "\"";
            if (screen != null) saw += " screen " + screen.getClass().getSimpleName();
            if (g.ui.dialog != null) saw += " menu \"" + g.ui.dialog.speaker + "\"";
            if (up != null && up.choices.stream().noneMatch(q -> q.label().equals("Goodbye"))) saw += " asks \"" + up.text + "\"";
            if (d.choices.get(i).closes() && up == null) saw += " ends";
            ran[0]++; labels.add(label.replaceAll("[$0-9,-]+", "#"));
            if (saw.isEmpty()) { ran[1]++; System.out.println("    DEAD: " + n.name + " / " + label); }
            else System.out.println("    (talk) " + n.name + " / " + label + ":" + saw);
            if (said != null && SHEET.matcher(said).find()) { ran[1]++; System.out.println("    READS THE SHEET: " + said); }
        }
        g.ui.closeAll(); g.ui.closeDialog(); g.teleport(n, bx, by, bz);
    }

    /**
     * Every line against everybody in town, in every weather, hour and mood, no pictures. Which ones can't nobody ever say, and which
     * ones won't shut up. Simon, Chris: run it after you type somethin' in. CITY_ONLY=everyLine CITY_DRAW=20
     */
    static void everyLine() {
        t.section("Talk: every line in the book");
        CityChecksEvents.bind(); CityChecksEvents.hour(14); g.ui.console.core.set("ai_disabled", "1");
        try {
            var book = dark.talk.LineBook.book(); Set<String> reached = new java.util.HashSet<>(); List<Npc> folks = new ArrayList<>();
            for (Npc n : g.npcs) if (n.alive) folks.add(n);
            String[] kinds = {"crypto", "wellness", "hoa", "radio", "founder", "guru", "influencer", "politics", "flipper", "brunch", "plain"}, sets = {"podcast", "brand", "foodie", "therapy", "plain"};
            String[] gags = {"rich", "air", "gold", "doors", "oxygen", "pod"};
            String[] tags = {"took", "nothing", "lost_it", "held_it", "alone", "crews", "full", "empty", "ours", "fought", "yours", "fight", "over", "body", "rain", "cop", "accept", "counter", "waver", "offended", "walk"}, whys = {"bump", "blood", "high", "talk", "rent", "theft", "break_in"}, spots = {"store", "diner", "hospital", "gunstore", "police", "clothing", "compound", "home"}, tempers = {"warm", "hotheaded", "timid", "calm"};
            String[] highs = {"drink", "weed", "pills", "acid", "ecstasy", "cocaine", "heroin", "meth"};
            // these only get asked with a tag or a place that fits, and this roll is random. Everything else owes you an answer
            Set<String> owed = new java.util.HashSet<>(); for (String x : book.names()) if (!x.startsWith("moment") && !x.startsWith("react") && !x.equals("chime") && !x.startsWith("chat.") && !x.startsWith("mug") && !x.startsWith("witness") && (x.startsWith("card") || book.topic(x).stream().anyMatch(r -> r.any() && r.needs().isEmpty()))) owed.add(x);
            Map<String, Integer> why = new java.util.HashMap<>(), skipped = new java.util.TreeMap<>(); int quiet = 0;
            String[] skies = {"dry", "rain", "snow", "fog", "wind"}; String[] clock = {"morning", "afternoon", "evening", "night"}; String[] moods = {"", "hungry", "tired", "broke", "rich", "drunk", "hurt", "grief", "o.hurt", "o.grief", "o.hungry", "o.broke", "o.tired", "grave", "knows", "owes", "o.owes", "o.drunk"};
            Map<String, Map<String, Object>> town = new LinkedHashMap<>();
            town.put("quiet", Map.of());
            town.put("raid", Map.of("raid", "packages", "raid.packages", 4, "raid.dumped", true)); town.put("raid2", Map.of("raid", "packages", "raid.packages", 4, "raid.dumped", false)); town.put("guns", Map.of("raid", "guns", "raid.guns", 3)); town.put("dud", Map.of("raid", "empty"));
            town.put("shops", Map.of("out", "bread", "out.at", "the store", "dear", "coffee", "dear.price", "$9")); town.put("break-in", Map.of("breakin", "television", "breakin.who", "Omar")); town.put("robbed", Map.of("robbed", "television", "robbed.told", true));
            town.put("job", Map.of("score", "television", "score.worth", "$90")); town.put("turf", Map.of("turf", "warehouse", "turf.crew", "the Yakuza", "turf.from", "the Kinfolk")); town.put("moved in", Map.of("turf", "warehouse", "turf.crew", "the Family")); town.put("ours", Map.of("turf", "warehouse", "turf.crew", "the Yakuza", "turf.ours", true)); town.put("pays", Map.of("pays", "The Corner Store", "pays.crew", "the Yakuza")); town.put("pays us", Map.of("pays", "The Corner Store", "pays.crew", "the Yakuza", "pays.ours", true)); town.put("refuses", Map.of("refuses", "The Corner Store", "refuses.crew", "the Yakuza")); town.put("refuses us", Map.of("refuses", "The Corner Store", "refuses.crew", "the Yakuza", "refuses.ours", true)); town.put("botched", Map.of("botched", true)); town.put("holds", Map.of("holds", "the Yakuza", "holds.at", "warehouse")); town.put("hit", Map.of("hit", "cleaned", "hit.crew", "the Kinfolk")); town.put("held", Map.of("hit", "held", "hit.crew", "the Kinfolk"));
            town.put("mess", Map.of("glass", true, "stolen", true, "fire", true, "litter", true, "broken", "crate", "wrecked", "bench"));
            town.put("case", Map.of("case", "theft", "case.where", "Downtown", "case.named", false, "case.lead", false)); town.put("lead", Map.of("case", "theft", "case.where", "Downtown", "case.named", false, "case.lead", true));
            town.put("desc", Map.of("case", "theft", "case.where", "Downtown", "case.named", false, "case.desc", "a black hoodie")); town.put("casing", Map.of("case", "murder", "case.where", "Downtown", "case.named", false, "case.weapon", "9mm")); town.put("named", Map.of("case", "theft", "case.where", "Downtown", "case.named", true));
            List<String> news = List.of("raid", "raid.packages", "raid.guns", "raid.dumped", "out", "out.at", "dear", "dear.price", "breakin", "breakin.who", "robbed", "robbed.told", "score", "score.worth", "botched", "holds", "holds.at", "turf", "turf.crew", "turf.from", "turf.ours", "pays", "pays.crew", "pays.ours", "refuses", "refuses.crew", "refuses.ours", "hit", "hit.crew", "glass", "stolen", "fire", "litter", "broken", "wrecked", "case", "case.where", "case.named", "case.lead", "case.desc", "case.weapon");
            var dice = new java.util.Random(7); int asked = 0, silent = 0; Map<String, Integer> said = new java.util.HashMap<>(); Set<String> mute = new TreeSet<>();
            for (Npc a : folks) {
                List<Npc> near = folks.stream().filter(x -> x != a && (a.watch() ? x.watch() : a.soldier ? x.soldier : c.roles.crew(a.id) != null ? c.roles.crew(x.id) != null : true)).toList();
                // there's one landlord in this town. Four rolls ain't enough to hear everything he's got
                int rounds = folks.stream().filter(x -> java.util.Objects.equals(x.title, a.title)).count() < 4 ? 16 : 4;
                for (var w : town.entrySet()) for (int k = 0; k < rounds; k++) {
                Npc b = near.isEmpty() || dice.nextInt(4) == 0 ? folks.get(dice.nextInt(folks.size())) : near.get(dice.nextInt(near.size())); if (a == b) continue;
                String sky = skies[dice.nextInt(5)], hour = clock[dice.nextInt(4)], mood = moods[dice.nextInt(moods.length)];
                for (String topic : book.names()) for (int again = 0; again < (topic.equals("chat.interrupted") ? 4 : 1); again++) {
                    if (topic.startsWith("fight") || !topic.equals("street") && !topic.equals("how") && !topic.equals("answer") && k > 0 || topic.equals("card.hi.family") && !c.roles.has(a.id, dark.role.Roles.Role.MAFIA)) continue;
                    // nobody at the bar was ever anybody but the player in here, so half of what a bartender's got never came up
                    boolean two = topic.equals("street") || topic.equals("answer") || topic.equals("chat.interrupted") || topic.startsWith("quarrel") || topic.startsWith("bar.") || topic.equals("shop.serve"); var f = c.banter.facts(a, two ? b : g.player);
                    for (String s : skies) f.with(s, s.equals(sky)); for (String s : clock) f.with(s, s.equals(hour)); for (String s : news) f.with(s, w.getValue().get(s));
                    for (String s : moods) if (!s.isEmpty()) f.with(s, false); f.with("grave", mood.equals("hurt") || mood.equals("grief") || mood.startsWith("o.hurt") || mood.startsWith("o.grief") || mood.equals("grave")); if (!mood.isEmpty()) f.with(mood, true);
                    if (a.routine != null && a.routine.visitor != null && !a.routine.visitor.equals("TOURIST") && a.role != Npc.Role.VAGRANT) f.with("type", kinds[dice.nextInt(kinds.length)]); else if (dark.ai.GangTalk.crew(g, a) != null) f.with("type", sets[dice.nextInt(sets.length)]);
                    for (String s : List.of("rich", "air", "gold", "doors", "oxygen", "pod")) f.with("told." + s, dice.nextInt(3) == 0); f.with("asked", dice.nextBoolean()); f.with("tag", topic.equals("with") && dice.nextBoolean() ? null : topic.equals("chat.interrupted") ? List.of("body", "fight", "rain", "cop").get(again) : tags[dice.nextInt(tags.length)]);   // four things can butt in, so everybody gets all four
                    if (topic.equals("with")) { f.with("at", dice.nextBoolean() ? null : spots[dice.nextInt(spots.length)]).with("temper", tempers[dice.nextInt(4)]).with("hour", dice.nextDouble() * 24); for (String s : List.of("youarmed", "heat", "copnear", "seated", "running", "clear", "dayoff")) f.with(s, dice.nextInt(5) == 0); f.with("youhurt", mood.equals("grave")); }
                    if (topic.startsWith("racket")) f.with("racket", List.of("mafia", "yakuza", "demonios", "kinfolk").get(dice.nextInt(4))).with("amount", "$60").with("shop", dice.nextBoolean() ? "place" : "The Corner Store").with("missed", dice.nextInt(3));
                    f.with("why", whys[dice.nextInt(7)]).with("hot", dice.nextBoolean());
                    if (topic.equals("card.hi.crew")) { int up = dice.nextInt(3); f.with("samecrew", true).with("senior", up == 1).with("under", up == 2); }
                    if (topic.equals("card.hi.high")) f.with("high", highs[dice.nextInt(highs.length)]);
                    f.with("gag", gags[dice.nextInt(gags.length)]);
                    if (topic.startsWith("react")) f.with("place", "The Corner Store");
                    for (var r : book.topic(topic)) if (r.fits(f)) reached.add(r.at());
                    var r = c.banter.choose(topic, a, f, true, topic.equals("street") ? 9 : 1); asked++;
                    if (r == null) {
                        if (!owed.contains(topic) || !meant(topic, a, f)) { asked--; skipped.merge(topic, 1, Integer::sum); continue; }
                        // Hoodie, you was right, I had street off the hook altogether. Now it's only quiet for a body or somebody grievin'
                        if ((topic.equals("street") || topic.equals("drunk.ramble")) && Boolean.TRUE.equals(f.apply("grave"))) { asked--; quiet++; continue; }
                        silent++; why.merge(topic + ", " + (a.watch() ? "police" : a.soldier ? "soldier" : a.role == Npc.Role.MEDIC ? "medic" : dark.ai.GangTalk.crew(g, a) != null ? "crew" : c.roles.crew(a.id) != null ? "family" : "civilian") + ", " + w.getKey() + ", " + (mood.isEmpty() ? "no mood" : mood), 1, Integer::sum); mute.add(topic + ": " + a.name + ", " + a.title + " " + w.getKey() + " " + sky + " " + mood); } else said.merge(r.at(), 1, Integer::sum);
                }
            }
            }
            List<String> never = new ArrayList<>(); int lines = 0;
            for (var r : book.all()) if (!r.topic().startsWith("fight")) { lines++; if (!reached.contains(r.at())) never.add(r.at() + " " + r.needs() + " " + r.says().get(0)); }
            for (String s : never) System.out.println("    (talk) nobody could ever say: " + s);
            int all = asked; var loud = said.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(12).toList();
            for (var e : loud) System.out.printf("    (talk) %.1f%% of everything: %s %s%n", 100.0 * e.getValue() / all, e.getKey(), book.all().stream().filter(r -> r.at().equals(e.getKey())).findFirst().map(r -> r.says().get(0)).orElse("?"));
            System.out.println("    (talk) quiet on the street over a body or grief, and that's right: " + quiet); System.out.println("    (talk) not counted, random tag or not their job: " + skipped);
            why.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(5).forEach(e -> System.out.println("    (talk) silent " + e.getValue() + "x: " + e.getKey()));
            mute.stream().limit(25).forEach(s -> System.out.println("    (talk) nothin' to say: " + s));
            System.out.println("    (talk) " + lines + " lines, " + reached.size() + " reached, " + folks.size() + " people, " + asked + " asked, " + silent + " silent");
            t.need("every line's got somebody who could say it (" + never.size() + " don't)", never.isEmpty());
            t.need("nobody's a broken record: the most said line is under 2% of the talkin'", loud.get(0).getValue() < asked * .02);
            t.need("everybody's got somethin' to say (" + silent + " of " + asked + " didn't)", silent < asked * .01);
        } finally { g.ui.console.core.set("ai_disabled", "0"); }
    }

    /** Is it even they job to answer this one? A baker ain't got to charge you with nothin'. */
    private static boolean meant(String topic, Npc a, dark.talk.Facts f) {
        return switch (topic) {
            case "card.hi.official", "card.cop.warn", "card.cop.charge", "card.gun.cop" -> a.watch(); case "card.medic.busy", "card.patched" -> a.role == Npc.Role.MEDIC;
            case "card.hi.crew", "card.hi.rival" -> f.apply("crew") != null; case "card.hi.family", "card.heat" -> c.roles.has(a.id, dark.role.Roles.Role.MAFIA); case "card.hi.tourist" -> Boolean.TRUE.equals(f.apply("tourist")); default -> true;
        };
    }
    /** Two people, you standin' there with a coffee, the whole bit start to finish. Every line gets its picture. CITY_ONLY=bits */
    static void bits() { bits(null); }
    /** Who's payin' who, for real: the rackets ask, a shop pays, and the corner knows by lunch. CITY_ONLY=gossip */
    static void gossip() {
        t.section("Talk: the corner knows who's payin'"); CityChecksEvents.bind(); var R = c.rackets; R.eager = true; Npc a = make(People.Kind.CIVILIAN), b = make(People.Kind.CIVILIAN); var got = new java.util.ArrayList<dark.role.Rackets.Racket>();
        try {
            for (int i = 0; i < 40 && got.size() < 2; i++) { t.frames(40); got.clear(); for (var r : R.rackets) if (r.live() && c.stores.get(r.place) != null) got.add(r); }
            if (!t.need("two shops got asked (" + got.size() + ")", got.size() >= 2)) return; R.eager = false; for (var r : R.rackets) r.state = dark.role.Rackets.State.ASKED;
            t.need("only asked, so nobody's payin' yet", c.banter.facts(a, b).apply("pays") == null); got.get(0).state = dark.role.Rackets.State.PAYING; got.get(1).state = dark.role.Rackets.State.REFUSED; var f = c.banter.facts(a, b);
            String shop = c.stores.get(got.get(0).place).name, no = c.stores.get(got.get(1).place).name; System.out.println("    (gossip) " + f.apply("pays") + " pays " + f.apply("pays.crew") + ", " + f.apply("refuses") + " told " + f.apply("refuses.crew") + " no");
            t.need("they know who pays (" + shop + ")", shop.equals(f.apply("pays"))); t.need("and who won't (" + no + ")", no.equals(f.apply("refuses"))); t.need("it ain't their own crew's", Boolean.FALSE.equals(f.apply("pays.ours")));
        } finally { R.eager = false; g.ai.discard(a); g.ai.discard(b); }
        var pay = Map.<String, Object>of("type", "founder", "pays", "The Corner Store", "pays.crew", "the Yakuza"); var ours = Map.<String, Object>of("pays", "The Corner Store", "pays.crew", "the Kinfolk", "pays.ours", true); var took = Map.<String, Object>of("turf", "warehouse", "turf.crew", "the Family", "turf.ours", true);
        bits(new Object[][]{{"pays", People.Kind.CIVILIAN, pay}, {"collect", People.Kind.KINFOLK, ours}, {"took", People.Kind.MAFIA, took}, {"refused", People.Kind.CIVILIAN, Map.of("type", "politics", "refuses", "The Corner Store", "refuses.crew", "Los Demonios")}});
    }
    private static void bits(Object[][] only) {
        t.section("Talk: folks doin' bits on the corner");
        CityChecksEvents.bind(); CityChecksEvents.hour(14); c.loadout.holsterHand(); CityChecksUi.dress(); float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 6, 6); px = spot[0]; pz = spot[1];
        g.teleport(g.player, px, DevCity.FLOOR, pz); t.frames(20); g.ui.console.core.set("ai_disabled", "1");
        try {
            Object[][] scenes = {{"crypto", People.Kind.CIVILIAN, Map.of("type", "crypto")}, {"wellness", People.Kind.CIVILIAN, Map.of("type", "wellness")}, {"shops", People.Kind.CIVILIAN, Map.of("type", "plain", "out", "bread", "out.at", "The Corner Store")}, {"kinfolk", People.Kind.KINFOLK, Map.of("type", "podcast")}, {"demonios", People.Kind.DEMONIOS, Map.of("type", "brand")}, {"yakuza", People.Kind.YAKUZA, Map.of("type", "foodie")}, {"family", People.Kind.MAFIA, Map.of()}, {"cops", People.Kind.POLICE, Map.of()}};
            for (var sc : only != null ? only : scenes) {
                Npc a = make((People.Kind) sc[1]), b = make((People.Kind) sc[1]); g.teleport(a, px + .9f, DevCity.FLOOR, pz - 1.5f); g.teleport(b, px + 2.2f, DevCity.FLOOR, pz - 1.9f); a.yaw = a.wantYaw = (float) -Math.PI * .72f; b.yaw = b.wantYaw = (float) Math.PI * .72f;   // open to the street, the way folks stand, so you see two faces and not one ear
                a.duty = b.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, px, pz, Float.NaN, false, g.time + 60, "waiting on the camera");   // they kept startin' without me, then I marked 'em down for not startin'
                g.controller.snapTo(0); t.frames(90); a.duty = b.duty = null; a.speech = b.speech = null; var f = c.banter.facts(a, b); ((Map<?, ?>) sc[2]).forEach((k, v) -> f.with((String) k, v)); int done = c.banter.finished, heard = c.banter.heard.size();
                t.reel.roll((String) sc[0]); boolean on = c.banter.start(a, b, "street", f); String last = ""; int pics = 0, both = 0;
                for (int i = 0; on && i < 60 * 24 && c.banter.finished == done; i++) { t.frames(1); String now = a.speech + "|" + b.speech; if (a.speech != null && b.speech != null && a.speechUntil > g.time && b.speechUntil > g.time) both++; if (!now.equals(last)) { last = now; t.frames(75); t.shot("bit-" + sc[0] + "-" + ++pics); } }
                t.frames(30); t.shot("bit-" + sc[0] + "-end"); t.frames(90); t.cut();
                System.out.println("    (talk) " + sc[0] + ": " + c.banter.heard.subList(Math.min(heard, c.banter.heard.size()), c.banter.heard.size()));
                t.need(sc[0] + ": they get through it", on && c.banter.finished > done); t.need(sc[0] + ": nobody talks over nobody (" + both + " frames)", both < 6);
                g.ai.discard(a); g.ai.discard(b); t.frames(5);
            }
        } finally { g.ui.console.core.set("ai_disabled", "0"); }
    }
    /** Two people talkin', then the street does somethin'. They better notice. CITY_ONLY=chatTurns */
    static void chatTurns() {
        t.section("Talk: the conversation changes with the street");
        CityChecksEvents.bind(); CityChecksEvents.hour(14); CityChecksUi.dress(); float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 6, 6); px = spot[0]; pz = spot[1]; g.teleport(g.player, px, DevCity.FLOOR, pz); g.controller.snapTo(0); g.ui.console.core.set("ai_disabled", "1");
        try {
            for (String what : List.of("wall", "rain", "body")) {
                boolean wall = what.equals("wall"); if (wall) wall(rpg.world.Blocks.PLANKS);   // same body, planks in the way. Ain't none of their business till the planks come down
                Npc a = make(People.Kind.CIVILIAN), b = make(People.Kind.CIVILIAN), x = make(People.Kind.CIVILIAN); g.teleport(a, px + .9f, DevCity.FLOOR, pz - 1.5f); g.teleport(b, px + 2.2f, DevCity.FLOOR, pz - 1.9f); g.teleport(x, px + 3, DevCity.FLOOR, pz - 6);
                a.yaw = a.wantYaw = (float) -Math.PI * .72f; b.yaw = b.wantYaw = (float) Math.PI * .72f; x.duty = a.duty = b.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, px, pz, Float.NaN, false, g.time + 90, "waiting on the camera"); t.frames(60); a.duty = b.duty = null; a.speech = b.speech = null;
                for (Npc o : g.npcs) if (o != a && o != b && o.loaded && o.speech != null && o.distTo(a) < 7) { System.out.println("    (talk) " + what + ": " + o.name + " is already talking right there: " + o.speech); o.speech = null; }
                boolean turned = false; int done = c.banter.finished, heard = c.banter.heard.size(); t.reel.roll("turn-" + what); if (c.banter.inChat(a)) System.out.println("    (talk) " + what + ": they got goin' on they own");
                boolean on = false; for (int i = 0; i < 40 && !on; i++) { on = c.banter.inChat(a) && c.banter.inChat(b) || c.banter.start(a, b, "street", c.banter.facts(a, b).with("type", "founder")); if (!on) { if (i % 10 == 0) for (Npc o : g.npcs) if (o != a && o != b && o.loaded && o.speech != null && o.distTo(a) < 7) System.out.println("    (talk) " + what + ": waiting on " + o.name + ", " + o.speech); t.frames(10); } } float rain = g.timeSystem.weather.rain;
                for (int i = 0; on && i < 60 * 22 && c.banter.inChat(a); i++) { turned |= c.banter.turned(a); if (i > 60) { if (what.equals("rain")) g.timeSystem.weather.rain = .8f; else x.alive = false; }
                    if (wall && i == 360) { t.need("wall: they're still talking, and nobody brought up a body they can't see", c.banter.inChat(a) && !turned); t.shot("turn-wall-up"); wall(0); }   // Hoodie: now take it away, and they better notice
                    t.frames(1); }
                t.frames(90); t.shot("turn-" + what); t.cut(); g.timeSystem.weather.rain = rain; System.out.println("    (talk) " + what + ": " + c.banter.heard.subList(Math.min(heard, c.banter.heard.size()), c.banter.heard.size()));
                if (!on) { var f = c.banter.facts(a, b).with("type", "founder"); System.out.println("    (talk) " + what + " never started: in a chat " + c.banter.inChat(a) + "/" + c.banter.inChat(b) + ", grave " + f.apply("grave") + ", has a line " + (c.banter.choose("street", a, f, false, 9) != null) + ", saying " + a.speech + " / " + b.speech); } t.need(what + ": they were talking", on); if (wall) wall(0); t.need(what + ": and they noticed", turned); g.ai.discard(a); g.ai.discard(b); g.ai.discard(x); t.frames(5);
            }
        } finally { wall(0); g.ui.console.core.set("ai_disabled", "0"); }
    }
    private static void wall(int block) { for (int x = -5; x <= 6; x++) for (int y = 0; y < 3; y++) g.setBlock((int) Math.floor(px) + x, DevCity.FLOOR + y, (int) Math.floor(pz) - 4, block); }
    /** Every crew, every word they got on the shakedown. racketA only ever logged the money. CITY_ONLY=racketLines */
    static void racketLines() {
        t.section("Talk: what the rackets really say"); Map<String, People.Kind> who = Map.of("mafia", People.Kind.MAFIA, "yakuza", People.Kind.YAKUZA, "demonios", People.Kind.DEMONIOS, "kinfolk", People.Kind.KINFOLK); int none = 0;
        CityChecksEvents.bind(); px = g.player.x; pz = g.player.z; g.ui.console.core.set("ai_disabled", "1");
        try {
            for (var k : who.entrySet()) {
                Npc n = make(k.getValue()), shop = CityChecks.npc("manager");
                for (String topic : dark.talk.LineBook.book().names()) if (topic.startsWith("racket")) for (int i = 0; i < 3; i++) {
                    boolean owner = topic.equals("racket.yes") || topic.equals("racket.no") || topic.equals("racket.short"); Npc by = owner ? shop : n;
                    String l = c.banter.line(topic, by, c.banter.facts(by, owner ? n : g.player).with("racket", k.getKey()).with("amount", "$65").with("shop", i == 0 ? "General Store" : "place").with("missed", i), false);
                    if (l == null) none++; else l = dark.ai.GangTalk.say(g, by, l); System.out.println("    (racket) " + k.getKey() + " " + topic.substring(7) + ": " + l);
                }
                g.ai.discard(n);
            }
        } finally { g.ui.console.core.set("ai_disabled", "0"); }
        t.need("nobody just stands there and stares (" + none + ")", none == 0);
    }
    /** Hoodie asked what's really wrong with the street, so I quit guessin' and count it: how far, whose face, how long you got to read it, what's on top. */
    private static final class Heard { final String who, says; final float far; int frames, faces, whole, over, others; Heard(String who, String says, float far) { this.who = who; this.says = says; this.far = far; } }
    private static final java.util.List<Heard> seen = new java.util.ArrayList<>(); private static final java.util.Map<Long, Heard> open = new java.util.HashMap<>();
    private static final float[] at = new float[3], by = new float[3];
    private static boolean face(Npc n) { float dx = g.controller.cx - n.x, dz = g.controller.cz - n.z; return t.gfx.project(n.x, n.y + n.height * .9f, n.z, at) && at[0] > 0 && at[1] > 0 && at[0] < t.win.width && at[1] < t.win.height && Math.abs(rpg.actor.Actor.wrap((float) Math.atan2(-dx, -dz) - n.yaw)) < 1.4f && g.vox.sight(g.controller.cx, g.controller.cy, g.controller.cz, n.x, n.y + n.height * .9f, n.z); }
    private static void watch(Npc[] two) {
        if (two == null) return; boolean both = face(two[0]) && face(two[1]);
        for (Npc n : two) {
            if (n.speech == null || n.speechUntil <= g.time) { open.remove(n.id); continue; }
            Heard h = open.get(n.id); if (h == null || !h.says.equals(n.speech)) { h = new Heard(n.name, n.speech, n.distTo(g.player)); open.put(n.id, h); seen.add(h); }
            h.frames++; if (both) h.faces++; if (n.speechTrack != null && n.speechTrack.raw.equals(n.speech) && n.speechTrack.index(g.time) >= n.speechTrack.beats.size()) h.whole++;
            boolean on = t.gfx.project(n.x, n.y + n.height + .35f, n.z, at); int others = 0; boolean covered = false;
            for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && o.speech != null && o.speechUntil > g.time && o.distTo(g.player) <= 18) { others++; if (on && t.gfx.project(o.x, o.y + o.height + .35f, o.z, by) && Math.abs(at[0] - by[0]) < 170 && Math.abs(at[1] - by[1]) < 40) covered = true; }
            if (covered) h.over++; if (others > 0) h.others++;
        }
    }
    private static void tally() {
        System.out.println("    (seen) far, both faces, up, readable whole, covered, somebody else talking");
        for (Heard h : seen) System.out.printf(java.util.Locale.ROOT, "    (seen) %4.1f m %3d%% %4.1f s %4.1f s %3d%% %3d%%  %s: %s%n", h.far, 100 * h.faces / h.frames, h.frames / 60f, h.whole / 60f, 100 * h.over / h.frames, 100 * h.others / h.frames, h.who, h.says);
        var punches = c.banter.light.punches; int good = 0, all = 0; for (Heard h : seen) if (punches.contains(h.says)) { all++; if (h.faces >= h.frames * .8 && h.over == 0) good++; }
        System.out.println("    (seen) punchlines " + all + ", both faces and nothing on top " + good + ", given the street " + c.banter.light.shown + ", walked out on " + c.banter.light.left + ", moved out the way " + c.banter.light.moved);
        landed = good; punches.clear(); c.banter.light.shown = c.banter.light.left = c.banter.light.moved = 0;
    }
    private static int landed;
    private static int[] way; private static int step; private static float wayX, wayZ; private static double wayAt; private static int bumps; private static String bump = "";
    /**
     * Where to put his next foot, or null: wait a second. First cut walked him into a lamp post and I filmed him kissin' it for a minute, and the boss saw it before me.
     * Every bit of line he walks gets checked as wide as he is. He bumps anything, the run's a fail.
     */
    private static float[] ahead(float x, float z) {
        var p = g.player; if (way == null || Math.hypot(x - wayX, z - wayZ) > 1 || g.time - wayAt > 2) { wayX = x; wayZ = z; wayAt = g.time; step = 0; way = g.vox.navigation.route(p.x, p.y, p.z, x, g.vox.standY(x, p.y, z), z, d -> false, false, p.id, null, g.time, true); }
        if (way == null) return null; while (step < way.length && Math.hypot(rpg.ai.RuntimeNavigation.x(way[step]) + .5 - p.x, rpg.ai.RuntimeNavigation.z(way[step]) + .5 - p.z) < .5) step++;
        for (int i = Math.min(way.length - 1, step + 5); i >= step; i--) { float tx = rpg.ai.RuntimeNavigation.x(way[i]) + .5f, tz = rpg.ai.RuntimeNavigation.z(way[i]) + .5f; if (CityChecks.inTheWay(p.x, p.z, tx, tz, .35f, List.of()) == null) return new float[]{tx, tz}; }
        // somebody's in the road. Go round 'em, whichever side's open
        float tx = step < way.length ? rpg.ai.RuntimeNavigation.x(way[step]) + .5f : x, tz = step < way.length ? rpg.ai.RuntimeNavigation.z(way[step]) + .5f : z; double a = Math.atan2(tz - p.z, tx - p.x);
        for (float o : new float[]{.5f, -.5f, .9f, -.9f, 1.4f, -1.4f}) { float sx = p.x + 1.5f * (float) Math.cos(a + o), sz = p.z + 1.5f * (float) Math.sin(a + o); if (CityChecks.inTheWay(p.x, p.z, sx, sz, .35f, List.of()) == null) return new float[]{sx, sz}; } return null;
    }
    /** A shoulder in somebody's chest. Simon's watchdog's got the lamp posts. */
    private static void bumped() { var p = g.player; for (Npc n : g.npcs) if (n.loaded && n.alive && Math.abs(n.y - p.y) < 1.5 && Math.hypot(n.x - p.x, n.z - p.z) < .5) { if (!bump.equals(n.name)) { bumps++; System.out.printf("    (walk) bumped %s at %.1f, %.1f%n", n.name, p.x, p.z); } bump = n.name; return; } }
    private static final java.util.Set<Long> been = new java.util.HashSet<>(); private static float standX, standZ;
    /** Hoodie said aim it. Two people already stood together, and the spot you'd hear 'em from: four meters off, both faces, clear all the way in. Nobody gets moved, I just pick where I walk. */
    private static double aimAt;   // nobody to walk up on, and it planned a route to every pair in town, every frame. That's two walks dead, both mine
    private static Npc[] aim() {
        if (g.time < aimAt) return null; aimAt = g.time + 1; Npc[] best = null; double low = 1e9; var p = g.player; var busy = c.banter.talking(); if (busy != null && out(busy[0]) && busy[0].distTo(p) < 20 && beside(busy[0], busy[1])) return busy;
        for (Npc a : g.npcs) { if (!a.loaded || been.contains(a.id) || a.distTo(p) > 60 || Math.abs(a.y - p.y) > 1 || !out(a) || !c.banter.atEase(a) || !c.banter.rested(a) || Math.hypot(a.vx, a.vz) > .35) continue;
            for (Npc b : g.npcs) { if (b.id <= a.id || !b.loaded || been.contains(b.id) || a.distTo(b) > 4 || !out(b) || a.watch() != b.watch() || !c.banter.atEase(b) || !c.banter.rested(b) || Math.hypot(b.vx, b.vz) > .35) continue;
                double d = Math.hypot((a.x + b.x) / 2 - p.x, (a.z + b.z) / 2 - p.z); if (d < 9 || d >= low || !beside(a, b)) continue; low = d; best = new Npc[]{a, b};
            }
        }
        if (best != null) beside(best[0], best[1]); return best;
    }
    private static boolean out(Npc n) { return g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY() + 1), (int) Math.floor(n.z)) > .5f; }
    /** Four meters off to the side of the two of 'em, whichever side's open and closer. */
    private static boolean beside(Npc a, Npc b) {   // asked every frame it planned two whole routes every frame, and a 75 s walk ran out of time at 26
        if (askA == a.id && askB == b.id && Math.abs(g.time - askedAt) < 1) return askedYes; askA = a.id; askB = b.id; askedAt = g.time; return askedYes = besides(a, b);
    }
    private static long askA, askB; private static double askedAt; private static boolean askedYes;
    private static boolean besides(Npc a, Npc b) {
        var p = g.player; float mx = (a.x + b.x) / 2, mz = (a.z + b.z) / 2, dx = b.x - a.x, dz = b.z - a.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)); int near = (p.x - mx) * -dz + (p.z - mz) * dx >= 0 ? 1 : -1; float look = 0; for (Npc n : List.of(a, b)) look += -(float) Math.sin(n.yaw) * -dz - (float) Math.cos(n.yaw) * dx; if (Math.abs(look) > .8f * l) near = look > 0 ? 1 : -1;   // the side they faces is on, not the closest one
        for (int k = near, n = 0; n < 2; n++, k = -k) { float x = mx - dz / l * 4 * k, z = mz + dx / l * 4 * k, y = g.vox.standY(x, p.y, z); if (Float.isNaN(y) || Math.abs(y - p.y) > 1 || CityChecks.inTheWay(x, z, mx + (x - mx) * .3f, mz + (z - mz) * .3f, .35f, List.of(a, b)) != null || g.vox.navigation.route(p.x, p.y, p.z, x, y, z, q -> false, false, p.id, null, g.time, true) == null) continue; standX = x; standZ = z; return true; } return false;
    }
    /** The book's done with a bit the second the punchline starts. Me, I was countin' that as zero seconds and walkin' off in the middle of the joke. */
    private static Npc[] heard() { var two = c.banter.talking(); if (two != null) return lastTwo = two; if (lastTwo != null) for (Npc n : lastTwo) if (n.speech != null && n.speechUntil > g.time) return lastTwo; return lastTwo = null; }
    private static Npc[] lastTwo;
    /** Hoodie: who's outside right now, doin' what, how far. Read it before you spend a film on it. Least four people or we ain't rollin'. */
    private static boolean plan() {
        int near = 0, all = 0; for (Npc n : g.npcs) if (n.loaded && n.alive && out(n)) { all++; double d = n.distTo(g.player); if (d < 45) { near++; int by = 0; for (Npc o : g.npcs) if (o != n && o.loaded && o.alive && out(o) && o.distTo(n) < 4) by++; System.out.printf(java.util.Locale.ROOT, "    (plan) %-18s %4.0f m, %d next to 'em, %s%n", n.name, d, by, n.routine.doing); } }
        System.out.println("    (plan) " + near + " outside within 45 m, " + all + " in town"); return t.need("there's people out here to listen to (" + near + ")", near >= 4);
    }
    /** Nobody's together yet: go where the people are. Whoever's outside with the most folks round 'em, and not right here. */
    private static boolean mingle() { askA = 0;
        var p = g.player; Npc best = null; double top = 0; for (Npc a : g.npcs) { double d = a.distTo(p); if (!a.loaded || !a.alive || d < 7 || d > 45 || Math.abs(a.y - p.y) > 1 || !out(a)) continue; int n = 0; for (Npc b : g.npcs) if (b.loaded && b.alive && b != a && b.distTo(a) < 8) n++; double w = n + 1 - d / 15; if (w > top || best == null) { top = w; best = a; } } if (best == null) return false;
        float x = best.x + (p.x - best.x) / best.distTo(p) * 3, z = best.z + (p.z - best.z) / best.distTo(p) * 3, y = g.vox.standY(x, p.y, z); if (Float.isNaN(y) || g.vox.navigation.route(p.x, p.y, p.z, x, y, z, q -> false, false, p.id, null, g.time, true) == null) return false; standX = x; standZ = z; return true;
    }
    /** Who's even out here to talk. Nobody near nobody, that's a street problem, not a talkin' problem. */
    private static void crowd() {
        int near = 0, easy = 0, still = 0, pairs = 0, worth = 0; var l = new java.util.ArrayList<Npc>(); for (Npc n : g.npcs) if (n.loaded && n.alive && n.distTo(g.player) <= 20) { near++; if (c.banter.atEase(n)) { easy++; l.add(n); if (Math.hypot(n.vx, n.vz) < .35) still++; } }
        for (Npc a : l) for (Npc b : l) if (a.id < b.id && a.distTo(b) <= 4.5 && Math.hypot(a.vx, a.vz) < .35 && Math.hypot(b.vx, b.vz) < .35) { pairs++; if (c.banter.light.worth(a, b) > 0) worth++; }
        System.out.printf("    (near) %.0f s: %d people within 20 m, %d free, %d of 'em stood still, %d pairs, %d worth it%s%n", g.time, near, easy, still, pairs, worth, c.banter.talking() == null ? "" : ", somebody's talking");
    }
    /** Hoodie's real bar: nobody placed, nobody told. You walk round the block a minute, look at whoever catches your eye, stop to hear it. CITY_ONLY=streetWalk */
    static void streetWalk() {
        t.section("Talk: a walk round the block"); CityChecksEvents.bind(); CityChecksEvents.jump(12.5); c.loadout.holsterHand(); CityChecksUi.dress(); dark.talk.Spotlight.off = "off".equals(System.getenv("SPOTLIGHT"));
        try {
            var plaza = DevCity.place("plaza").point("gather"); float[] q0 = CityChecks005.clearSpot(plaza[0], plaza[2], 1, 1); way = null; bumps = 0; bump = ""; been.clear(); double told = 0, till = -1; t.at(q0[0], g.vox.standY(q0[0], g.player.y, q0[1]), q0[1], 0); t.frames(240); c.banter.light.punches.clear(); seen.clear(); open.clear();
            Npc[] pair = null; lastTwo = null; askA = 0; aimAt = 0; double enough = -1; if (!plan()) return;
            t.reel.roll(dark.talk.Spotlight.off ? "walk-before" : "walk-after"); float look = g.player.yaw; int stood = 0, met = 0; double again = 0; boolean roam = false; double went = 0; float lx = g.player.x, lz = g.player.z;
            for (int i = 0; i < 60 * 75; i++) {
                var two = heard(); boolean hear = two != null && Math.hypot((two[0].x + two[1].x) / 2 - g.player.x, (two[0].z + two[1].z) / 2 - g.player.z) < 7.5;
                boolean there = pair != null && Math.hypot(standX - g.player.x, standZ - g.player.z) < .7, gone = pair != null && (!pair[0].loaded || !pair[1].loaded || pair[0].distTo(pair[1]) > 5); if (there && till < 0) { till = g.time + 14; met++; }
                // heard 'em out, or they ain't talkin': next two
                boolean mine = hear && pair != null && (pair[0] == two[0] || pair[0] == two[1]) && !gone, stay = hear && !mine && !beside(two[0], two[1]);
                if (hear) { if (!mine && !stay) { pair = two; till = -1; way = null; there = false; roam = false; } }
                else if (pair == null || gone || there && g.time > till || there && !hear && two == null && !c.banter.rested(pair[0])) { if (pair != null) { been.add(pair[0].id); been.add(pair[1].id); } pair = aim(); till = -1; way = null; there = false; }
                // somebody started up while I was headed someplace else, or there's nobody to head for
                if (two != null && pair != two && (pair == null || pair[0] != two[0] && pair[1] != two[0]) && out(two[0]) && two[0].distTo(g.player) < 20 && beside(two[0], two[1])) { pair = two; till = -1; way = null; there = false; roam = false; }
                if (pair == null && !hear && g.time > again) { again = g.time + 1.5; pair = aim(); roam = pair == null && (roam && Math.hypot(standX - g.player.x, standZ - g.player.z) > 1.5 || mingle()); way = null; } if (pair != null) roam = false;
                Npc[] at = hear ? two : pair; float mx = at == null ? g.player.x - (float) Math.sin(look) : (at[0].x + at[1].x) / 2, mz = at == null ? g.player.z - (float) Math.cos(look) : (at[0].z + at[1].z) / 2;
                boolean stop = pair == null && (!roam || Math.hypot(standX - g.player.x, standZ - g.player.z) < .7) || there || stay; float[] go = stop ? null : ahead(standX, standZ), to = go == null ? new float[]{mx, mz} : go; look += rpg.actor.Actor.wrap((float) Math.atan2(g.player.x - to[0], g.player.z - to[1]) - look) * (go == null ? .07f : .16f); g.controller.snapTo(look);
                boolean walks = go != null && Math.abs(rpg.actor.Actor.wrap((float) Math.atan2(g.player.x - to[0], g.player.z - to[1]) - look)) < .5f; g.controller.in.forward = walks ? 1 : 0; if (walks) bumped(); if (stop) stood++; went += Math.hypot(g.player.x - lx, g.player.z - lz); lx = g.player.x; lz = g.player.z;
                if (g.time > told) { told = g.time + 5; crowd(); } t.frames(1); watch(two);
                // one whole joke and five seconds of they faces after, that's the film
                if (enough < 0) { for (Heard h : seen) if (c.banter.light.punches.contains(h.says) && h.whole > 0 && h.faces >= h.frames * .8 && h.over == 0 && !open.containsValue(h)) enough = g.time + 5; } else if (g.time > enough) break;
            }
            System.out.println("    (seen) walked up on " + met + " pairs");
            g.controller.in.forward = 0; t.cut(); System.out.println("    (seen) stood and listened " + stood / 60 + " s"); System.out.printf("    (seen) walked %.0f m%n", went); tally(); seen.clear(); open.clear(); t.need(String.format("he really walked, %.0f m", went), went > 15); t.need(bumps == 0 ? "and never touched a thing" : bumps + " people bumped, the last: " + bump, bumps == 0);
            if (!dark.talk.Spotlight.off) t.need("a whole joke you could really catch (" + landed + ")", landed >= 1);
        } finally { g.controller.in.forward = 0; dark.talk.Spotlight.off = false; }
    }
    /** Hoodie's bar: some stranger watches one minute of street and laughs twice. Nobody's told what to say here, they just live. CITY_ONLY=streetMinute */
    static void streetMinute() {
        t.section("Talk: one minute on the corner");
        CityChecksEvents.bind(); CityChecksEvents.hour(12.5f); c.loadout.holsterHand(); CityChecksUi.dress(); float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 6, 6); px = spot[0]; pz = spot[1]; g.teleport(g.player, px, DevCity.FLOOR, pz); g.controller.snapTo(0);
        int done = c.banter.finished, cut = c.banter.cut; var all = new java.util.ArrayList<String>(); String last = "";
        float ox = px, oz = pz;   // I made all six in one spot and moved 'em, so that spot was home and they all walked back to it. That was the crowd on film, not the AI
        for (int i = 0; i < 6; i++) { px = ox + (i % 2 == 0 ? .8f : 2.2f) + (i / 2 - 1) * 4.2f; pz = oz - 1 - (i / 2 % 2) * 2.2f; make(People.Kind.CIVILIAN); }
        px = ox; pz = oz;
        t.frames(20); t.reel.roll("minute");
        float look = 0; for (int i = 0; i < 3600; i++) { var two = c.banter.talking(); if (two != null) { float want = (float) Math.atan2(px - (two[0].x + two[1].x) / 2, pz - (two[0].z + two[1].z) / 2) + .3f; look += rpg.actor.Actor.wrap(want - look) * .06f; g.controller.snapTo(look); } t.frames(1); watch(two); var h = c.banter.heard; if (!h.isEmpty() && !h.get(h.size() - 1).equals(last)) all.add(last = h.get(h.size() - 1)); if (i % 600 == 300) t.shot("minute-" + i / 600); }
        t.cut(); for (String l : all) System.out.println("    (talk) " + l); tally(); seen.clear(); open.clear();
        t.need("somebody finished a conversation (" + (c.banter.finished - done) + " finished, " + (c.banter.cut - cut) + " cut)", c.banter.finished > done + 1);
        t.need("nobody said the same thing twice", new java.util.HashSet<>(all).size() == all.size());
    }
    /** Argue with Kip like a person would, off the buttons. Chris checks his own numbers, I'm checkin' what you see. CITY_ONLY=hagglePanel */
    static void hagglePanel() {
        t.section("Haggling: the panel"); var m = c.market; var kip = CityChecksV12.kip(); var was = c.money.payWith; var moods = new java.util.TreeSet<String>(); var empty = new java.util.ArrayList<String>();
        try {
            c.money.payWith = dark.econ.Money.Route.POCKET; kip.discovered = true; CityChecksUi.dress(); CityChecksV12.atDealer(kip); CityChecks.drain(dark.econ.Money.pocket(c.me)); CityChecks.fixture(dark.econ.Money.pocket(c.me), 4000); g.controller.snapTo(0);
            t.reel.roll("haggle"); c.services.trade(kip); if (!t.need("Business opens the panel", g.ui.open() != null && g.ui.open().haggle != null)) return; var board = g.ui.open().haggle; look("haggle-0-list"); t.need("the list opens and you can see it (" + board.drawn + " frames)", g.ui.open() != null && g.ui.open().haggle == board && board.drawn > 10);
            for (int deal = 0; deal < 5; deal++) {
                if (deal > 0) { g.ui.closeDialog(); g.advanceTime(61, "they need an hour"); CityChecksV12.atDealer(kip); }
                String id = kip.catalog.get(deal % kip.catalog.size()); if (!board.open(id, 3, true)) { System.out.println("    (haggle) " + id + ": " + m.refusal(kip, id, true)); continue; }
                var h = board.deal(); if (deal == 0) { look("haggle-1-open"); press("Offer"); look("haggle-2-offer"); press("Back"); }
                // in high, in low, then somewhere a grown man would start
                if (deal == 4) { long mine = c.money.pocketOf(c.me); int stuff = m.carried(id); press("Offer"); g.ui.choose(1); t.frames(40); press("Walk away"); t.frames(40); look("haggle-walked"); t.need("walked off: same money, same pockets", c.money.pocketOf(c.me) == mine && m.carried(id) == stuff); g.ui.closeDialog(); continue; }
                for (int round = 0; round < 7 && !h.view().over(); round++) {
                    press("Offer"); int n = g.ui.open().choices.size() - 1; g.ui.choose(Math.min(n - 1, round == 0 ? new int[]{n - 1, 2, 4, 0, 1}[deal] : Math.max(0, 3 - round))); t.frames(50); var v = h.view(); if (v.band() != null && moods.add(dark.ui.HaggleBoard.mood(v.band()))) look("haggle-mood-" + dark.ui.HaggleBoard.mood(v.band()).toLowerCase());
                    var r = h.rounds().getLast(); String says = board.lines().getLast(); System.out.println("    (haggle) " + r.arg() + "% " + r.reaction() + " " + r.band() + ": " + says); if (says.isEmpty()) empty.add(r.reaction() + "/" + r.band());
                    if (deal == 0 && round == 0 && !v.over()) { var before = List.copyOf(board.lines()); g.ui.closeDialog(); t.frames(20); var again = new dark.ui.HaggleBoard(g, c, kip, g.ui::dialog); t.need("close it, open it, same deal and same words", again.open(id, 3, true) && again.deal() == h && again.lines().equals(before)); board = again; look("haggle-3-back"); t.need("it's back on the screen too (" + board.drawn + " frames)", board.drawn > 10); }
                }
                var v = h.view(); long had = c.money.pocketOf(c.me); if (!v.over()) { press("Accept"); v = h.view(); } look("haggle-end-" + deal);
                if (v.agreed() > 0) { press("Pay"); for (int i = 0; i < 300 && c.money.pocketOf(c.me) == had; i++) t.frames(1); t.need("paid what they shook on: $" + v.agreed(), c.money.pocketOf(c.me) == had - v.agreed()); t.need("and it's shut", g.ui.open() == null); if (deal == 0) { look("haggle-handoff"); } } else t.need("they walked, so all you can do is leave", g.ui.open() != null && g.ui.open().choices.size() == 1);
            }
            t.cut(); t.need("every answer's got words " + empty, empty.isEmpty()); System.out.println("    (haggle) moods seen: " + moods); t.need("saw more than one mood " + moods, moods.size() > 1);
        } finally { c.money.payWith = was; g.ui.closeDialog(); }
    }
    private static void press(String label) { var d = g.ui.open(); if (d == null) { t.need("nothing open to press " + label, false); return; } for (int i = 0; i < d.choices.size(); i++) if (d.choices.get(i).label().equals(label)) { g.ui.choose(i); return; } t.need("no button says " + label, false); }
    private static void look(String shot) { t.frames(25); t.shot(shot); }
    /** The way you'd do it: walk up, say hi, talk, say somethin' nice. CITY_ONLY=talkCard */
    static void talkCard() {
        t.section("Talk: the card says who, they just talk");
        CityChecksEvents.bind(); CityChecksEvents.hour(14); c.loadout.holsterHand();
        try {
            for (String who : new String[]{"omar", "kinfolkYg2", "officer"}) {
                Npc n = CityChecks.npc(who); var s = c.klasp.social; s.history.remove(n.id); CityChecksPrompts.stage(n, 2.1f);
                c.klasp.aimHeld = true; t.frames(16);
                if (who.equals("omar")) t.reel.roll("talk");
                c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); t.frames(100); c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); t.frames(90);
                t.need(who + ": talking", s.talkingTo() == n); tidy(who + "-1-hello");
                pick(n, "Chat"); t.frames(80); tidy(who + "-2-chat"); float off = Math.abs(rpg.actor.Actor.wrap(n.yaw - (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z)))); t.need(who + ": looks at who they're talkin' to (" + (int) Math.toDegrees(off) + " degrees off)", off < .6f); t.need(who + ": the answer's still up a second later (" + n.speech + ")", n.speech != null && !SHEET.matcher(n.speech).find());
                t.frames(140); float had = c.relations.of(n.id, c.me); if (who.equals("omar")) t.reel.mark("the compliment");
                pick(n, "Compliment"); t.frames(75); tidy(who + "-3-compliment");
                t.need(who + ": takes the compliment (" + n.speech + ", " + s.last + ")", n.speech != null && s.last.contains("pleased") && c.relations.of(n.id, c.me) > had);
                c.klasp.aimHeld = false; t.frames(30); tidy(who + "-4-let-go"); t.need(who + ": let go of aim and you're still talking", s.talkingTo() == n);
                pick(n, "Goodbye"); t.frames(75); tidy(who + "-5-bye"); t.need(who + ": bye means bye", s.talkingTo() == null);
                if (who.equals("omar")) t.cut();
                away(n);
            }
            Npc boss = CityChecks.npc("manager"); String id = null; for (var o : c.roles.offers.values()) if (dark.ai.Residents.IDS.getOrDefault(o.giver(), -1L) == boss.id) id = o.id();
            if (id != null) { stage(id, dark.role.Roles.Stage.OFFERED); CityChecksPrompts.stage(boss, 2.1f); g.ui.dialog(g.dialogue.talk(boss)); t.frames(20); pick(boss, "Hear offer"); t.frames(80); tidy("offer"); c.klasp.social.hangUp(); stage(id, null); }
        } finally { c.klasp.aimHeld = false; g.ui.closeAll(); g.ui.closeDialog(); g.ui.console.core.set("ai_disabled", "0"); }
    }
    private static void pick(Npc n, String label) {
        var d = c.klasp.social.conversation(); int k = -1; if (d != null) for (int i = 0; i < d.choices.size(); i++) if (d.choices.get(i).label().equals(label)) k = i;
        t.need("there's a " + label, k >= 0); if (k >= 0) c.klasp.social.choose(k);
    }
    private static void tidy(String name) { var bad = CityChecksPrompts.faults(t.win.width, t.win.height); t.shot("talk-" + name); t.need(name + ": nothing on top of anything" + (bad.isEmpty() ? "" : " " + bad), bad.isEmpty()); }

    /** A ponytail's gotta hang off somebody's head. Side, back, and under a cap. CITY_ONLY=ponytail */
    static void ponytail() {
        t.section("Hair: the ponytail's attached");
        CityChecksEvents.bind(); CityChecksEvents.hour(12); g.ui.console.core.set("ai_disabled", "1"); Npc n = CityChecks.npc("kinfolkYg2"); int hair = n.look.hair, tint = n.look.hairColor, hat = n.look.hat;
        try {
            CityChecksPrompts.stage(n, 4f); n.look.hair = 14; n.look.hairColor = 7;
            // over each shoulder, far as a neck goes
            for (int side = -1; side <= 1; side += 2) {
                n.glanceX = n.x - 5 * (float) Math.sin(n.yaw + side * 1.35f); n.glanceZ = n.z - 5 * (float) Math.cos(n.yaw + side * 1.35f); n.glanceAt = g.time - 2; n.glanceFor = 8; t.frames(60);
                for (int k = 0; k < 2; k++) { float a = n.yaw + (float) Math.PI + (k == 0 ? 0 : side * 1.1f); g.reviewCam = new float[]{n.x - (float) Math.sin(a) * 1.5f, n.y + 1.9f, n.z - (float) Math.cos(a) * 1.5f, n.x, n.y + 1.45f, n.z}; for (int i = 0; i < 12; i++) t.draw(); t.shot("tail-turned-" + (side < 0 ? "one-" : "other-") + (k == 0 ? "back" : "side")); }
            }
            n.glanceFor = 0; t.frames(30);
            for (int cap = 0; cap < 2; cap++) {
                n.look.hat = cap; for (int k = 0; k < 4; k++) {
                    float a = n.yaw + new float[]{(float) Math.PI, (float) Math.PI / 2, 2.4f, 0}[k];
                    g.reviewCam = new float[]{n.x - (float) Math.sin(a) * -1.5f, n.y + 1.9f, n.z - (float) Math.cos(a) * -1.5f, n.x, n.y + 1.5f, n.z}; for (int i = 0; i < 12; i++) t.draw(); t.shot("tail-" + (cap == 0 ? "bare-" : "cap-") + new String[]{"a", "b", "c", "d"}[k]);
                }
            }
        } finally { g.reviewCam = null; n.look.hair = hair; n.look.hairColor = tint; n.look.hat = hat; g.ui.console.core.set("ai_disabled", "0"); }
    }

    /** Hoodie's one call: me, him, nobody, cut off, close up. The street right behind 'em gets no say in it. */
    static void sceneTalk() {
        t.section("Talking in a scene"); CityChecksEvents.bind(); CityChecksEvents.hour(12); g.ui.console.core.set("ai_disabled", "1"); Npc n = CityChecks.npc("kinfolkYg2"); var s = c.banter.scene; var p = g.player;
        try {
            CityChecksUi.dress(); CityChecksPrompts.stage(n, 1.8f); n.inHand = null; n.staged = true; String full = CityChecks.inTheWay(p.x, p.z, n.x, n.z, .35f, List.of(n)); t.need(full == null ? "room for the two of them" : full, full == null); t.frames(20); float mx = (p.x + n.x) / 2, mz = (p.z + n.z) / 2, dx = n.x - p.x, dz = n.z - p.z, l = (float) Math.hypot(dx, dz), sx = -dz / l, sz = dx / l;
            g.reviewCam = new float[]{mx + sx * 3.6f, p.y + 1.7f, mz + sz * 3.6f, mx, p.y + 1.25f, mz}; t.reel.roll("scene-talk", astratto.exstress.Recorder.FAST); t.frames(20);
            s.say(n, p, "You standin' in my spot. I pay rent on that spot.", 3); t.frames(60); t.need("he's talking and I'm not", s.talking(n) && !s.talking(p)); t.need("I look at him, he looks at me", g.time - p.glanceAt < 2 && g.time - n.glanceAt < 2 && Math.hypot(p.glanceX - n.x, p.glanceZ - n.z) < .3);
            g.ai.reply(n, "Street line. Nobody asked."); t.need("nothing off the street goes over it", n.speech.startsWith("You standin'")); t.need("nobody shrinks him", !c.banter.light.dim(n) && !c.banter.light.muted(n)); t.shot("scene-npc");
            t.frames(60 * 2 + 20); t.need("three seconds is three seconds", !s.talking(n) && n.speech == null);
            s.say(p, n, "It's a sidewalk.", 0); s.gesture(p, Npc.Reply.SHRUG); t.frames(50); t.need("the player's got the words", s.talking(p) && "It's a sidewalk.".equals(p.speech)); t.shot("scene-player"); for (int i = 0; i < 400 && s.talking(p); i++) t.frames(1); t.need("and gets done on his own", !s.talking(p));
            s.say(n, p, "It's a sidewalk with a security deposit, first month, last month and", 6); t.frames(90); s.cut(n); t.need("cut off: " + n.speech, !s.talking(n) && n.speech != null && n.speech.endsWith("-")); s.say(p, n, "No.", 1.6); t.frames(40); t.shot("scene-cut"); t.need("his is gone", n.speech == null); t.frames(80);
            s.say(p, null, "I gotta move out this neighborhood.", 2.5); t.frames(60); t.shot("scene-nobody"); t.need("talking to nobody", s.talking(p)); t.frames(110);
            // up close, no sky over his head: under the chin, off the face
            g.reviewCam = new float[]{n.x - dx / l * .95f, n.y + 1.42f, n.z - dz / l * .95f, n.x, n.y + 1.38f, n.z}; s.say(n, p, "Neighborhood's waitin' list is two years.", 3); t.frames(70); t.shot("scene-close"); t.frames(130); t.need("nobody's left talking", !s.talking());
        } finally { t.cut(); s.cut(); n.staged = false; g.reviewCam = null; g.ui.console.core.set("ai_disabled", "0"); }
    }
    // ------------------------------------------------------------------ what was in and never got looked at
    /** What it oughta be, what it is. Hoodie wants the two numbers next to each other so nobody's gotta take my word. */
    private static void same(String what, Object want, Object got) { t.need(what + ": should be " + want + ", is " + got, String.valueOf(want).equals(String.valueOf(got))); }
    private static rpg.item.ItemDef def(String id) { return rpg.item.Items.find(id); }
    private static void size(String id, int a, int b) { var d = def(id); same(d.name + " in the grid", Math.min(a, b) + "x" + Math.max(a, b), Math.min(d.gw, d.gh) + "x" + Math.max(d.gw, d.gh)); }
    /** Grid, holster, shells, HUD, contrast, safehouse, rent. The pile I kept callin' done. CITY_ONLY=proof */
    static void proof() {
        t.section("In the game, now prove it"); var p = g.player; var v = g.ui.settings.values; CityChecksEvents.hour(12);
        float[] at = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6); g.teleport(p, at[0], DevCity.FLOOR, at[1]); t.frames(30);
        size("pistol", 2, 2); size("pump_shotgun", 2, 5); size("knife", 1, 3); size("bat", 1, 3); size("grenade", 1, 2); size("basic_backpack", 3, 3);
        same("rounds to a cell", 60, dark.item.CityItems.SHOTGUN_SHELLS.maxStack);
        // pockets packed solid, and he still picks up a rifle
        c.loadout.holsterHand(); t.frames(4); var junk = new java.util.ArrayList<rpg.item.ItemStack>(); var soda = def("glass_bottle");
        for (int i = 0; i < 200; i++) { var x = new rpg.item.ItemStack(soda, 1); if (!p.store(x)) break; g.state.mint(soda, 1); junk.add(x); }
        int guns = c.loadout.carried().size(); var pump = new rpg.item.ItemStack(def("pump_shotgun"), 1); g.grant(p, pump); t.frames(4); int loose = 0; for (var grid : p.grids()) for (int i = 0; i < grid.size(); i++) if (grid.get(i) != null && dark.item.CityItems.firearm(grid.get(i).def)) loose++;
        same("guns in the holster after pickin' one up with full pockets", guns + 1, c.loadout.carried().size()); same("guns loose in the pack", 0, loose);
        int full = p.count(soda); if (full > 0) { p.takeItems(soda, full); g.state.burn(soda, full); }
        // three shells on him, three go in. Player first, then somebody who ain't
        var shells = dark.item.CityItems.SHOTGUN_SHELLS; int had = p.count(shells); if (had > 0) { p.takeItems(shells, had); g.state.burn(shells, had); }
        var mine = c.loadout.carried().stream().filter(x -> x.def.id.equals("pump_shotgun")).findFirst().orElse(null);
        if (t.need("he's got the shotgun", mine != null)) {
            long serial = mine.origin; mine.charges = 0; c.loadout.draw(mine); t.frames(40); g.give(p, shells, 3); mine = c.loadout.drawn(); same("the one in his hands", "pump_shotgun", mine == null ? "nothin'" : mine.def.id);
            if (mine != null) { c.firearms.reloadRequest(p); t.frames(500); mine = c.loadout.drawn(); same("shells in the gun, three in his pocket", 3, mine == null ? -1 : mine.charges); same("shells left on him", 0, p.count(shells)); }
        }
        c.loadout.holsterHand(); t.frames(4); int n0 = g.npcs.size(); g.ui.console.run("spawn soldier", false); Npc s = g.npcs.size() > n0 ? g.npcs.getLast() : null;
        if (t.need("somebody else with a shotgun", s != null)) {
            g.ui.console.core.set("ai_disabled", "1"); var gun = new rpg.item.ItemStack(def("pump_shotgun"), 1); g.state.mint(gun.def, 1); gun.charges = 1; s.eq.set(rpg.item.ItemDef.Slot.MAIN, gun);
            int his = s.count(shells); if (his > 0) { s.takeItems(shells, his); g.state.burn(shells, his); } s.store(new rpg.item.ItemStack(shells, 4)); g.state.mint(shells, 4);
            g.teleport(s, at[0], DevCity.FLOOR, at[1] + 4); s.yaw = s.wantYaw = 0; p.yaw = 0; t.frames(4); boolean shot = fire(s, gun); t.frames(500);
            t.need("he pulled the trigger", shot); same("shells in his gun, four in his pocket, one shot", 4, gun.charges); same("shells left on him", 0, s.count(shells)); g.ui.console.core.set("ai_disabled", "0");
        }
        // the HUD you asked to keep, half a minute of nothin' happenin'
        boolean hud = v.hudAlways, hi = v.highContrast;
        try {
            v.hudAlways = false; t.frames(900); t.shot("proof-hud-fades"); float off = c.hud.statusShown(); v.hudAlways = true; t.frames(900); t.shot("proof-hud-always"); float on = c.hud.statusShown();
            t.need(String.format(java.util.Locale.ROOT, "HUD after 15 s of nothin': fades should be 0, is %.2f. always should be 1, is %.2f", off, on), off < .05f && on > .95f);
            for (int i = 0; i < 2; i++) { v.highContrast = rpg.ui.Cue.contrast = i == 1; c.notices.post("Rented: Unit 2, key in your pack"); CityChecksPrompts.stage(CityChecks.npc("omar"), 2.1f); c.klasp.aimHeld = true; t.frames(30); t.shot(i == 1 ? "proof-contrast-on" : "proof-contrast-off"); c.klasp.aimHeld = false; t.frames(10); }
            for (int i = 0; i < 4; i++) { g.ui.settings.show(); g.ui.settings.page(i); t.frames(12); t.shot("proof-settings-" + i); } g.ui.settings.escape(); t.frames(5);
        } finally { v.hudAlways = hud; v.highContrast = hi; rpg.ui.Cue.contrast = hi; c.klasp.aimHeld = false; }
        // home, and somethin' parked where he wakes up
        var L = c.leases; var u = L.unit("unit_a"); long was = u.tenant; double due = u.due; String kept = L.safehouse; boolean told = u.told, warned = u.warned;
        try {
            u.tenant = c.me; u.due = g.state.minutes + 3000; u.told = u.warned = false; L.safehouse = u.id; same("a clear bed", u.id, L.validSafehouse() == null ? "hospital" : L.validSafehouse().id);
            int x = (int) Math.floor(u.spawn[0]), y = (int) Math.floor(u.spawn[1]), z = (int) Math.floor(u.spawn[2]), b = g.vox.block(x, y, z); g.setBlock(x, y, z, rpg.world.Blocks.PLANKS);
            same("somethin' on the spot", "hospital", L.validSafehouse() == null ? "hospital" : L.validSafehouse().id); same("still his safehouse", u.id, L.safehouse); g.setBlock(x, y, z, b); same("moved it, wakes at home again", u.id, L.validSafehouse() == null ? "hospital" : L.validSafehouse().id);
            int before = rents(); L.update(); same("rent texts two days out", 0, rents() - before); u.due = g.state.minutes + 1430; L.update(); same("rent texts the day before", 1, rents() - before); L.update(); same("and it don't nag", 1, rents() - before);
        } finally { u.tenant = was; u.due = due; u.told = told; u.warned = warned; L.safehouse = kept; }
    }
    private static int rents() { int n = 0; for (var l : c.phone.threads.values()) for (var m : l) if (m.body.contains("due tomorrow")) n++; return n; }
    private static boolean fire(Npc s, rpg.item.ItemStack gun) { int had = gun.charges; for (int i = 0; i < 120 && gun.charges == had; i++) { c.firearms.fire(s, (float) Math.PI, .9f); t.frames(1); } return gun.charges != had; }

    /** The four moves, front and side, then a chair. Drawin's are drawin's, this is him in the street. CITY_ONLY=sceneMoves */
    static void sceneMoves() {
        t.section("Scene moves in the game"); CityChecksEvents.bind(); CityChecksEvents.hour(12); g.ui.console.core.set("ai_disabled", "1"); Npc n = CityChecks.npc("kinfolkYg2"); var p = g.player;
        try {
            CityChecksUi.dress(); CityChecksPrompts.stage(n, 6); n.inHand = null; n.staged = true; g.teleport(p, n.x + 9, n.y, n.z + 9); float x = n.x, z = n.z, y = n.y; t.frames(20);
            for (int k = 0; k < 5; k++) {
                var a = new rpg.actor.Act[]{rpg.actor.Act.CUFFS, rpg.actor.Act.READ, rpg.actor.Act.OVERHEAD, rpg.actor.Act.SLIP, rpg.actor.Act.LEAN}[k]; int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
                if (a == rpg.actor.Act.LEAN) { for (int i = -2; i <= 2; i++) g.setBlock(bx + i, DevCity.FLOOR, bz + 1, rpg.world.Blocks.STONE_BRICKS); g.teleport(n, bx + .5f, DevCity.FLOOR, bz + .6f); }
                for (int side = 0; side < 2; side++) {
                    n.yaw = n.wantYaw = 0; float cx = n.x, cz = n.z; g.reviewCam = side == 0 ? new float[]{cx + .5f, y + 1.35f, cz - 2.9f, cx, y + 1, cz} : new float[]{cx + 2.9f, y + 1.35f, cz - .4f, cx, y + 1, cz};
                    t.frames(10); t.reel.roll("move-" + a.name().toLowerCase() + (side == 0 ? "-front" : "-side"), astratto.exstress.Recorder.FAST); n.act = a; n.actAt = g.time; n.actTill = g.time + 4.2;
                    for (int i = 0; i < 4; i++) { t.frames(i == 0 ? 24 : 48); t.shot("move-" + a.name().toLowerCase() + "-" + side + "-" + i); } t.frames(80); t.cut();
                }
                if (a == rpg.actor.Act.LEAN) for (int i = -2; i <= 2; i++) g.setBlock(bx + i, DevCity.FLOOR, bz + 1, rpg.world.Blocks.AIR);
            }
            n.staged = false; g.reviewCam = null; rpg.objects.Furniture chair = null; for (var f : dark.world.CityFixtures.FURNITURE.values()) if (f.kind == rpg.objects.Furniture.Kind.BENCH && !f.removed && (chair == null || f.dist(p) < chair.dist(p))) chair = f;
            if (!t.need("a bench to sit on", chair != null)) return; float[] by = g.ai.brain().seating.beside(chair); t.at(by[0], chair.floor, by[1], 0); t.frames(30); t.need("he sits", chair.perform(g, p, "sit", g.state.newRequestId()).committed()); for (int i = 0; i < 500 && !c.smart.sitting.settled(); i++) t.frames(1); t.need("and he's down", c.smart.sitting.settled());
            for (int side = 0; side < 2; side++) { double q = p.yaw + (side == 0 ? 0 : Math.PI / 2); float fx = (float) -Math.sin(q), fz = (float) -Math.cos(q); g.reviewCam = new float[]{p.x + fx * 2.6f, p.y + 1.2f, p.z + fz * 2.6f, p.x, p.y + .75f, p.z}; t.frames(30); t.shot("move-sit-" + side); }
        } finally { t.cut(); g.reviewCam = null; n.staged = false; n.actTill = g.time; g.ui.console.core.set("ai_disabled", "0"); }
    }
}
