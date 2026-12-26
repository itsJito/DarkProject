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
                if (said == null) { silent++; unheard.add(k + " / " + y.getKey()); }
                else if (!y.getKey().equals("plain") && !c.klasp.social.last.contains(y.getKey())) generic.add(k + " / " + y.getKey() + ": " + said + " [" + c.klasp.social.last + "]");
                show(y.getKey(), said);
                dress(true); g.player.restore(); g.player.bloodied = 0; g.player.wet = 0;
                away(n);
            }
            for (var s : them.entrySet()) {
                Npc n = make(k); s.getValue().accept(n); asked++;
                String said = press(n, "greet");
                if (said == null) { silent++; unheard.add(k + " / " + s.getKey()); }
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
            int unwritten = 0; for (Npc n : g.npcs) if (n.routine != null && !dark.klasp.SmallTalk.written(n.routine.ambition)) { unwritten++; System.out.println("    (talk) no words for: " + n.routine.ambition); }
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
            for (int cap = 0; cap < 2; cap++) {
                n.look.hat = cap; for (int k = 0; k < 4; k++) {
                    float a = n.yaw + new float[]{(float) Math.PI, (float) Math.PI / 2, 2.4f, 0}[k];
                    g.reviewCam = new float[]{n.x - (float) Math.sin(a) * -1.5f, n.y + 1.9f, n.z - (float) Math.cos(a) * -1.5f, n.x, n.y + 1.5f, n.z}; for (int i = 0; i < 12; i++) t.draw(); t.shot("tail-" + (cap == 0 ? "bare-" : "cap-") + new String[]{"a", "b", "c", "d"}[k]);
                }
            }
        } finally { g.reviewCam = null; n.look.hair = hair; n.look.hairColor = tint; n.look.hat = hat; g.ui.console.core.set("ai_disabled", "0"); }
    }
}
