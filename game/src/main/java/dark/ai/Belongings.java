package dark.ai;

import dark.City;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.ai.AiSystem;
import rpg.ai.Npc;
import rpg.item.*;
import rpg.objects.StorageBox;

/**
 * Simon: their own shit, in their own box. A jacket somebody paid ninety dollars for used to disappear at the till. Now
 * it goes home, in the box, under a lock if they remember, and it's bloody well missed when it's gone.
 */
public final class Belongings {
    public enum Job { CHECK, PUT, TAKE, LOCK }
    /** What went out of whose box, who had it, and whether anybody's noticed. David, this is the one you're after: known is the victim, seen means they got a face. */
    public static final class Loss {
        public final String home; public final long owner, thief; public long incident; public int value; public String what; public boolean known, reported, seen; public double at; public double tellAt = -1; public long teller;
        /** Which crew's bloke it was ("" if he's nobody's), and every last thing he walked off with, not just the first. */
        public String crew = ""; public final List<String> took = new ArrayList<>();
        public Loss(String home, long owner, long thief, double at) { this.home = home; this.owner = owner; this.thief = thief; this.at = at; what = ""; }
    }
    private static final class Visit { final Job job; final StorageBox box; final double since; double open = -1; boolean done; Visit(Job job, StorageBox box, double now) { this.job = job; this.box = box; since = now; } }
    private final Rpg g; private final City city;
    private final Map<Long, Visit> visits = new HashMap<>(); private final Map<Long, Double> again = new HashMap<>();
    public final List<Loss> losses = new ArrayList<>();
    public int put, took, locked, forgot, noticed, bought, returned; public static boolean trace;
    Belongings(Rpg g, City city) { this.g = g; this.city = city; }
    public void forget() { visits.clear(); again.clear(); }

    /** Paid for, so it exists. Dinner's dinner, that's gone already. */
    public void bought(Npc n, String shop, String sku) {
        ItemDef d; var rail = "clothing".equals(shop) ? city.wardrobe.shop.get(sku) : null;
        if (rail != null) d = CityItems.garment(rail.sku, rail.name, rail.color); else { d = Items.find(sku); if (d == null || CityItems.NUTRITION.containsKey(sku)) return; }
        ItemStack s = new ItemStack(d, 1); s.owner = n.id; if (n.canStore(s) && n.store(s)) { g.state.mint(d, 1); bought++; }
    }
    /** Worth a place in the box. Not what's on their back, not their lunch, not a gun and not somebody else's. */
    private boolean keeps(Npc n, ItemStack s) {
        ItemDef d = s.def; if (d == Items.COINS || d == CityItems.TRASH_BAG || d == Items.LOCKPICK || d.questItem || s.stolen || s.owner != 0 && s.owner != n.id) return false;
        return !CityItems.firearm(d) && !CityItems.AMMO.contains(d.id) && !CityItems.NUTRITION.containsKey(d.id) && !CityItems.PACKS.contains(d) && d != CityItems.BANDAGE && d.value > 0;
    }
    private int[] spare(Npc n, StorageBox b) {
        int k = 0; for (Inventory inv : n.grids()) { for (int i = 0; i < inv.size(); i++) { ItemStack s = inv.get(i); if (s != null && keeps(n, s) && b.contents.canAdd(s)) return new int[]{k, i}; } k++; }
        return null;
    }
    private static int find(StorageBox b, java.util.function.Predicate<ItemDef> p) { for (int i = 0; i < b.contents.size(); i++) { ItemStack s = b.contents.get(i); if (s != null && !s.stolen && p.test(s.def)) return i; } return -1; }
    private boolean smokes(Npc n) { return "restless".equals(n.routine.trait) || "nervous".equals(n.routine.trait); }
    private boolean carries(Npc n, java.util.function.Predicate<ItemDef> p) { for (Inventory inv : n.grids()) for (int i = 0; i < inv.size(); i++) if (inv.get(i) != null && p.test(inv.get(i).def)) return true; return false; }
    /** What they're after in there: hurt and there's a bandage, or gasping and there's a pack. */
    private int wants(Npc n, StorageBox b) {
        if (n.hp < .8f * n.maxHp() && !carries(n, d -> d == CityItems.BANDAGE)) { int k = find(b, d -> d == CityItems.BANDAGE); if (k >= 0) return k; }
        return smokes(n) && !carries(n, CityItems.PACKS::contains) ? find(b, CityItems.PACKS::contains) : -1;
    }
    public boolean athome(Npc n, StorageBox b) { var p = DevCity.placeOrNull(b.home); return p != null && p.inside(n.x, n.z) && Math.abs(n.y - b.body.floor) < 1.5f; }
    public Loss loss(String home) { for (Loss l : losses) if (l.home.equals(home) && !l.known) return l; return null; }
    /** Careless is a trait. So's not trusting a soul. */
    boolean remembers(Npc n) { return g.roll(n.id * 89, g.state.day()) > switch (n.routine.trait) { case "restless", "easygoing" -> .35; case "cheerful", "talkative" -> .2; case "wary", "nervous", "practical" -> .02; default -> .1; }; }

    private Job job(Npc n, StorageBox b, boolean leaving) {
        if (loss(b.home) != null && !b.locked) return Job.CHECK;
        if (spare(n, b) != null) return Job.PUT; if (wants(n, b) >= 0) return Job.TAKE;
        return leaving && !b.locked && !b.contents.isEmpty() && remembers(n) ? Job.LOCK : null;
    }
    private void later(Npc n, double s) { again.put(n.id, g.time + s); again.put(-n.id, g.time + s); }
    /** At home with something to see to. True while they're at it. */
    public boolean tend(Npc n, Routine r, boolean leaving) {
        if (r.visitor != null || n.failStreak >= 2) return false;
        StorageBox b = city.storage.of(n); if (b == null || !b.body.exists() || !b.mine(n) || !athome(n, b)) { visits.remove(n.id); return false; }
        Visit v = visits.get(n.id);
        if (v == null) {
            if (g.time < again.getOrDefault(leaving ? -n.id : n.id, 0.0)) return false; Job j = job(n, b, leaving);
            if (j == null) { again.put(leaving ? -n.id : n.id, g.time + 3); if (leaving && !b.locked && !b.contents.isEmpty()) forgot++; return false; }
            for (Visit o : visits.values()) if (o.box == b) return false;
            visits.put(n.id, v = new Visit(j, b, g.time)); if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        }
        if (v.box != b || g.time - v.since > 25) { visits.remove(n.id); later(n, 90); return false; }   // something's in the way. Later
        r.activity = Routine.Activity.HOME; r.doing = n.lastOutcome = switch (v.job) { case CHECK -> "seeing what's gone"; case PUT -> "putting something away"; case TAKE -> "getting something out of the " + b.name.toLowerCase(Locale.ROOT); case LOCK -> "locking up"; };
        float[] at = city.storage.stand(b); if (!city.life.travel(n, at[0], b.body.floor, at[1], .35f)) return true;
        g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(n.x - b.x, n.z - b.z);
        if (v.open < 0) { v.open = g.time; if (v.job != Job.LOCK) { city.storage.lock(n, b, false); if (city.storage.open(n, b) != null) { visits.remove(n.id); later(n, 60); } } return true; }
        if (!v.done && g.time - v.open > .9) { v.done = true; act(n, v.job, b); if (trace) System.out.printf(Locale.ROOT, "      (box) %.1f %s: %s at %s, %d kinds in it, %s%n", g.time, n.name, v.job, b.home, b.contents.stacks().size(), b.locked ? "locked" : "open"); }
        if (g.time - v.open < 2.8) return true;
        visits.remove(n.id); again.remove(n.id); again.remove(-n.id); return tend(n, r, leaving);
    }
    /** Time's being skipped and it's bedtime: he's home, so today's shopping goes in the box and the lock goes on. */
    void night(Npc n) {
        StorageBox b = city.storage.of(n); if (b == null || !b.body.exists() || !b.mine(n)) return; float x = n.x, y = n.y, z = n.z; float[] at = city.storage.stand(b); n.x = at[0]; n.y = b.body.floor; n.z = at[1];
        try { if (loss(b.home) != null && !b.locked) notice(n, b); for (int k = 0, p = -1; k < 6 && p != put; k++) { p = put; if (spare(n, b) != null) act(n, Job.PUT, b); } if (!b.locked && remembers(n)) act(n, Job.LOCK, b); } finally { n.x = x; n.y = y; n.z = z; }
    }
    private void act(Npc n, Job j, StorageBox b) {
        switch (j) {
            case CHECK -> notice(n, b);
            case PUT -> { int[] s = spare(n, b); if (s != null) { Inventory from = n.grids().get(s[0]); if (city.storage.put(n, from, s[1], from.get(s[1]).amount, b) == null) put++; } }
            case TAKE -> { int k = wants(n, b); if (k >= 0 && city.storage.take(n, b, k, 1) == null) took++; }
            case LOCK -> { if (city.storage.lock(n, b, true) == null) locked++; }
        }
    }

    /** Robbed: open one up for it and keep adding. */
    public Loss gone(StorageBox b, Npc thief, ItemStack s, long incident) {
        Loss l = loss(b.home); if (l == null || l.thief != thief.id) losses.add(l = new Loss(b.home, b.owner, thief.id, g.state.minutes));
        var in = city.roles.crew(thief.id); l.crew = in == null ? "" : in.role.name(); l.took.add((s.amount > 1 ? s.amount + " " : "") + s.def.name.toLowerCase(Locale.ROOT));
        l.value += s.value(); l.what = l.what.isEmpty() ? s.def.name.toLowerCase(Locale.ROOT) : l.what; if (l.incident == 0) l.incident = incident; return l;
    }
    /** The lid's up and it's not all there. */
    private void notice(Npc n, StorageBox b) {
        Loss l = loss(b.home); if (l == null) return; l.known = true; noticed++; city.life.motives.rattle(n); rpg.render.Faces.react(g, n, rpg.render.Faces.Mood.ANGRY, 6);
        g.state.commit("LossNoticed", n.id, b.id, b.jurisdiction(), 0, n.name + " finds the " + l.what + " gone"); Npc s = suspect(n);
        if (s != null) { String k = city.knownName(n, s.id); say(n, "My " + l.what + "'s gone. I bet I know who, too. " + (k == null ? "That one from down the road." : k + ".")); city.relations.nudge(n.id, s.id, -.12f, "thinks they broke in"); }
        else say(n, "Somebody's been in here. My " + l.what + "'s gone.", "Where's my " + l.what + "? Somebody's been in the box.");
        l.tellAt = g.time + 5; l.teller = n.id;
        var d = dark.events.Housebreak.front(b.home); if (d != null && !d.removed && !d.locked) { if (d.open) dark.events.Housebreak.shut(d); else d.setLocked(g, true); } city.events.housebreak.wary(b.home);   // and this time it stays shut
        if (trace) System.out.printf(Locale.ROOT, "      (box) %.1f %s notices the %s gone ($%d), %.1f h later, blames %s%n", g.time, n.name, l.what, l.value, (g.state.minutes - l.at) / 60, s == null ? "nobody" : s.name);
    }
    /** Whoever they like least. Wrong half the time, which is how it goes. */
    private Npc suspect(Npc n) { Npc w = null; float worst = -.15f; for (Npc o : g.npcs) if (o != n && o.alive) { float r = city.relations.of(n.id, o.id); if (r < worst) { worst = r; w = o; } } return w; }
    /** On the phone to them. If they saw a face the police get a face, otherwise they get a missing coat. */
    void report(Loss l, Npc n, boolean face) { if (l.reported || l.incident == 0) return; l.reported = true; city.enforcement.report(l.incident, "witness:" + n.id, face ? l.thief : 0, null, .85f, .9f); say(n, !face && n.routine != null && !l.home.equals(n.routine.home) ? "Police? There's a front door hanging open here. Nobody's home." : face ? "Police? Somebody was in my home. I saw them." : "Police? I've been burgled. They took my " + l.what + "."); }
    public void update() {
        for (Loss l : losses) if (l.tellAt >= 0 && g.time >= l.tellAt && g.actor(l.teller) instanceof Npc n) { if (!n.alive || city.consciousness.unconscious(n)) { l.tellAt = g.time + 20; continue; } l.tellAt = -1; report(l, n, l.seen); }
        if (losses.size() > 40) losses.removeFirst();
    }
    /** They walked in on it: that's noticed, and they've seen who. */
    public void caught(Loss l, Npc n) { city.events.housebreak.wary(l.home); l.known = l.seen = true; l.tellAt = g.time + 6; l.teller = n.id; noticed++; }
    /** Nicked. Whatever's still in the thief's pockets goes back in the box it came out of. */
    public int restitution(Npc s) {
        int k = 0; for (Loss l : losses) if (l.thief == s.id) { StorageBox b = city.storage.in(l.home); if (b == null || !b.body.exists()) continue;
            for (Inventory inv : s.grids()) for (int i = 0; i < inv.size(); i++) { ItemStack it = inv.get(i); if (it == null || !it.stolen || it.owner != l.owner || !b.contents.canAdd(it)) continue; it = inv.take(i, it.amount); it.stolen = false; b.contents.add(it); k++; } }
        returned += k; return k;
    }
    private void say(Npc n, String... lines) { String s = g.ai.fresh(n, lines); if (s != null) g.ai.reply(n, s); }
    public List<Object> save() { List<Object> o = new ArrayList<>(); for (Loss l : losses) o.add(List.of(l.home, l.owner, l.thief, l.incident, l.value, l.what, l.known, l.reported, l.seen, l.at, l.teller, l.crew, new ArrayList<>(l.took))); return o; }
    public void load(Object o) {
        losses.clear(); forget(); if (o instanceof List<?> all) for (Object e : all) if (e instanceof List<?> t && t.size() == 13) {
            Loss l = new Loss(String.valueOf(t.get(0)), num(t, 1), num(t, 2), ((Number) t.get(9)).doubleValue()); l.incident = num(t, 3); l.value = (int) num(t, 4); l.what = String.valueOf(t.get(5)); l.known = (Boolean) t.get(6); l.reported = (Boolean) t.get(7); l.seen = (Boolean) t.get(8); l.teller = num(t, 10); l.crew = String.valueOf(t.get(11)); for (Object x : (List<?>) t.get(12)) l.took.add(String.valueOf(x));
            if (l.known && !l.reported) l.tellAt = g.time + 5; losses.add(l); }
    }
    private static long num(List<?> t, int k) { return ((Number) t.get(k)).longValue(); }
}
