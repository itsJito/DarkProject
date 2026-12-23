package dark.law;

import dark.City;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * Officers talking shop (gamefixes: officers talk among themselves where the player can overhear and mention open cases
 * in passing). Two officers at ease near each other, with the player close enough to hear, trade a few words about a
 * case the department actually holds: what it is, where, and only what the case file says - a witness's description of
 * the clothes, the calibre from the casings, whether anyone has been named. Nothing the department does not know is ever
 * said, so what the player overhears is a real lead on how close the police are.
 */
public final class ShopTalk {
    private final Rpg g;
    private final City city;
    private double next;
    /** How close the player must be to overhear (m), how close the two officers stand (m), how often a pair talks (s). */
    static final float HEAR = 14, PAIR = 4.5f, EVERY = 40;
    public int conversations;
    public final List<String> heard = new ArrayList<>();

    public ShopTalk(Rpg g, City city) { this.g = g; this.city = city; }

    /** The answer waiting its turn: who says it, the words, when. */
    private long replyBy; private String reply; private double replyAt;
    private final java.util.Map<Long, Double> talkedAt = new java.util.HashMap<>();

    public void update() {
        if (reply != null && g.time >= replyAt) {
            if (g.actor(replyBy) instanceof Npc b && b.alive && b.loaded) g.ai.say(b, reply);
            reply = null;
        }
        // (the clock can go back - a save loaded from earlier in the session): times ahead of it are from the other timeline
        if (next > g.time + 6) next = g.time;
        talkedAt.values().removeIf(t -> t > g.time);
        if (g.time < next) return;
        next = g.time + 0.5;   // (often enough to catch two passing on the pavement)
        for (Npc a : g.npcs) {
            if (!atEase(a) || a.distTo(g.player) > HEAR) continue;
            for (Npc b : g.npcs) {
                if (b == a || b.id < a.id || !atEase(b) || a.distTo(b) > PAIR) continue;
                if (g.time - Math.max(talkedAt.getOrDefault(a.id, -1e9), talkedAt.getOrDefault(b.id, -1e9)) < EVERY) continue;
                String[] talk = about(a, b);
                if (talk == null) continue;
                g.ai.say(a, talk[0]);
                reply = talk[1]; replyBy = b.id; replyAt = g.time + 2.6;
                talkedAt.put(a.id, g.time); talkedAt.put(b.id, g.time);
                // they stop for it: where they stand, turned to each other, for the length of the exchange
                stop(a, b); stop(b, a);
                conversations++;
                heard.add(a.name + ": " + talk[0] + " / " + b.name + ": " + talk[1]);
                if (heard.size() > 20) heard.remove(0);
                next = g.time + 6;
                return;
            }
        }
    }
    private void stop(Npc n, Npc with) {
        var d = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, n.x, n.z, Float.NaN, false, g.time + 7, "talking shop with " + with.name);
        d.target = with.id;
        n.duty = d; n.legs = null; n.hasGoalPos = false; n.nextThink = 0;
    }
    /** Whether this officer has not spoken in a shop-talk exchange for the full interval. */
    public boolean rested(Npc n) { return g.time - talkedAt.getOrDefault(n.id, -1e9) >= EVERY; }
    /** An officer free to chat: on their feet, on patrol or standing about, nothing urgent on. */
    public boolean atEase(Npc n) {
        return n.watch() && n.alive && n.loaded && n.fightTarget == 0 && n.hunt == null && n.duty == null && n.speech == null
                && !g.law.inCustody(n) && !city.recovery.isDowned(n) && n.goal != rpg.ai.Brain.Goal.FIGHT;
    }

    /** A line and its answer about the freshest open case the two would both know of (their own department's), or null. */
    String[] about(Npc a, Npc b) {
        Enforcement.Incident best = null;
        for (var in : city.enforcement.incidents.values()) {
            if (!in.discovered || in.pursuit == Enforcement.Pursuit.RESOLVED) continue;
            if (best == null || in.minutes > best.minutes) best = in;
        }
        // a raid's all anybody at the station talks about for the rest of the shift
        if (city.raids.fresh() && conversations % 2 == 0) {
            var r = city.raids.last;
            String[][] on = r.packages > 0 ? new String[][]{
                    {"You hear about the raid?", r.packages + (r.packages == 1 ? " package" : " packages") + (r.guns > 0 ? " and " + r.guns + (r.guns == 1 ? " gun" : " guns") : "") + ". Not bad."},
                    {"Evidence room's full.", "That'll be the raid. Good problem to have."},
                    r.dumped > 0 ? new String[]{"They flush any of it?", "Some. Could've been quicker through that door."} : new String[]{"They flush any of it?", "Didn't get the chance."}}
                    : new String[][]{{"How'd the raid go?", "Empty. Somebody tipped them off, I'd put money on it."}};
            return pick(a, on);
        }
        if (best == null) {
            return pick(a, new String[][]{
                    {"Quiet one today.", "Don't say that. You'll jinx it."},
                    {"You eat yet?", "Not since breakfast. Donuts after this?"},
                    {"Long shift.", "They're all long."}});
        }
        String what = city.law.offence(best.kind).label().toLowerCase();
        String where = Enforcement.districtName(best.district);
        Enforcement.Link l = null;
        for (var x : best.links.values()) if (!x.cleared && (l == null || x.confidence() > l.confidence())) l = x;
        String described = null, weapon = null;
        boolean named = false;
        if (l != null) {
            for (var e : l.desc.entrySet()) if (e.getKey().equals("slot:top") || described == null && e.getKey().startsWith("slot:")) described = garment(e.getValue());
            weapon = l.desc.get("weapon");
            named = l.stage.ordinal() >= Enforcement.Stage.CONFIRMED.ordinal();
        }
        String q = "Anything on that " + what + " in " + where + "?";
        String ans;
        if (named) ans = "We know who it is. It's just a matter of finding them.";
        else if (described != null) ans = "Witness says " + article(described) + ". That's about all we've got.";
        else if (weapon != null) ans = "Casings say " + weapon + ". Nobody's seen the shooter.";
        else if (l != null && l.stage.ordinal() >= Enforcement.Stage.PERSON_OF_INTEREST.ordinal()) ans = "Somebody's name came up. Nothing solid yet.";
        else ans = "Nothing yet. Nobody saw a thing.";
        return new String[]{q, ans};
    }
    String[] pick(Npc a, String[][] lines) { return lines[(int) Math.floorMod(a.id + conversations, lines.length)]; }
    /** "hoodie_black" -> "black hoodie" (a garment as a witness would put it). */
    static String garment(String sku) {
        if (sku == null || sku.isBlank()) return null;
        String[] p = sku.toLowerCase().split("_");
        if (p.length < 2) return sku.replace('_', ' ');
        StringBuilder sb = new StringBuilder(p[p.length - 1]);
        for (int i = 0; i < p.length - 1; i++) sb.append(' ').append(p[i]);
        return sb.toString();
    }
    static String article(String s) { return ("aeiou".indexOf(s.charAt(0)) >= 0 ? "an " : "a ") + s; }
}
