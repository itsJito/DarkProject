package dark.events;

import dark.City;
import dark.ai.Belongings;
import dark.ai.Quarrels;
import dark.social.Temperament;
import dark.world.CityFixtures;
import dark.world.DevCity;
import rpg.actor.Actor;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.*;
import rpg.objects.*;

/**
 * Simon: walk past it, knock, nobody answers, in. He used to know who was home through a brick wall, which is a hell of a
 * gift. Now he finds out like everybody else, and if they walk in on him that's his problem.
 */
public final class Housebreak {
    public static final String KIND = "housebreak";
    /** How far he'll go for it (m), how often he thinks about it (s), and how long the whole town keeps its doors shut after one (game minutes). */
    static final float REACH = 130; static final double THINK = 5, QUIET = 900;
    /** Per game hour of being desperate, or being a thief, or running with a crew: how likely it's tonight. */
    static final double SKINT = .02, TRADE = .012, CREW = .0006;
    /** We picked these, no study did: days a hit's worth repeating, days the street stays jumpy, how near counts (m), and how often a straight or a bent clerk says no to hot goods. */
    public static final double ECHO = 7, GUARD = 21, CLOSE = 45, STRAIGHT = .8, BENT = .2;
    /** Hoodie, four crews, four habits: walks past, brings a mate, how much he carries, tears the place up, locks up after himself, and his hours. */
    public enum Way {
        MAFIA(3, true, 2, false, false, 22, 5), YAKUZA(2, false, 1, false, true, 0, 5), KINFOLK(1, true, 4, true, false, 10, 16), DEMONIOS(2, true, 5, true, false, 20, 4), NOBODY(1, false, 3, false, false, 0, 24);
        public final int passes, haul; public final boolean mate, mess, tidy; final double from, till;
        Way(int passes, boolean mate, int haul, boolean mess, boolean tidy, double from, double till) { this.passes = passes; this.mate = mate; this.haul = haul; this.mess = mess; this.tidy = tidy; this.from = from; this.till = till; }
        boolean hour(double h) { return from < till ? h >= from && h < till : h >= from || h < till; }
    }
    public Way way(Npc n) { var m = city.roles.crew(n.id); return m == null ? Way.NOBODY : switch (m.role) { case MAFIA -> Way.MAFIA; case YAKUZA -> Way.YAKUZA; case KINFOLK -> Way.KINFOLK; case DEMONIOS -> Way.DEMONIOS; default -> Way.NOBODY; }; }
    /** Each home: when it was last hit, how often, when somebody last found out. */
    private final Map<String, double[]> marks = new HashMap<>();
    /** Doors some animal left hanging open, and since when. */
    private final Map<String, Double> ajar = new HashMap<>();
    private final Map<Way, Double> quiet = new EnumMap<>(Way.class); private final Map<Long, Double> shift = new HashMap<>();
    /** What a crew had in the pot this morning, and which morning. Hoodie's rule: half of that stays put. */
    private final Map<String, long[]> pots = new HashMap<>();
    /** For the week's count: what it was worth, what they got for it, who was in, doors found open, lookouts who earned their half. */
    public long gone, fetched; public int answered, doorsFound, warned;
    private final Rpg g; private final City city;
    private double nextLook, minute = -1, quietTill;
    public int tried, broke, caught, sold, kept, away; public static boolean trace;
    Housebreak(Rpg g, City city) { this.g = g; this.city = city; }

    /** Does it for a living: he's got the picks, or it's what he is. */
    public boolean trade(Npc n) { return way(n) != Way.NOBODY || n.role == Npc.Role.THIEF || city.tools.owns(n, dark.tools.Tools.Tool.LOCKPICK); }
    /** Hoodie, there's your busy: he's on a job or standing lookout on one, leave him out of the property business till he's back. */
    public boolean busy(long who) { return g.actor(who) instanceof Npc n && city.events.of(n) instanceof Run; }
    private boolean fit(Npc n) { return !n.asleep() && able(n); }
    private boolean able(Npc n) { return n.alive && !n.watch() && !n.soldier && n.duty == null && n.fearOf == 0 && n.fightTarget == 0 && n.restraint == 0 && n.ragdoll == 0 && !g.law.inCustody(n) && city.events.of(n) == null && (city.turf == null || !city.turf.busy(n.id)) && !city.consciousness.unconscious(n) && !city.recovery.isDowned(n); }
    public boolean inside(Npc n, DevCity.Place p, int floor) { return p.inside(n.x, n.z) && Math.abs(n.y - floor) < 2; }
    /** Not a soul in, as far as anybody can tell from the pavement. */
    private boolean empty(StorageBox b, DevCity.Place p, Npc thief) {
        for (Npc n : g.npcs) if (n != thief && n.alive && inside(n, p, b.body.floor)) return false;
        return !p.inside(g.player.x, g.player.z) || Math.abs(g.player.y - b.body.floor) > 2;
    }
    public static Door front(String home) { return CityFixtures.DOORS.get(home + "/Front door"); }
    static float[] outside(Door d, DevCity.Place p) {
        for (int s : new int[]{1, -1}) { float[] f = d.alongXAxis() ? d.front(d.x, d.z + s * 3) : d.front(d.x + s * 3, d.z); if (!p.inside(f[0], f[1])) return f; }
        return null;
    }
    private double fades(String home, int k, double days, float near) {
        Door d = front(home); double most = 0; if (d == null) return 0;
        for (var e : marks.entrySet()) { if (e.getValue()[k] < 0) continue; Door o = front(e.getKey()); double w = e.getKey().equals(home) ? 1 : o != null && Math.hypot(o.x - d.x, o.z - d.z) < CLOSE ? near : 0; most = Math.max(most, w * Math.exp((e.getValue()[k] - now()) / 1440 / days)); }
        return most;
    }
    /** It worked last time, so that one and next door are on the list. */
    public double echo(String home) { return fades(home, 0, ECHO, .5f); }
    /** They know now. Neighbors looking out, a better lock, and he'd be a bloody idiot to go back this month. */
    public double guard(String home) { return fades(home, 2, GUARD, .4f); }
    private double[] mark(String home) { return marks.computeIfAbsent(home, h -> new double[]{-1, 0, -1}); }
    public void wary(String home) { mark(home)[2] = now(); }
    private double now() { return g.state.minutes; }
    /** From where he is, where he sleeps or where he hangs about, whichever's closest. They hit streets they walk down anyway. */
    private double beat(Npc n, Door d) { double k = Math.min(n.distTo(d.x, d.z), Math.hypot(n.homeX - d.x, n.homeZ - d.z)); return n.routine == null ? k : Math.min(k, Math.hypot(n.routine.postX - d.x, n.routine.postZ - d.z)); }
    /** Not a mate's, not his own, and he can get at it. Close beats rich, he can't see through walls. */
    public StorageBox target(Npc n) { return target(n, false); }
    /** dead: nobody in at all, for when time's being skipped and there's no knocking on anything. */
    private StorageBox target(Npc n, boolean dead) {
        StorageBox best = null; double least = REACH;
        for (StorageBox b : city.storage.all()) {
            var p = DevCity.placeOrNull(b.home); Door d = front(b.home); if (p == null || d == null || d.removed || b.owner == 0 || !b.body.exists() || b.mine(n) || !(g.actor(b.owner) instanceof Npc o) || o.watch() || city.storage.of(o) != b) continue;   // somebody lives there. An empty flat's an empty flat
            if (city.roles.sameFamily(n.id, o.id) || n.distTo(d.x, d.z) > 200) continue;
            boolean in = !empty(b, p, n); if (in && dead) continue;   // a light on, somebody moving about: he'd sooner have the one next door
            double far = beat(n, d) + 40 * g.roll(n.id * 97 + b.id, g.state.day()) + (in ? 45 : 0) - 60 * echo(b.home) + 90 * guard(b.home); if (far >= least || city.relations.of(n.id, o.id) >= .2f || outside(d, p) == null) continue;
            best = b; least = far;
        }
        return best;
    }
    private boolean police(float x, float z) { for (Npc c : g.npcs) if (c.watch() && c.alive && c.loaded && c.distTo(x, z) < 35) return true; return false; }
    /** How likely in this many game hours. Nought for nearly everybody, nearly always. */
    double chance(Npc n, double hours) {
        if (n.routine == null || n.routine.onShift(g.state.hourOfDay())) return 0;
        var in = city.roles.crew(n.id); if (in != null) return in.suspended || in.rank > 1 || !way(n).hour(g.state.hourOfDay()) || now() < quiet.getOrDefault(way(n), 0d) ? 0 : CREW * (1 + city.events.stickup.need(n)) * hours;   // the boss doesn't climb through windows
        boolean pro = trade(n); if (now() < quietTill || !pro && !city.events.stickup.desperate(n)) return 0;
        return (pro ? TRADE : SKINT * city.events.stickup.need(n)) * hours;
    }
    public void look() {
        double now = g.state.minutes; if (g.time < nextLook) return; nextLook = g.time + THINK;
        double hours = minute < 0 ? 0 : Math.clamp((now - minute) / 60, 0, 1); minute = now;
        doors(); peddle(false); int on = 0; for (Events.Run r : city.events.runs) if (r.kind.equals(KIND) && !r.done) on++; if (on > 1) return;
        for (Npc n : g.npcs) {
            if (!n.loaded || !fit(n)) continue; double c = chance(n, hours); if (c <= 0 || g.roll(n.id * 101, (long) now) >= c) continue;
            StorageBox b = target(n); if (b == null || police(n.x, n.z) || police(b.x, b.z)) continue; if (start(n, b) != null) return;   // coppers about? Another night
        }
    }
    /** Time's being skipped: same people, same reasons, and he really is stood at the box for it. Nobody's walked in, he checked. */
    public void skipped(double minutes) {
        double now = g.state.minutes; peddle(true);
        for (Npc n : g.npcs) {
            if (!n.loaded || !fit(n) || n.routine == null || n.routine.bedtime(g.state.hourOfDay()) || g.roll(n.id * 101, (long) now) >= chance(n, minutes / 60)) continue;
            StorageBox b = target(n, true); if (b == null) continue; Way w = way(n);
            hush(w); tried++; float x = n.x, y = n.y, z = n.z; float[] at = city.storage.stand(b); n.x = at[0]; n.y = b.body.floor; n.z = at[1];
            try { while (!city.storage.pick(n, b, g.time - 999, 1)) if (city.storage.at(b.body) == null || !b.body.exists()) break; int k = loot(n, b, w.haul); if (k > 0) { broke++; hit(b.home); } } finally { city.storage.letGo(n); n.x = x; n.y = y; n.z = z; }
            sell(n, null); return;
        }
    }
    private void hush(Way w) { quiet.put(w, now() + 1440); if (w == Way.NOBODY) quietTill = now() + QUIET; }
    private void hit(String home) { double[] m = mark(home); m[0] = now(); m[1]++; }
    /** Anybody walking past a front door that's hanging open. One of them's got a phone and nothing better to do. */
    private void doors() {
        ajar.keySet().removeIf(h -> { Door d = front(h); return d == null || d.removed || !d.open; });
        for (String h : List.copyOf(ajar.keySet())) {
            Door d = front(h); StorageBox b = city.storage.in(h); Belongings.Loss l = null; for (var x : city.life.belongings.losses) if (x.home.equals(h) && !x.reported) l = x;
            for (Npc o : g.npcs) {
                if (!o.loaded || !o.alive || o.asleep() || o.duty != null || o.distTo(d.x, d.z) > 8 || b != null && b.mine(o) || l != null && o.id == l.thief || city.roles.tight(o.id) || city.events.of(o) != null || g.roll(o.id * 107, (long) g.time) > .25 || !g.vox.sight(o.x, o.eyeY(), o.z, d.x, d.floor + 1.2f, d.z)) continue;
                String s = g.ai.fresh(o, "That door's wide open. Hello? Anybody home?", "Who leaves their front door like that?"); if (s != null) g.ai.reply(o, s);
                o.glance(g.time, d.x, d.z, 2.5f); doorsFound++; ajar.remove(h); shut(d); wary(h); if (l != null) { l.tellAt = g.time + 5; l.teller = o.id; }
                if (trace) System.out.printf(Locale.ROOT, "      (housebreak) %.1f %s finds the door open at %s%n", g.time, o.name, h); break;
            }
        }
    }
    /** Swings to and locks itself, like it does behind anybody else. */
    public static void shut(Door d) { d.relock = true; if (d.open) { d.autoOpened = true; d.autoCloseAt = 0; } else d.relock = false; }
    private boolean holding(Npc n) { for (Inventory inv : n.grids()) for (int i = 0; i < inv.size(); i++) { ItemStack s = inv.get(i); if (s != null && s.stolen && s.value() > 0) return true; } return false; }
    /** Couldn't shift it last night? He tries again. It used to sit in his coat till he died. */
    private void peddle(boolean skipped) {
        for (Npc h : g.npcs) if (h.alive && (h.role == Npc.Role.CONTACT || h.role == Npc.Role.FENCE || seniorish(h)) && holding(h)) movesOn(h, skipped);
        for (var l : List.copyOf(city.life.belongings.losses)) {
            if (!(g.actor(l.thief) instanceof Npc n) || !n.alive || now() < shift.getOrDefault(n.id, 0d) || now() - l.at < 240 || !fit(n) || !holding(n)) continue; shift.put(n.id, now() + 720);
            if (skipped) { sell(n, null); continue; }
            StorageBox b = city.storage.in(l.home); Npc f = fence(n); var p = DevCity.placeOrNull(l.home); Door d = front(l.home); float[] out = p == null || d == null ? null : outside(d, p); if (b == null || f == null || out == null || !n.loaded || n.distTo(f) > 150) continue;
            Run r = new Run(n, b, p, d, out); r.buyer = f; r.phase = "sell"; city.life.scenarios.interrupt(n); city.events.add(r); r.step("tries to shift it again"); return;
        }
    }
    private boolean seniorish(Npc n) { var m = city.roles.crew(n.id); return m != null && m.rank > 0; }
    private String pot(Npc n) { var m = city.roles.crew(n.id); String id = m == null ? null : "org:" + m.role.name().toLowerCase(Locale.ROOT); return id != null && city.ledger.has(id) ? id : null; }
    /** What the pot can spare and still have half of this morning's. */
    private long spare(String pot) { long day = g.state.day(), has = city.ledger.balance(pot); long[] m = pots.get(pot); if (m == null || m[0] != day) pots.put(pot, m = new long[]{day, has}); return Math.max(0, has - (m[1] + 1) / 2); }
    /** Off his hands and into something real: the crew's place if they've got one, else over the counter. Not while the player's stood watching either end of it. */
    private void movesOn(Npc h, boolean skipped) {
        if (now() < shift.getOrDefault(-h.id, 0d)) return; var at = DevCity.placeOrNull(city.pawn.store); if (at == null || !skipped && (h.distTo(g.player) < 40 || Math.hypot(at.cx() - g.player.x, at.cz() - g.player.z) < 40)) return; shift.put(-h.id, now() + 360);
        String pot = pot(h); var m = city.roles.crew(h.id);
        for (Inventory inv : h.grids()) for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.get(i); if (s == null || !s.stolen || s.value() <= 0) continue; boolean kept = false;
            if (m != null) for (var site : city.compounds.sites) { if (kept || site.op == null || site.op.operator != m.role) continue; for (Container c : site.stores) if (!kept && !c.removed && c.contents.canAdd(s)) { c.contents.add(inv.take(i, s.amount)); kept = true; } }
            if (!kept && city.pawn.consign(h, s, pot != null ? pot : dark.econ.Money.pocket(h.id)) == null) inv.set(i, null);
        }
    }
    /** The best of it, as much as he'll carry. Returns how many things. */
    private int loot(Npc n, StorageBox b, int most) { int k = 0; while (k < most && grab(n, b)) k++; return k; }
    private boolean grab(Npc n, StorageBox b) {
        int best = -1; for (int i = 0; i < b.contents.size(); i++) { ItemStack s = b.contents.get(i); if (s != null && s.def.value > 0 && (best < 0 || s.value() > b.contents.get(best).value())) best = i; }
        if (best < 0) return false; ItemStack s = b.contents.get(best).copyWhole(); if (city.storage.take(n, b, best, s.amount) != null) return false;
        gone += s.value(); city.life.belongings.gone(b, n, s, incident(n, b)); return true;
    }
    private long incident(Npc n, StorageBox b) { long id = 0; for (var in : city.enforcement.incidents.values()) if (in.truth() == n.id && g.state.minutes - in.minutes < 30 && (in.kind.equals("LOCKPICKING") || in.kind.equals("THEFT"))) { id = in.id; if (in.kind.equals("LOCKPICKING")) return id; } return id; }
    /** His own crew first, whoever's above him and about. Then somebody who doesn't ask. A third of what it's worth either way. */
    private Npc fence(Npc n) {
        String pot = pot(n); if (pot != null && spare(pot) > 0) { Npc up = null; float near = 1e9f; for (Npc o : g.npcs) if (o != n && o.alive && seniorish(o) && city.roles.sameFamily(n.id, o.id) && !g.law.inCustody(o) && !city.recovery.isDowned(o) && !o.asleep() && o.distTo(n) < near) { near = o.distTo(n); up = o; } if (up != null) return up; }
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && (o.role == Npc.Role.CONTACT || o.role == Npc.Role.FENCE) && !g.law.inCustody(o) && !city.recovery.isDowned(o) && !o.asleep()) return o; return null; }
    private long sell(Npc n, Npc to) {
        Npc f = to != null ? to : fence(n); long got = 0; String pot = f != null && city.roles.sameFamily(n.id, f.id) ? pot(n) : null; if (f == null) { kept++; return 0; }
        for (Inventory inv : n.grids()) for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.get(i); if (s == null || !s.stolen || s.value() <= 0) continue; long pay = Math.max(1, s.value() / 3); if (trace) System.out.printf(Locale.ROOT, "      (fence) %s offers %s: worth $%d, wants $%d, fence has $%d, room for it %b, %.1f m apart%n", n.name, s.def.name, s.value(), pay, pot != null ? spare(pot) : city.money.pocketOf(f.id), f.canStore(s), n.distTo(f));
            if ((pot != null ? spare(pot) : city.money.pocketOf(f.id)) < pay || !f.canStore(s)) continue;
            if (pot != null ? !city.ledger.transfer(pot, dark.econ.Money.pocket(n.id), pay, "bought something, no questions", city.ledger.newEvent()) : city.money.hand(f.id, n.id, pay, "bought something, no questions", city.ledger.newEvent()) < pay) continue; f.store(inv.take(i, s.amount)); got += pay; fetched += pay;
        }
        if (got > 0) { sold++; g.state.commit("StolenGoodsSold", n.id, f.id, rpg.world.Places.jurisdiction(n.x, n.z), 0, n.name + " gets $" + got + " from " + f.name); } else kept++; return got;
    }
    public Run start(Npc n, StorageBox b) {
        var p = DevCity.placeOrNull(b.home); Door d = front(b.home); if (p == null || d == null || b.mine(n)) return null; float[] out = outside(d, p);   // burgling his own flat, that's where the $0 came from if (out == null) return null;
        Run r = new Run(n, b, p, d, out); tried++; hush(r.way); city.life.scenarios.interrupt(n); city.events.add(r); r.bring(); r.pass();
        if (trace) System.out.printf(Locale.ROOT, "      (housebreak) %.1f %s (%s%s, $%d, hunger %.2f) tries %s, %.0f m off, %s%n", g.time, n.name + " [" + r.way + (r.mate == null ? "" : " with " + r.mate.name) + "]", Temperament.of(n), trade(n) ? ", for a living" : "", city.events.stickup.means(n), n.hunger, b.home, n.distTo(d.x, d.z), (b.locked ? "box locked" : "box left open"));
        return r;
    }

    public final class Run extends Events.Run {
        public final Npc n; public final StorageBox b; public final Door door; final DevCity.Place p; final float[] out; final float fromX, fromZ; public int took; public long paid; public Npc seenBy; double beat; public Npc buyer;
        public final Way way; public Npc mate; public int walked; private int raps; private boolean spoken, left, told; private final List<Furniture> pull = new ArrayList<>(); private rpg.item.ItemDef best;
        Run(Npc n, StorageBox b, DevCity.Place p, Door door, float[] out) { super(KIND, g.state.newEntityId(), false, g.time); this.n = n; this.b = b; this.p = p; this.door = door; this.out = out; fromX = n.x; fromZ = n.z; way = way(n); phase = "case"; }
        @Override public long npc() { return n.id; }
        @Override public boolean involves(Npc x) { return x == n || x == mate; }
        @Override public String detail() { return way + " " + n.name + " at " + b.home + ", " + took + " things"; }
        void go(float x, float y, float z, boolean run, String why) { n.duty = new Duty(Duty.Kind.EVENT, id, x, z, Float.NaN, run, g.time + 200, why); n.duty.y = y; n.duty.within = .4f; n.legs = null; n.hasGoalPos = false; n.nextThink = 0; }
        void say(Npc who, String... l) { String s = g.ai.fresh(who, l); if (s != null) g.ai.reply(who, s); }
        void step(String s) { if (trace) System.out.printf(Locale.ROOT, "      (housebreak) %.1f %s: %s | pockets: %s%n", g.time, n.name, s, pockets()); }
        private String pockets() { var l = new ArrayList<String>(); for (Inventory inv : n.grids()) for (int i = 0; i < inv.size(); i++) { ItemStack x = inv.get(i); if (x != null) l.add(x.amount + " " + x.def.name + (x.stolen ? "*" : "") + " $" + x.value()); } return String.join(", ", l); }
        private double down = -1;
        /** Up or down the street from the door, on the pavement. Falls back to the doorstep if there's a wall there. */
        private float[] street(int side) {
            float nx = out[0] - door.x, nz = out[1] - door.z, k = Math.max(.1f, (float) Math.hypot(nx, nz)); nx /= k; nz /= k;
            for (float far : new float[]{10, 7, 4}) { float x = out[0] + nx * 1.6f - nz * far * side, z = out[1] + nz * 1.6f + nx * far * side; if (g.vox.navigation.validPoint(x, rpg.world.Ground.at(x, z), z, q -> !q.locked) && DevCity.placeAt(x, z) == null) return new float[]{x, z}; }
            return out;
        }
        /** Past it once more. Third time's when you ought to be wondering about him. */
        void pass() { if (walked >= way.passes) { go(out[0], door.floor, out[1], false, "going to see if anybody's in"); phase("approach", g.time); return; } float[] s = street(walked % 2 == 0 ? 1 : -1); go(s[0], rpg.world.Ground.at(s[0], s[1]), s[1], false, "out for a walk"); phase = "case"; phaseAt = g.time; }
        /** Somebody from the same crew, near enough to be asked. Nobody about? He goes on his own. */
        void bring() { if (!way.mate) return; float near = 60; for (Npc o : g.npcs) if (o != n && o.loaded && o.distTo(n) < near && city.roles.sameFamily(n.id, o.id) && able(o)) { near = o.distTo(n); mate = o; }
            if (mate == null) return; city.life.scenarios.interrupt(mate); if (mate.goal == rpg.ai.Brain.Goal.SLEEP) mate.goal = rpg.ai.Brain.Goal.CITY; lookout(false); }   // Hoodie, they work nights and I only asked the ones who were up. First film, she's asleep standin' in the crosswalk. In this city
        /** Stood up the road pretending to wait for somebody. He's got one job. */
        private boolean lookout(boolean working) {
            if (mate == null) return false; if (!mate.alive || !mate.loaded || mate.fightTarget != 0 || mate.fearOf != 0 || mate.restraint != 0) { mate = null; return false; }
            float[] s = street(-1); if (mate.duty == null) { mate.duty = new Duty(Duty.Kind.EVENT, id, s[0], s[1], Float.NaN, false, g.time + 60, "waiting for somebody"); mate.duty.within = .8f; mate.nextThink = 0; } else if (mate.duty.incident == id) mate.duty.until = g.time + 60;
            if (!working || told) return false;
            for (Npc o : g.npcs) if (o != n && o != mate && o.alive && o.loaded && (b.mine(o) && !o.asleep() || o.watch()) && !inside(o, p, b.body.floor) && o.distTo(door.x, door.z) < 16 && o.distTo(mate) < 22 && g.vox.sight(mate.x, mate.eyeY(), mate.z, o.x, o.chestY(), o.z)) { told = true; warned++; say(mate, "Somebody's coming. Out, out!", "Move it! We got company!"); step(mate.name + " sees " + o.name + " coming"); return true; }
            return false;
        }
        /** Anybody up and about in there. They don't need to open it, a voice'll do. */
        private Actor answers() { for (Npc o : g.npcs) if (o != n && o != mate && o.alive && !o.asleep() && !city.consciousness.unconscious(o) && inside(o, p, b.body.floor)) return o; return g.player.alive && p.inside(g.player.x, g.player.z) && Math.abs(g.player.y - b.body.floor) < 2 ? g.player : null; }
        private int eyes() { int k = 0; for (Npc o : g.npcs) if (o != n && o != mate && o.loaded && o.alive && !o.asleep() && !city.roles.sameFamily(o.id, n.id) && o.distTo(n) < 14 && !p.inside(o.x, o.z) && g.vox.sight(o.x, o.eyeY(), o.z, n.x, n.chestY(), n.z)) k++; return k; }
        private double stirAt;
        /** Somebody asleep in there. Every second he's at it is another second to wake up in. */
        private void stir() {
            if (g.time < stirAt) return; stirAt = g.time + 1;
            for (Npc o : g.npcs) if (o != n && o.loaded && o.asleep() && b.mine(o) && inside(o, p, b.body.floor) && g.roll(o.id * 109, (long) g.time) < (way.mess ? .035 : .012)) { city.life.scenarios.interrupt(o); o.duty = new Duty(Duty.Kind.EVENT, 0, o.x, o.z, Float.NaN, false, g.time + 8, "heard something"); o.nextThink = 0; o.goal = rpg.ai.Brain.Goal.CITY; say(o, "Hello? Is somebody there?"); step("wakes " + o.name); return; }
        }
        /** Chris, nothing's kept in these yet, so he's pulling out empty drawers like a prat. Put something in them and he'll take it. */
        private void ransack() { for (var e : CityFixtures.FURNITURE.entrySet()) { Furniture f = e.getValue(); if (pull.size() < 2 && e.getKey().startsWith(p.id + "/") && f.exists() && f != b.body && !f.ajar() && Math.abs(f.floor - b.body.floor) < 2 && (f.kind == Furniture.Kind.DRESSER || f.kind == Furniture.Kind.WARDROBE || f.kind == Furniture.Kind.NIGHTSTAND || f.kind == Furniture.Kind.SIDEBOARD || f.kind == Furniture.Kind.CUPBOARD)) pull.add(f); } next(); }
        private float[] by(Furniture f) { float[] o = f.front(); return new float[]{f.x + o[0] * .95f, f.z + o[1] * .95f}; }
        private void next() { beat = 0; if (pull.isEmpty()) { leave(false); return; } float[] s = by(pull.getFirst()); go(s[0], b.body.floor, s[1], false, "going through the drawers"); phase = "ransack"; phaseAt = g.time; }
        /** How he leaves the door says who it was, if you know what you're looking at. */
        private void doorway() {
            left = true; if (door.removed || took == 0 && spoken) return; if (way.mess) { door.relock = door.autoOpened = false; if (!door.open) door.setOpen(g, true, n, 0); ajar.put(b.home, now()); step("leaves the door hanging open"); }
            else if (way.tidy) { if (door.open) shut(door); else door.setLocked(g, true); step("locks up after himself"); }
        }
        /** Where the lock really is on that box, and close enough to get your hands on it. He used to pick the air in front. */
        private float[] lock() { return city.storage.lockAt(b); }
        /** The last half a step, right up against it. True when he's there or it won't get any better. */
        private boolean closeUp(float dt) {
            float[] l = lock();
            // came over the bed and he's stood on the bloody box. Off it first, then down to work
            if (n.y - b.body.floor > .25f && g.time - phaseAt < 5) { float[] f = b.body.front(); city.life.quarrels.pace(n, f[0], f[1], 1, 1.3f, dt); if (g.time - phaseAt > .5) down = g.time; return false; }
            float dx = l[3] - n.x, dz = l[4] - n.z, d = (float) Math.hypot(dx, dz); n.wantYaw = (float) Math.atan2(n.x - b.x, n.z - b.z);
            if (d < .06f || g.time - Math.max(phaseAt, down) > 2) return true; city.life.quarrels.pace(n, dx / d, dz / d, d, 1.1f, dt); return false;
        }
        /** Hands off the lock, whichever one it was. */
        private void hands() { city.storage.letGo(n); }
        @Override protected void end(String how) { if (done) return; super.end(how); hands(); n.inHand = null; if (buyer != null && buyer.duty != null && buyer.duty.incident == id) { buyer.duty = null; buyer.nextThink = 0; } if (mate != null && mate.duty != null && mate.duty.incident == id) { mate.duty = null; mate.nextThink = 0; } if (n.duty != null && n.duty.incident == id && n.duty.kind == Duty.Kind.EVENT) { n.duty = null; n.nextThink = 0; } step("over: " + how + ", " + took + " things, $" + paid); }
        private void leave(boolean run) { hands(); n.inHand = best; go(fromX, Float.NaN, fromZ, run, run ? "running for it" : "walking off like nothing happened"); phase(run ? "flee" : "leave", g.time); }
        private boolean at(float x, float z, float r) { return Math.hypot(n.x - x, n.z - z) < r && Math.hypot(n.vx, n.vz) < .4; }

        @Override public void update(float dt) {
            if (!n.alive || !n.loaded || city.recovery.isDowned(n) || city.consciousness.unconscious(n)) { end("stopped"); return; }
            if (g.law.inCustody(n) || n.restraint != 0) { end("caught"); return; }
            boolean job = !phase.equals("leave") && !phase.equals("flee") && !phase.equals("sell"), in = inside(n, p, b.body.floor); double t = g.time - phaseAt;
            if (n.fightTarget != 0 || n.ragdoll != 0) { hands(); if (g.time - startedAt > 240) end("fighting"); return; }
            if (seenBy != null && city.life.quarrels.in(n)) return;   // he's busy explaining himself
            boolean working = job && !phase.equals("case") && !phase.equals("approach"); if (lookout(working)) { leave(true); return; } if (working && in) stir();
            if (job) { Npc who = walkedIn(in); if (who != null) { caught(who); return; } if (Robbery.officerNear(g, n, 16) != null && !in) { step("a cop"); leave(false); return; } }
            if (n.duty == null && !phase.equals("knock") && !phase.equals("door") && !phase.equals("close") && !phase.equals("box") && !phase.equals("take")) { if (job || t > 60) { end("something came up"); return; } leave(phase.equals("flee")); }
            switch (phase) {
                case "case" -> { if (n.distTo(door.x, door.z) < 9 && g.time > beat) { beat = g.time + 2.5; n.glance(g.time, door.x, door.z, 1.3f); } if (at(n.duty.x, n.duty.z, 1) || t > 90) { walked++; step("walks past, " + walked + " of " + way.passes); pass(); } }
                case "knock" -> {
                    stay(); n.wantYaw = (float) Math.atan2(n.x - door.x, n.z - door.z);
                    if (raps < 3 && t >= Actor.Entry.KNOCK.contact + raps * dark.law.Breaches.RAP) { raps++; door.rapAt = g.time; if (g.sfx != null) g.sfx.play("heavyhit", door.x, door.floor + 1.2f, door.z, .3f); }
                    Actor who = raps < 3 || t < 3 ? null : answers();
                    if (who != null && !spoken) { spoken = true; answered++; beat = g.time + 1.8; if (who instanceof Npc o) say(o, "Yeah? Who is it?", "Who's there?"); step((who == g.player ? "the player" : who.name) + " is in"); return; }
                    if (spoken) { if (g.time < beat) return; say(n, "Wrong house. My mistake.", "Sorry, wrong door."); leave(false); return; }
                    if (t < Actor.Entry.KNOCK.end + 2) return; phase("door", g.time); step(door.locked ? "nobody answers, at the lock" : "nobody answers, and it's not even locked"); if (door.locked) g.law.crime(n, "LOCKPICKING", b.owner, 0, null, g.state.newRequestId());
                }
                case "ransack" -> {
                    Furniture f = pull.getFirst(); float[] s = by(f); if (beat == 0 && !at(s[0], s[1], .8f)) { if (t > 12) { pull.removeFirst(); next(); } return; }
                    if (beat == 0) { beat = g.time + 1.7; n.wantYaw = (float) Math.atan2(n.x - f.x, n.z - f.z); city.smart.hands(n, f); f.open(g.time, true); step("goes through the " + f.name.toLowerCase(Locale.ROOT)); return; }
                    if (g.time < beat) return; pull.removeFirst(); next();
                }
                case "approach" -> {
                    if (at(out[0], out[1], .8f)) { if (eyes() > 2) { step("too many people about"); leave(false); return; } phase("knock", g.time); n.enter(g.time, Actor.Entry.KNOCK, door.x + (n.x - door.x) * .15f, door.floor + 1.35f, door.z + (n.z - door.z) * .15f); }
                    else if (t > 150) end("never got there");
                }
                case "door" -> {
                    if (n.distTo(door.x, door.z) > 2.2f) { n.tending = 0; end("moved off the door"); return; }
                    stay(); if (door.locked && !Burglary.pickLock(g, n, door, phaseAt, seconds())) return;
                    n.tending = 0; float[] s = city.storage.stand(b); go(s[0], b.body.floor, s[1], false, "looking for something worth having"); phase("inside", g.time);
                }
                case "inside" -> { float[] s = city.storage.stand(b); if (at(s[0], s[1], .7f)) { phase("close", g.time); } else if (t > 45) { step("couldn't find a way to it"); leave(false); } }
                case "close" -> { stay(); if (closeUp(dt)) { phase("box", g.time); step(b.locked ? "down at the lock" : "the box is open"); } }
                case "box" -> {
                    stay(); if (!b.body.exists()) { leave(false); return; }
                    if (!city.storage.pick(n, b, phaseAt, seconds())) { if (t > seconds() + 5) leave(false); return; } city.storage.open(n, b); beat = g.time + 1; phase("take", g.time);
                }
                case "take" -> {
                    if (g.time < beat) return; beat = g.time + .9;
                    if (took < way.haul && grab(n, b)) { took++; if (best == null) best = carried(); n.inHand = best; if (took == 1) hit(b.home); float[] l = lock(); String what = city.life.belongings.losses.getLast().what; n.reach(g.time, rpg.actor.Actor.Reach.PICKUP, l[0], l[1] + .05f, l[2]); step("takes something (" + what + " first)"); return; }
                    if (took > 0) broke++; else if (n.speech == null) say(n, "Nothing. All that for nothing."); if (way.mess) { city.storage.leaveOpen(b); ransack(); } else leave(false);
                }
                case "leave", "flee" -> {
                    if (!in && !left) doorway(); if (in || t < 6 && !at(fromX, fromZ, 2)) return;
                    if (!at(fromX, fromZ, 2.5f) && t < 90) return; away++;
                    buyer = took > 0 && phase.equals("leave") ? fence(n) : null; step(buyer == null ? "nobody to sell to" : String.format(Locale.ROOT, "off to %s, %.0f m, $%d on them", buyer.name, n.distTo(buyer), city.money.pocketOf(buyer.id))); if (buyer == null) { if (took > 0) kept++; end(took > 0 ? "got away with it" : "left with nothing"); return; } phase("sell", g.time);
                }
                case "sell" -> {
                    if (!buyer.alive || !buyer.loaded || t > 150) { step(String.format(Locale.ROOT, "no sale: %s alive %b, loaded %b, %.1f m off after %.0f s", buyer.name, buyer.alive, buyer.loaded, n.distTo(buyer), t)); kept++; end("kept it"); return; }
                    // Hoodie, nobody told the Don to wait. Kid walked behind him past the precinct with the gold out, same speed, all night. He got a phone call this time
                    if (buyer.duty == null && buyer.working == null && !buyer.asleep() && city.events.of(buyer) == null) { buyer.duty = new Duty(Duty.Kind.EVENT, id, buyer.x, buyer.z, Float.NaN, false, g.time + 60, "waiting on somebody"); buyer.duty.within = 1.2f; buyer.nextThink = 0; } else if (buyer.duty != null && buyer.duty.incident == id) buyer.duty.until = g.time + 60;
                    float dx = n.x - buyer.x, dz = n.z - buyer.z, d = Math.max(.1f, (float) Math.hypot(dx, dz)), x = buyer.x + dx / d * 1.2f, z = buyer.z + dz / d * 1.2f;
                    if (n.duty == null || Math.hypot(n.duty.x - x, n.duty.z - z) > .8) go(x, buyer.y, z, false, "going to see somebody about something");
                    if (d > 1.9f) return; n.wantYaw = (float) Math.atan2(n.x - buyer.x, n.z - buyer.z); paid = sell(n, buyer);
                    if (paid > 0) { float mx = (n.x + buyer.x) / 2, mz = (n.z + buyer.z) / 2; n.reach(g.time, rpg.actor.Actor.Reach.CASH, mx, n.y + 1.05f, mz); buyer.reach(g.time + .2, rpg.actor.Actor.Reach.CASH, mx, n.y + 1.05f, mz); say(n, "It's clean. Don't ask.", "Got something for you."); if (mate != null && mate.alive) city.money.hand(n.id, mate.id, paid / 2, "his half", city.ledger.newEvent()); }
                    end(paid > 0 ? "sold it" : "kept it");
                }
                default -> { }
            }
        }
        private rpg.item.ItemDef carried() { rpg.item.ItemDef d = null; int most = 0; for (Inventory inv : n.grids()) for (int i = 0; i < inv.size(); i++) { ItemStack s = inv.get(i); if (s != null && s.stolen && s.value() > most) { most = s.value(); d = s.def; } } return d; }
        /** Somebody cleared his errand while he was on his knees. He stays put. */
        private void stay() { if (n.duty == null) go(n.x, n.y, n.z, false, "at a lock"); n.duty.until = g.time + 60; }
        /** With the picks it's quick. With a butter knife it isn't. */
        private float seconds() { return dark.property.Storage.PICK_SECONDS * (trade(n) ? 1 : 1.7f) * (float) (1 + .8 * guard(b.home)); }
        private Npc walkedIn(boolean in) {
            if (!in && !phase.equals("door")) return null;
            for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && !o.asleep() && o.distTo(n) < 9 && b.mine(o) && (inside(o, p, b.body.floor) || o.distTo(door.x, door.z) < 4) && g.vox.sight(o.x, o.eyeY(), o.z, n.x, n.chestY(), n.z)) return o;
            return null;
        }
        /** Home early. What happens next is up to who's just walked in. */
        private void caught(Npc o) {
            seenBy = o; caught++; hands(); Temperament t = Temperament.of(o); city.life.scenarios.interrupt(o); city.relations.nudge(o.id, n.id, -.5f, "found them in their home"); city.life.motives.feel(o, n.id, dark.ai.Motives.Impact.MEDIUM_HIGH, 1, 1);
            Belongings.Loss l = city.life.belongings.loss(b.home); if (l == null) { long i = incident(n, b); if (i != 0) { l = new Belongings.Loss(b.home, b.owner, n.id, g.state.minutes); l.incident = i; l.what = "lock"; city.life.belongings.losses.add(l); } } if (l != null) city.life.belongings.caught(l, o);
            boolean squares = t.flee(o) < .45f && (t.objective == Temperament.Objective.CONFRONT || t.objective == Temperament.Objective.DEFEND || t.fight(o) >= .35f); step(o.name + " (" + t + ") walks in, " + (squares ? "goes for him" : "gets out"));
            n.duty = null; if (o.duty != null && o.duty.kind == Duty.Kind.EVENT) o.duty = null;
            if (squares) { city.life.quarrels.start(o, n, Quarrels.Why.BREAK_IN); phase("leave", g.time); return; }
            say(o, "Oh my God. There's somebody in here!", "Take it! Take whatever you want!"); g.ai.scare(o, n); say(n, "Shit!"); leave(true);
        }
    }
    void forget() { nextLook = 0; minute = -1; marks.clear(); ajar.clear(); quiet.clear(); shift.clear(); pots.clear(); quietTill = 0; }
    /** Whoever was halfway in when you saved gets to go home. What's in his coat's still in his coat, and he'll try and sell it. */
    Map<String, Object> save() {
        var m = new LinkedHashMap<String, Object>(); m.put("quiet", quietTill); var k = new LinkedHashMap<String, Object>(); marks.forEach((h, v) -> k.put(h, List.of(v[0], v[1], v[2]))); m.put("marks", k); m.put("ajar", new LinkedHashMap<>(ajar));
        var q = new LinkedHashMap<String, Object>(); quiet.forEach((w, v) -> q.put(w.name(), v)); m.put("crews", q); return m;
    }
    void load(Object o) {
        forget(); if (!(o instanceof Map<?, ?> m)) return; quietTill = m.get("quiet") instanceof Number v ? v.doubleValue() : 0;
        if (m.get("marks") instanceof Map<?, ?> k) k.forEach((h, v) -> { var l = (List<?>) v; marks.put(String.valueOf(h), new double[]{((Number) l.get(0)).doubleValue(), ((Number) l.get(1)).doubleValue(), ((Number) l.get(2)).doubleValue()}); });
        if (m.get("ajar") instanceof Map<?, ?> k) k.forEach((h, v) -> ajar.put(String.valueOf(h), ((Number) v).doubleValue())); if (m.get("crews") instanceof Map<?, ?> k) k.forEach((w, v) -> quiet.put(Way.valueOf(String.valueOf(w)), ((Number) v).doubleValue()));
    }
}
