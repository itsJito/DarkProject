package rpg.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.Chat;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.world.Places;

/**
 * Word of mouth (gamefixes: the rumor overhaul; social knowledge, 3.5 public Honor). What people know about
 * each other and about the player travels only by actual meetings: two people passing in the street stop a moment and
 * trade their news, friends who sit down to talk trade all of it, and a witness to a killing shouts it to everyone in
 * earshot as they run for the law. Each telling is weaker than the last (a rumor from a rumor is a rumor of a rumor),
 * and nobody knows what nobody told them - there is no global reputation.
 *
 * <p>Good deeds travel too (a greeting, a finished errand, an offering, a beaten foe spared): the people who saw them
 * remember them, and pass them on. What a person has heard, good and bad, makes up their opinion of the player, and that
 * is what the player meets: a wary look and a refusal at the counter, a frightened resident backing away, a guard who
 * keeps his eye on them, or a warm greeting from someone they never met. The player learns it the way anyone would - by
 * overhearing it, or by being treated differently.
 */
public final class Rumors {
    private final Rpg g;
    private final AiSystem ai;
    /** When each pair last traded news in passing (one key per unordered pair). */
    private final Map<Long, Double> lastPass = new HashMap<>();
    private double nextScan;
    public long passed, overheard, shouted, deeds;

    Rumors(Rpg g, AiSystem ai) { this.g = g; this.ai = ai; }

    /** How much a piece of news matters (what is passed on first): killings above beatings above thefts; good deeds lightly. */
    static float weight(Memory m) {
        return switch (m.kind) {
            case "MURDER" -> 10; case "ASSAULT" -> 5; case "LIVESTOCK" -> 3; case "THEFT" -> 2.5f; case "LOCKPICKING", "VANDALISM" -> 1.5f;
            case "BLOCKED" -> 1.1f; case "DEED" -> 1.2f; case "ARMS" -> 1.5f; case "IMPRISONED" -> 2; case "RAID" -> 4;
            default -> 0;
        } * m.confidence;
    }

    /** Whether a memory is news worth telling (a crime, or a good deed). */
    static boolean news(Memory m) { if(dark.ai.MarketWitness.trade(m.kind) && (m.withheld || m.settled)) return false; return m.kind.equals("BLOCKED") && m.navKnown || m.crime() || m.kind.equals("DEED") || m.kind.equals("ARMS") || m.kind.equals("RAID") || m.kind.equals("IMPRISONED"); }

    /** The player's name about town: everyone's opinion of them, averaged (-1 .. 1). */
    public float standing() {
        float sum = 0; int count = 0;
        for (Npc n : g.npcs) if (n.alive) { sum += opinion(n); count++; }
        return count == 0 ? 0 : sum / count;
    }
    /**
     * What an NPC makes of the player from everything they know (seen and heard), -1 (dread) .. +1 (warmth). A killing
     * outweighs a dozen kindnesses; a rumor counts for less than what one saw.
     */
    public float opinion(Npc n) {
        float o = 0, record = 0;
        long me = g.player.id;
        for (Memory m : n.memories) {
            if (m.subject != me) continue;
            float c = m.confidence * (m.witnessed() ? 1 : 0.75f);
            if (m.kind.equals("IMPRISONED")) record = Math.max(record, Math.min(3, m.value) * c);
            o += switch (m.kind) {
                case "MURDER" -> -0.9f * c; case "ASSAULT" -> m.victim == n.id ? -0.7f * c : -0.35f * c; case "THEFT" -> m.victim == n.id ? -0.45f * c : -0.2f * c;
                case "LIVESTOCK" -> -0.25f * c; case "LOCKPICKING", "VANDALISM" -> -0.15f * c;
                case "POSSESSION" -> m.settled || m.withheld ? 0 : -.035f*c;
                case "DEALING" -> m.settled || m.withheld ? 0 : -.09f*c;
                case "DEED" -> 0.12f * c; case "ARMS" -> -0.08f * c;
                // (0.2.9) words of one's own, said to them: a kindness a little, a jibe more (it stings longer)
                case "KIND_WORD" -> 0.05f * c; case "SLIGHT" -> -0.1f * c;
                default -> 0;
            };
        }
        boolean outlaw = n.role == Npc.Role.THIEF || n.role == Npc.Role.FENCE || n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG;
        o += record * (outlaw ? 0.04f : -0.07f);
        if (n.greeted) o += 0.05f;
        return Math.max(-1, Math.min(1, o));
    }

    /** Whether they dread the player: they know of a killing or an attack by them, and think the worse of them for it. */
    public boolean afraid(Npc n) {
        if (n.combatant() || n.role == Npc.Role.FENCE) return false;
        for (Memory m : n.memories) if (!m.settled && m.subject == g.player.id && (m.kind.equals("MURDER") || m.kind.equals("ASSAULT") && m.victim == n.id)) return opinion(n) < -0.3f;
        return false;
    }

    // ------------------------------------------------------------------ good deeds, seen
    /** A good deed by the player: everyone who sees it remembers it (it will travel as they talk). */
    public void deed(String what, long beneficiary) {
        for (Npc w : ai.witnesses(g.player)) {
            w.remember(new Memory("DEED", g.player.id, beneficiary, Places.jurisdiction(w.x, w.z), g.state.minutes, 1f, "witnessed", 0, 0, what), Npc.MEMORIES);
            w.knowsPlayer = true;
            deeds++;
        }
        if (g.actor(beneficiary) instanceof Npc b && b.alive) {
            b.remember(new Memory("DEED", g.player.id, b.id, Places.jurisdiction(b.x, b.z), g.state.minutes, 1f, "witnessed", 0, 0, what), Npc.MEMORIES);
            b.knowsPlayer = true;
        }
    }

    /** A witnessed threatening display is cautionary news, never moral credit. */
    public void arms(String what) {
        for(Npc witness:ai.witnesses(g.player)) {
            witness.remember(new Memory("ARMS",g.player.id,0,Places.jurisdiction(witness.x,witness.z),g.state.minutes,1,"witnessed",0,0,what), Npc.MEMORIES);
            witness.knowsPlayer=true;
        }
    }

    // ------------------------------------------------------------------ the spreading
    /** Twice a second: people who pass close, both free for a word, trade their freshest news (each pair at most once a minute and a half). */
    public void update() {
        if (g.time < nextScan) return;
        nextScan = g.time + 0.5;
        List<Npc> free = new ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded && freeForWord(n)) free.add(n);
        for (int i = 0; i < free.size(); i++) for (int j = i + 1; j < free.size(); j++) {
            Npc a = free.get(i), b = free.get(j);
            if (a.distTo(b) > 4.5f || !g.vox.sight(a.x, a.eyeY(), a.z, b.x, b.eyeY(), b.z)) continue;
            long key = Math.min(a.id, b.id) * 100003L + Math.max(a.id, b.id);
            Double last = lastPass.get(key);
            if (last != null && g.time - last < 90) continue;
            Memory best = hottest(a, b), other = hottest(b, a);
            Npc teller = a, hearer = b;
            if (other != null && (best == null || weight(other) > weight(best))) { Memory t = best; best = other; other = t; teller = b; hearer = a; }
            if (best == null) continue;
            if (tell(teller, hearer, best, false)) { lastPass.put(key, g.time); passed++; }
            // (0.5.0) news is traded, not only given: the other answers with the weightiest thing they know in turn (the
            // one with less to tell was never heard, the pair kept apart for a minute and a half after)
            if (other != null && tell(hearer, teller, other, false)) { lastPass.put(key, g.time); passed++; }
        }
    }

    /** (0.5.1) Two people may trade news again at once (their minute and a half apart forgotten: the acceptance suite's rumor check). */
    public void forgetPass(Npc a, Npc b) { lastPass.remove(Math.min(a.id, b.id) * 100003L + Math.max(a.id, b.id)); }

    private boolean freeForWord(Npc n) {
        return switch (n.goal) {
            case FIGHT, FLEE, SLEEP, HELD, SEARCH, STEAL, HIDE -> false;
            default -> n.reacting ? false : n.role != Npc.Role.MUGGER && n.role != Npc.Role.THUG;
        };
    }

    /** The weightiest thing the teller knows that the hearer does not (and that is not about the hearer), or null. */
    Memory hottest(Npc teller, Npc hearer) {
        Memory best = null;
        for (Memory m : teller.memories) {
            if (!news(m) || m.subject == hearer.id || m.confidence < 0.25f || knows(hearer, m)) continue;
            if (best == null || weight(m) > weight(best)) best = m;
        }
        return best;
    }

    private static boolean knows(Npc n, Memory m) {
        for (Memory k : n.memories) if (k.sameIncident(m)) {
            if(m.settled && !k.settled)return false;
            if(k.witnessed() || k.confidence >= m.confidence*.7f)return true;
        }
        return false;
    }

    /** Speech uses mouths/ears, distance and the same wall muffle as the shared hearing model. */
    private boolean audible(Actor speaker, Actor listener, float reach) {
        if (!speaker.alive || !listener.alive || speaker instanceof Npc n && !n.loaded || listener instanceof Npc n && !n.loaded) return false;
        if (listener instanceof Npc n && n.goal == Brain.Goal.SLEEP) reach *= 0.5f;
        float dx = speaker.x - listener.x, dy = speaker.eyeY() - listener.eyeY(), dz = speaker.z - listener.z;
        float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance >= reach) return false;
        if (distance > 2.5f && !g.vox.clear(speaker.x, speaker.eyeY(), speaker.z, listener.x, listener.eyeY(), listener.z)) reach *= Stealth.WALL_MUFFLE;
        return distance < reach;
    }

    /**
     * One piece of news told: the hearer remembers it as rumor (weaker), says something about it, and - if it is about
     * the player and the player is in plain sight - both look at them. If the player is close enough to hear, they do.
     */
    /**
     * Someone with more pressing words than gossip: in conversation with the player, confronting them, or on a duty
     * where they are speaking for themselves (an adversary, an event, a stand-off) - news waits until they are done.
     */
    boolean busyTalking(Npc n) {
        if (g.ui != null && g.ui.dialogWith(n.id)) return true;
        return n.duty != null && switch (n.duty.kind) { case ADVERSARY, EVENT, STANDOFF, QUESTION, APPREHEND -> true; default -> false; };
    }
    /** His own crew did it, and whoever's asking isn't crew. He didn't see shit. */
    private boolean snitching(Npc teller, Npc hearer, Memory m) {
        return Squads.family(teller) && m.crime() && !Squads.crew(teller, hearer)
                && (m.subject == teller.id || g.actor(m.subject) instanceof Npc did && Squads.crew(teller, did));
    }
    /** The dead man's sat right there. Across town they can believe what they like. */
    private boolean walking(Npc teller, Npc hearer, Memory m) {
        return m.kind.equals("MURDER") && m.victim != teller.id && g.actor(m.victim) instanceof rpg.actor.Actor v && v.alive && (teller.distTo(v) < 40 || hearer.distTo(v) < 40);
    }
    private record Said(float x, float z, long event, String kind, long subject, double at) {}
    private final List<Said> aloud = new ArrayList<>();
    /** Somebody stood here just said it, or said anything. Three coppers don't announce the same bloke in chorus. */
    private boolean old(Npc teller, Memory m) {
        aloud.removeIf(s -> g.time - s.at > 60 || s.at > g.time);
        for (Said s : aloud) {
            double d = Math.hypot(s.x - teller.x, s.z - teller.z);
            if (d < 12 && g.time - s.at < 4 || d < 25 && (s.event == m.eventId || s.kind.equals(m.kind) && s.subject == m.subject)) return true;
        }
        return false;
    }
    public boolean tell(Npc teller, Npc hearer, Memory m, boolean shout) {
        if (busyTalking(teller) || busyTalking(hearer) || Squads.busy(g, teller) || Squads.busy(g, hearer) || snitching(teller, hearer, m) || walking(teller, hearer, m)) return false;
        // Jim: half a second after it goes bang nobody's telling anybody anything. A scream's different. And whoever did it doesn't bring it up
        if (!shout && g.city != null && (g.city.alarm.shock.busy(teller) || g.city.alarm.shock.busy(hearer))) return false;
        if (g.city != null && g.city.enforcement.incidents.get(m.eventId) instanceof dark.law.Enforcement.Incident in && in.truth() == teller.id && teller.id != 0) return false;
        if (teller == hearer || !news(m) || m.subject == hearer.id || m.confidence < 0.25f ||
                !teller.memories.contains(m) || knows(hearer, m) || !audible(teller, hearer, shout ? 14 : 4.5f)) return false;
        hearer.remember(m.rumorFrom(teller), Npc.MEMORIES);
        if (m.subject == g.player.id && teller.knowsPlayer) hearer.knowsPlayer = true;
        g.state.commit("RumorShared", teller.id, hearer.id, Places.jurisdiction(hearer.x, hearer.z), m.eventId, m.kind + " by " + g.nameOf(m.subject) + (shout ? " (shouted)" : ""));
        ai.shared++;
        String line = dark.ai.GangTalk.say(g, teller, line(teller, m));
        // (0.3.3, gamefixes: the police repeated the same news to everyone who passed) news told aloud a moment ago is
        // passed on in a word, not announced again: the hearer learns it, nobody near hears the line a second time
        boolean retold = g.time - teller.lastSaid(line) < 75 || !shout && old(teller, m);
        if (!retold) aloud.add(new Said(teller.x, teller.z, m.eventId, m.kind, m.subject, g.time));
        boolean newSpeech = !retold && (!line.equals(teller.speech) || g.time >= teller.speechUntil);
        if (!retold) ai.say(teller, line);
        teller.gossipUntil = g.time + 3.5; hearer.gossipUntil = g.time + 3.5;
        hearer.wantYaw = (float) Math.atan2(-(teller.x - hearer.x), -(teller.z - hearer.z));
        teller.wantYaw = (float) Math.atan2(-(hearer.x - teller.x), -(hearer.z - teller.z));
        boolean aboutPlayer = m.subject == g.player.id;
        if (aboutPlayer && g.player.alive && ai.canSee(hearer, g.player) && hearer.distTo(g.player) < 18) {
            // a look over the shoulder at the one they are talking about
            hearer.wantYaw = (float) Math.atan2(-(g.player.x - hearer.x), -(g.player.z - hearer.z));
            ai.reply(hearer, m.kind.equals("DEED") ? "Is that them? Huh." : m.kind.equals("MURDER") ? "That's them... over there." : m.kind.equals("ARMS") ? "I'll keep clear." : "Them? I'll keep an eye on my wallet.");
        }
        if (newSpeech && audible(teller, g.player, shout ? 14 : 8)) {
            g.chat.add("[Overheard] " + teller.name + ": \"" + line + "\"", Chat.Kind.DIALOGUE);
            overheard++;
        }
        return true;
    }

    /** What somebody did, the way you'd say it over a fence. Null when there's no saying it. */
    public static String deed(String kind, String victim) {
        return switch (kind) {
            case "MURDER" -> "killed " + victim;
            case "ASSAULT" -> "attacked " + victim;
            case "ARMED_ASSAULT" -> "pulled a gun on " + victim;
            case "BRANDISHING" -> "was waving a gun around";
            case "GUNFIRE" -> "was letting a gun off";
            case "EXPLOSION" -> "blew something up";
            case "ROBBERY" -> victim.equals("me") || victim.equals("them") ? "held " + victim + " up" : "held up " + victim;
            case "SERIOUS_VIOLENCE" -> "beat " + victim + " half to death";
            case "THEFT" -> "robbed " + victim;
            case "DEALING" -> "was dealing, right out in the open";
            case "POSSESSION" -> "was carrying something they shouldn't be";
            case "LIVESTOCK" -> "killed one of the farm animals";
            case "LOCKPICKING" -> "was picking a lock";
            case "VANDALISM" -> "smashed the place up";
            case "ARSON" -> "set a building on fire";
            case "TRESPASS" -> "was somewhere they had no business being";
            case "DISORDERLY" -> "was causing a scene";
            case "OBSTRUCTION" -> "got in the way of the police";
            case "BRIBERY" -> "tried to buy off a cop";
            default -> null;
        };
    }

    /** What the teller says about it: surer the closer they were to it, and no two of them put it quite the same way. */
    /** David: what I saw, the way I'd tell it. dark.talk asks for this one. */
    public String news(Npc teller, Memory m) { return line(teller, m); }
    String line(Npc teller, Memory m) {
        boolean known = m.subject != 0;
        String who = !known ? "Somebody" : m.subject == g.player.id ? (teller.knowsPlayer ? g.player.name : "That stranger") : m.subject == teller.id ? "I" : g.nameOf(m.subject);
        String victim = m.victim == teller.id ? "me" : m.victim != 0 ? g.nameOf(m.victim) : "someone";
        boolean saw = m.witnessed();
        if (m.kind.equals("BLOCKED")) return own(teller, m, "It's blocked up that way. You'll have to go round.", "Can't get through up there.", "Don't bother going that way, it's shut off.", "You'll want another street. That one's closed.");
        if (m.kind.equals("ARMS") && g.city != null && g.city.roles.tight(teller.id)) return "Keep an eye out for " + low(who) + ". They've got a gun.";
        if (m.kind.equals("ARMS")) return (saw ? "I saw " + low(who) : "I heard " + low(who)) + " " + m.detail + ". Keep clear of that.";
        if (m.kind.equals("DEED")) return (saw ? "I saw " + low(who) : "I heard " + low(who)) + " " + m.detail + ". Decent of them.";
        if (m.kind.equals("RAID")) {
            String got = m.detail.equals("drugs") ? own(teller, m, "They carried it out in bags.", "Drugs, the lot of it.", "Must've been a fortune in there.") : m.detail.equals("guns") ? "Took a load of guns out of there." : "Came out with nothing, far as I could tell.";
            return (saw ? own(teller, m, "Police raided a house up the road. I watched it.", "SWAT took a door off its hinges. Right in front of me.", "You missed it. There was a raid.")
                    : own(teller, m, "Did you hear? Police raided a house.", "Somebody got raided. SWAT and everything.", "They're saying SWAT hit a house up there.")) + " " + got;
        }
        if (m.kind.equals("IMPRISONED")) return own(teller, m, who + " got locked up" + (m.value > 1 ? ". Again" : "") + ".", "They put " + low(who) + " away" + (m.value > 1 ? " again" : "") + ".");
        // still breathing to tell it: whoever it was didn't finish the job
        String did = m.victim == teller.id && m.kind.equals("MURDER") ? "tried to kill me" : deed(m.kind, victim);
        if (did == null) return "...";
        // told it in their own words by the one it happened to
        if (m.victim != 0 && m.victim == m.witness && m.victim != teller.id && !saw) did = deed(m.kind, "them");
        String it = who + " " + did;
        String account;
        if (m.victim == teller.id) account = !saw && m.kind.equals("MURDER") ? own(teller, m, "Apparently I'm dead. News to me.", "People keep telling me I got killed.", "Somebody's going round saying I'm dead.")
                : own(teller, m, it + ".", it + ". I thought that was it for me.", it + ". I'm still shaking.");
        else if (m.kind.equals("MURDER") && !known && m.victim != 0 && m.victim != teller.id)
            account = saw ? own(teller, m, victim + "'s dead. I found the body.", "Somebody killed " + victim + ". I saw the body.", "It's " + victim + ". They're dead.")
                    : own(teller, m, "You hear about " + victim + "? Dead.", "Somebody killed " + victim + ".", "They found " + victim + " dead.", victim + "'s dead. Nobody's saying who did it.");
        else if (saw) account = own(teller, m, "I was right there. " + it + ".", it + ". I saw the whole thing.", "I'm telling you, " + low(it) + ".", it + ", right in front of me.");
        // (an opinion from what they saw afterwards, and said as one)
        else if (m.source.equals("circumstantial")) account = own(teller, m, "I didn't see it happen, but I'd swear " + low(it) + ".", "Nobody's saying it, so I will. " + it + ".");
        else if (m.witness != 0 && m.witness != teller.id) account = m.witness == m.victim ? own(teller, m, victim + " says " + low(it) + ".", "Talk to " + victim + ". " + it + ".")
                : own(teller, m, g.nameOf(m.witness) + " was there. Says " + low(it) + ".", it + ". That's what " + g.nameOf(m.witness) + " told me.", "Ask " + g.nameOf(m.witness) + ". " + it + ".");
        else account = m.confidence > 0.55f ? own(teller, m, "Did you hear? " + it + ".", "You won't believe it. " + it + ".") : own(teller, m, "People are saying " + low(it) + ".", "I don't know if it's true, but I heard " + low(it) + ".");
        return account + (m.crime() && m.settled && Math.floorMod(teller.id, 3L) == 0 ? own(teller, m, " Police already dealt with it.", " It's over now, anyway.", " They got it sorted.") : "");
    }
    private static String low(String s) { return s.startsWith("Somebody") || s.startsWith("That stranger") ? Character.toLowerCase(s.charAt(0)) + s.substring(1) : s; }
    /** The same person tells the same story the same way; the next person doesn't. */
    private static String own(Npc n, Memory m, String... ways) { return ways[(int) Math.floorMod(n.id * 31 + m.victim * 7 + m.subject, (long) ways.length)]; }

    /**
     * A witness to violence raises the alarm as they go (a shout, not a chat): everyone free in earshot hears it at once,
     * as a rumor, with no pause to trade news.
     */
    public void alarm(Npc witness, Memory m) {
        if (!m.witnessed() || !(m.kind.equals("MURDER") || m.kind.equals("ASSAULT"))) return;
        if (g.time - witness.lastAlarmAt < 6) return;
        witness.lastAlarmAt = g.time;
        int told = 0;
        for (Npc o : g.npcs) {
            if (o == witness || !o.alive || !o.loaded || o.distTo(witness) > 14 || knows(o, m) || o.id == m.subject) continue;
            if (o.role == Npc.Role.MUGGER || o.role == Npc.Role.THUG) continue;
            if (tell(witness, o, m, true)) { o.nextThink = 0; told++; }
        }
        if (told > 0) shouted++;
    }
}
