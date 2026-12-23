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
}
