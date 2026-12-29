package dark.talk;

import dark.role.Roles.Role;
import dark.social.Temperament;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Memory;
import rpg.ai.Npc;

/** Somebody's whole situation, one flat list a writer can ask about. "o." in front asks it about whoever they're talkin' to. */
public final class Facts implements Function<String, Object> {
    static final Set<String> KNOWN = Set.of("job", "trait", "goal", "type", "crew", "gang", "samecrew", "senior", "under", "role", "cop", "medic", "soldier", "officer", "uniform", "tourist", "vagrant", "onshift",
            "hurt", "grief", "grave", "hungry", "tired", "broke", "rich", "drunk", "high", "soft", "hard", "you", "knows", "named", "name", "first",
            "rain", "snow", "fog", "wind", "dry", "night", "morning", "afternoon", "evening", "hour", "daypart",
            "raid", "raid.packages", "raid.guns", "raid.dumped", "hit", "hit.crew", "out", "out.at", "dear", "dear.price", "holds", "holds.at", "broken", "glass", "fire", "litter", "wrecked", "stolen",
            "robbed", "robbed.told", "breakin", "breakin.who", "score", "score.worth", "botched",
            "case", "case.where", "case.named", "case.lead", "case.desc", "case.weapon", "asked", "boss", "last", "tag", "why", "hot", "bare", "owes", "gag", "place", "racket", "amount", "shop", "missed", "turf", "turf.crew", "turf.from", "turf.ours", "pays", "pays.crew", "pays.ours", "refuses", "refuses.crew", "refuses.ours", "at", "temper", "youhurt", "youarmed", "heat", "copnear", "seated", "running", "clear", "dayoff", "what", "who");
    /** What kind of nut you're dealin' with. Theirs for life, like a birthday. */
    static final String[] TYPES = {"crypto", "wellness", "hoa", "radio", "founder", "guru", "influencer", "politics", "flipper", "brunch", "plain", "plain"};
    static final String[] CREW_TYPES = {"podcast", "brand", "foodie", "therapy", "plain", "plain"};

    private final Rpg g; private final Npc n; private final Actor o; private final Banter talk;
    private final Map<String, Object> got = new HashMap<>();
    private Facts other;
    Facts(Rpg g, Banter talk, Npc n, Actor o) { this.g = g; this.talk = talk; this.n = n; this.o = o; }
    /** For what only the caller knows, and for the checks to pretend with. */
    public Facts with(String key, Object v) { got.put(key, v); return this; }
    static String word(String s) { return s == null ? null : s.trim().toLowerCase(Locale.ROOT).replace(' ', '_'); }

    @Override public Object apply(String key) {
        if (got.containsKey(key)) return got.get(key);
        Object v = key.startsWith("o.") ? o instanceof Npc p ? (other == null ? other = new Facts(g, talk, p, n) : other).apply(key.substring(2)) : null : work(key);
        got.put(key, v); return v;
    }
    private boolean is(String k) { return Boolean.TRUE.equals(apply(k)); }
    private Object work(String k) {
        var c = g.city; var w = g.timeSystem == null ? null : g.timeSystem.weather; double h = g.state.hourOfDay();
        if (k.startsWith("told.")) return talk.told(n, k.substring(5));
        return switch (k) {
            case "job" -> word(n.routine == null ? n.title : n.routine.title);
            case "trait" -> n.routine == null ? null : word(n.routine.trait);
            case "goal" -> n.routine == null ? null : word(n.routine.ambition);
            // folks with a name and a story keep it, everybody passin' through gets a type
            case "type" -> {
                if (is("tourist") || is("vagrant") || is("uniform") || !is("gang") && n.routine != null && n.routine.visitor == null) yield "plain";
                String[] t = is("gang") ? CREW_TYPES : TYPES; yield t[(int) Math.floorMod(n.id * 0x9E3779B97F4A7C15L >>> 33, (long) t.length)];
            }
            case "crew" -> { Role r = dark.ai.GangTalk.crew(g, n); yield r != null ? word(r.name()) : c.roles.record(n.id, Role.YAKUZA) != null ? "yakuza" : c.roles.record(n.id, Role.MAFIA) != null ? "mafia" : null; }
            case "gang" -> { Object crew = apply("crew"); yield crew != null && !crew.equals("mafia"); }
            case "samecrew" -> o != null && (c.roles.sameFamily(n.id, o.id) || apply("crew") != null && apply("crew").equals(apply("o.crew")));
            case "under" -> { var a = c.roles.crew(n.id); var b = o == null ? null : c.roles.crew(o.id); yield is("samecrew") && a != null && b != null && a.rank < b.rank; }
            case "senior" -> { var a = c.roles.crew(n.id); var b = o == null ? null : c.roles.crew(o.id); yield is("samecrew") && a != null && b != null && a.rank > b.rank; }
            case "role" -> word(n.role.name());
            case "cop" -> n.watch(); case "medic" -> n.role == Npc.Role.MEDIC; case "soldier" -> n.soldier;
            case "officer" -> n.watch() || n.soldier;
            case "uniform" -> n.watch() || n.soldier || n.role == Npc.Role.MEDIC;
            case "tourist" -> n.routine != null && "TOURIST".equals(n.routine.visitor);
            case "vagrant" -> n.role == Npc.Role.VAGRANT;
            case "onshift" -> n.routine != null && n.routine.onShift(h);
            case "hurt" -> n.hp < n.maxHp() * .5f; case "grief" -> n.grief > .2f; case "grave" -> grave();
            case "hungry" -> n.hunger > .75f; case "tired" -> n.fatigue > .7f;
            case "broke" -> c.money.pocketOf(n.id) < 5; case "rich" -> c.money.pocketOf(n.id) > 300;
            case "high" -> n.intoxication == null || n.intoxication.drug == null ? n.intoxication == null ? null : "drink" : word(n.intoxication.drug.name());
            case "drunk" -> n.intoxication != null && n.intoxication.strength > .2f;
            case "soft" -> Temperament.of(n).flee >= .6f; case "hard" -> Temperament.of(n).fight >= .25f || Temperament.of(n) == Temperament.DEFIANT;
            case "you" -> o == g.player;
            case "knows" -> o != null && c.relations.of(n.id, o.id) >= .2f;
            case "named" -> o != null && c.knownName(n, o.id) != null;
            case "name" -> { String s = o == null ? null : c.knownName(n, o.id); yield s == null ? null : s.split(" ")[0]; }
            case "first" -> n.name == null ? null : n.name.split(" ")[0];
            case "rain" -> w != null && w.rain > .4f; case "snow" -> w != null && w.snow > .3f; case "fog" -> w != null && w.fog > .4f; case "wind" -> w != null && w.wind > .6f;
            case "dry" -> w == null || w.rain < .1f && w.snow < .1f;
            case "hour" -> h; case "night" -> h >= 22 || h < 5; case "morning" -> h >= 5 && h < 12; case "afternoon" -> h >= 12 && h < 18; case "evening" -> h >= 18 && h < 22;
            case "bare" -> c.trade.larder(n) == 0; case "owes" -> { var r = c.households.rents.get(n.id); yield r != null && r.owed > 0; }   // nothin' in the kitchen, and behind on the rent
            case "at" -> { var p = dark.world.DevCity.placeAt(n.x, n.z); yield p == null ? null : word(p.use.name()); }   // DEVMAP: Paradiso needs its own "what building is this"
            case "temper" -> word(dark.klasp.Social.temper(n).name());
            case "youhurt" -> g.player.hp < g.player.maxHp() * .5f; case "youarmed" -> c.loadout.drawn() != null; case "heat" -> c.enforcement.stars() > 0;
            case "copnear" -> { for (Npc x : g.npcs) if (x != n && x.loaded && x.alive && x.watch() && x.distTo(n) < 14 && g.ai.canSee(n, x)) yield true; yield false; }
            case "seated" -> n.seated; case "running" -> Math.hypot(n.vx, n.vz) > 3.5; case "clear" -> w != null && w.overcast < .3f && h > 9 && h < 17;
            case "dayoff" -> n.routine != null && n.routine.schedule != dark.ai.Routine.Schedule.IDLE && n.routine.rests(dark.ai.Routine.today);
            case "daypart" -> h >= 4 && h < 12 ? "Morning" : h >= 12 && h < 18 ? "Afternoon" : h >= 18 && h < 23 ? "Evening" : "Hey";
            default -> talk.news.get(k, n);
        };
    }
    /** Somebody's bleedin', buryin' somebody, or just watched it happen. Ain't nobody doin' bits. */
    private boolean grave() {
        if (is("hurt") || is("grief") || is("o.hurt") || is("o.grief") || o == g.player && g.player.hp < g.player.maxHp() * .45f) return true;
        for (Memory m : n.memories) if (m.kind.equals("MURDER") && m.witnessed() && g.state.minutes - m.minutes < 90) return true;
        for (Npc x : g.npcs) if (x.loaded && x != n && (!x.alive || g.city.recovery.isDowned(x)) && x.distTo(n) < 18 && Banter.clear(g, n, x)) return true;
        return false;
    }
}
