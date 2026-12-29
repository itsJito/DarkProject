package dark.role;

import dark.City;
import dark.ai.Residents;
import dark.econ.Drug;
import dark.econ.Money;
import dark.klasp.Social;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.Container;

/**
 * Whoever works the pavement outside a crew's building. He asks people walking past. Some buy, most don't, and some of
 * those go straight on the phone about it. What he sells came out of the crates inside and he has to go in for more.
 */
public final class StreetSales {
    public enum Step { IDLE, COMING, APPROACH, PITCH, ANSWER, DEAL, PART, RESTOCK }
    /** How far he'll go for a customer, how near a uniform shuts him up, how far a pitch carries (m). */
    static final float REACH = 20, SHY = 18, OVERHEAR = 6, HAIL = 9;
    /** What he'll have on him. Any more and it's a worse night if he's searched. */
    static final int CARRY = 2;
    /** What he keeps for change. The rest goes in the pot every time he's inside ($). */
    static final long FLOAT = 40;

    public static final class Seller {
        public final String site; public final long id;
        public Step step = Step.IDLE; public double since, ready; public long mark; public String item; boolean yes; long lastSeen;
        public int asked, sold, refused, trips; public long takings; double visit = -1, hot = -1; boolean came; public String nerve = "";
        Seller(String site, long id) { this.site = site; this.id = id; }
    }
    private final Rpg g; private final City city;
    public final Map<String, Seller> sellers = new LinkedHashMap<>();
    /** Who's been asked, and which day. Nobody gets it twice. */
    private final Map<Long, Integer> asked = new HashMap<>();
    public final List<String> log = new ArrayList<>();
    private double next;

    public StreetSales(Rpg g, City city) { this.g = g; this.city = city; }
    private int day() { return (int) (g.state.minutes / 1440); }
    private void note(String s) { log.add(String.format("%.1f %s", g.time, s)); if (log.size() > 200) log.removeFirst(); }
    /** Hands up on the corner, waiting to be fetched. */
    public boolean gaveUp(Npc n) { if (n.handsUpUntil <= g.time) return false; Seller s = of(n.id); return s != null && s.hot >= 0 && s.nerve.equals("gave up"); }
    public Seller of(long id) { for (Seller s : sellers.values()) if (s.id == id) return s; return null; }
    private Compounds.Site site(Seller s) { for (var q : city.compounds.sites) if (q.id.equals(s.site)) return q; return null; }

    public void update() {
        if (g.time < next) return;
        next = g.time + .2;
        // Hoodie: Marcus kept selling Kinfolk product outside the Yakuza's front door. New owners, new corner
        sellers.values().removeIf(s -> s.mark == 0 && site(s) != null && site(s).op != null && !runs(site(s), s.id));
        for (var site : city.compounds.sites) if (site.op != null && !sellers.containsKey(site.id)) {
            String key = city.compounds.sellerAt(site.id); Long id = key == null ? null : Residents.IDS.get(key);
            if (id != null && runs(site, id)) sellers.put(site.id, new Seller(site.id, id));
        }
        for (Seller s : sellers.values()) work(s);
    }

    private boolean runs(Compounds.Site s, long who) { var m = city.roles.crew(who); return m != null && s.op.life != Compounds.Life.WITHDRAWN && m.role == s.op.operator; }
    private void step(Seller s, Step to) { s.step = to; s.since = g.time; }
    /** Drop it, whatever it was. */
    private void off(Seller s, Npc n, double rest) {
        if (n != null && ours(n)) { n.duty = null; n.nextThink = 0; }
        if (g.actor(s.mark) instanceof Npc m && ours(m)) { m.duty = null; m.nextThink = 0; }
        s.mark = 0; s.ready = g.time + rest; step(s, Step.IDLE);
    }
    private boolean ours(Npc n) { return n.duty != null && n.duty.kind == Duty.Kind.EVENT && n.duty.why.startsWith("corner: "); }
    private void go(Npc n, float x, float z, float yaw, String why, double secs, float within) {
        if (ours(n) && n.duty.why.equals("corner: " + why) && Math.hypot(n.duty.x - x, n.duty.z - z) < .8) { n.duty.until = g.time + secs; n.duty.faceYaw = yaw; return; }
        n.duty = new Duty(Duty.Kind.EVENT, n.id, x, z, yaw, false, g.time + secs, "corner: " + why); n.duty.within = within; n.nextThink = 0;
    }
    /** Towards him or away from him: 1 is walking right at him. */
    private static double going(Npc o, Npc n) { double v = Math.hypot(o.vx, o.vz), d = o.distTo(n); return v < .3 || d < .1 ? 0 : (o.vx * (n.x - o.x) + o.vz * (n.z - o.z)) / (v * d); }
    private static float at(Actor a, Actor b) { return (float) Math.atan2(-(b.x - a.x), -(b.z - a.z)); }
    private boolean free(Npc n) { return n.alive && n.loaded && !n.asleep() && n.ragdoll == 0 && n.fightTarget == 0 && n.fearOf == 0 && !n.reacting && n.restraint == 0 && !city.recovery.isDowned(n) && !g.law.inCustody(n); }
    /** Can he see a uniform that's near enough to matter. */
    private Npc copper(Npc n) { for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && o.distTo(n) < SHY && g.ai.canSee(n, o)) return o; return null; }

    /** How far off he clocks a team with rifles, and how long he stays gone (s). */
    static final float VANS = 42; static final double GONE = 180;
    /** Rifles coming up the road. The house gets a shout, then he does whatever somebody like him does. */
    private boolean heat(Seller s, Npc n, Compounds.Site site) {
        if (s.hot >= 0) {
            if (g.time - s.hot > GONE && !city.narcotics.closing(s.site)) { s.hot = -1; s.nerve = ""; return false; }
            // no wandering back to work with the street full of them
            if (free(n) && n.duty == null && !city.apprehension.cases.containsKey(n.id)) leg(s, n);
            return true;
        }
        if (!free(n) || !city.narcotics.closing(s.site) || city.apprehension.cases.containsKey(n.id)) return false;
        Npc saw = null; for (Npc o : g.npcs) if (o.alive && o.loaded && o.distTo(n) < VANS && dark.law.Command.force(g, o) == dark.law.Command.Force.SWAT && g.ai.canSee(n, o)) { saw = o; break; }
        if (saw == null && !(city.raids.now != null && city.raids.now.blown && n.distTo(site.cx(), site.cz()) < VANS)) return false;
        off(s, n, GONE); s.hot = g.time; n.speechUntil = g.time - 1;
        g.ai.say(n, say(n, "Twelve! Twelve! They comin' in!", "Ay! SWAT outside! Dump that shit!", "Twelve comin' heavy, get up!"));
        if (n.distTo(site.cx(), site.cz()) < 30) city.narcotics.warned(s.site);
        var w = dark.social.Ways.of(n); s.nerve = w.give() > w.run() && w.give() > w.stand() ? "gave up" : w.stand() > w.run() ? "stood there" : "ran";
        note(n.name + " saw them coming, shouted, " + s.nerve); leg(s, n); return true;
    }
    private void leg(Seller s, Npc n) {
        // Todd: "gave up" used to be a word in a log. He stood there strapped with his arms down and shot a copper in the back
        if (s.nerve.equals("gave up")) {
            n.handsUpUntil = g.time + 30;
            var gun = n.eq.get(rpg.item.ItemDef.Slot.MAIN);
            if (gun != null && !n.sheathed && dark.item.CityItems.firearm(gun.def)) { n.eq.set(rpg.item.ItemDef.Slot.MAIN, null); n.cs.aim = 0; g.objects.dropFrom(n, gun, 1f); n.sheathed = true; n.sheatheAt = g.time; }
        }
        if (!s.nerve.equals("ran")) { n.duty = new Duty(Duty.Kind.EVENT, n.id, n.x, n.z, Float.NaN, false, g.time + 30, s.nerve.equals("gave up") ? "hands where they can see them" : "not going anywhere"); n.nextThink = 0; return; }
        float cx = 0, cz = 0; int k = 0; for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && o.distTo(n) < 60) { cx += o.x; cz += o.z; k++; }
        float dx = k == 0 ? 1 : n.x - cx / k, dz = k == 0 ? 0 : n.z - cz / k, d = Math.max(.1f, (float) Math.hypot(dx, dz));
        float[] q = city.apprehension.searchPoint(n.x + dx / d * 45, n.z + dz / d * 45);
        n.duty = new Duty(Duty.Kind.EVENT, n.id, q[0], q[1], Float.NaN, true, g.time + 40, "getting off the block"); n.nextThink = 0;
    }

    private void work(Seller s) {
        var site = site(s);
        if (!(g.actor(s.id) instanceof Npc n) || site == null || site.op == null) return;
        if (heat(s, n, site)) return;
        boolean open = site.op.life == Compounds.Life.OPERATING && site.op.mood == Compounds.Mood.ROUTINE;
        if (!free(n) || !open || n.routine == null || !n.routine.onShift(g.state.hourOfDay()) || n.duty != null && !ours(n)) { if (s.step != Step.IDLE) off(s, n, 10); return; }
        Npc cop = copper(n);
        if (cop != null && s.step != Step.IDLE && s.step != Step.RESTOCK) {
            if (s.step != Step.PART && n.speech == null) g.ai.say(n, say(n, "Twelve. Keep it movin', we ain't talkin'.", "Hol' up. Not right now.", "Act like you know me and walk."));
            note("pulled it, police about"); off(s, n, 20); return;
        }
        Npc m = g.actor(s.mark) instanceof Npc q ? q : null;
        double t = g.time - s.since;
        if (s.step.ordinal() >= Step.COMING.ordinal() && s.step.ordinal() <= Step.DEAL.ordinal() && (m == null || !free(m) || m.duty != null && !ours(m))) { off(s, n, 6); return; }
        switch (s.step) {
            case IDLE -> {
                if (g.time < s.ready || cop != null) return;
                float px = n.routine.postX, pz = n.routine.postZ;
                if (n.distTo(px, pz) > REACH) return;   // still on his way in
                if (held(n) == null) { if (source(site) != null) step(s, Step.RESTOCK); return; }
                Npc best = null; double bd = REACH;
                for (Npc o : g.npcs) { double d = o.distTo(n); if (d >= REACH || Math.hypot(o.x - px, o.z - pz) >= REACH) continue; if (going(o, n) < -.3) d += 8; if (d < bd && worth(n, o)) { bd = d; best = o; } }   // chasing somebody's back down the road is no way to make a living
                if (best == null) {
                    if (s.visit < 0) s.visit = g.time + 12 + g.roll(n.id, s.asked * 3L + s.sold) * 25;
                    if (g.time < s.visit) return;
                    s.visit = -1; Npc c = customer(n);
                    if (c == null) note("nobody about with the habit and the money");
                    if (c != null) { note(c.name + String.format(" is on the way, %.0f m", c.distTo(n))); s.mark = c.id; s.came = true; asked.put(c.id, day()); if (c.seatFurniture != 0) g.ai.brain().seating.stand(c); step(s, Step.COMING); }
                    return;
                }
                s.came = false; s.mark = best.id; asked.put(best.id, day()); step(s, Step.APPROACH);
            }
            case COMING -> {
                // he knows where to come. nobody had to chase him
                double d = n.distTo(m);
                if (t > 150) { note(m.name + " never showed"); off(s, n, 4); return; }
                float k = (float) (1.35 / Math.max(1.35, d));
                go(m, n.x + (m.x - n.x) * k, n.z + (m.z - n.z) * k, at(m, n), "going to see a man", 30, .5f);
                if (d < 7) { look(n, null); n.lookAt = m.id; n.lookUntil = g.time + 1; n.wantYaw = at(n, m); }
                if (d > 1.9) return;
                ItemStack it = held(n); if (it == null || city.money.pocketOf(m.id) < price(it.def)) { off(s, n, 4); return; }
                s.item = it.def.id; s.yes = true; note(m.name + " came to him");
                g.ai.reply(m, regular(m) ? line(m, "Same as last time.", "You still got some?", "Just the one today.") : line(m, "Somebody said you're the one to ask.", "You holding?", "I heard you could help me out."));
                g.ai.say(n, regular(m) ? say(n, "There go my people. I got you.", "Knew I'd see you today.") : say(n, "Who sent you? ...Aight, you cool.", "Keep it low. I got you."));
                step(s, Step.DEAL);
            }
            case APPROACH -> {
                if (t > 16 || Math.hypot(n.x - n.routine.postX, n.z - n.routine.postZ) > REACH + 8) { off(s, n, 4); return; }
                double d = n.distTo(m);
                if (d < HAIL && !ours(m) && g.ai.canSee(n, m)) {
                    // they stop because somebody spoke to them, not because a script grabbed their ankles
                    g.ai.say(n, say(n, "Ay, lemme holla at you right quick.", "Yo, you good? C'mere a sec.", "Ay, hol' up, hol' up."));
                    go(m, m.x, m.z, at(m, n), "stopped by somebody", 12, .8f);
                }
                if (ours(m)) { m.lookAt = n.id; m.lookUntil = g.time + 1; m.wantYaw = at(m, n); }
                if (d < 1.75) { step(s, Step.PITCH); return; }
                float k = (float) (1.35 / Math.max(1.35, d));
                go(n, m.x + (n.x - m.x) * k, m.z + (n.z - m.z) * k, at(n, m), "walking up to somebody", 8, .35f);
            }
            case PITCH -> {
                look(n, m);
                if (t < .5) return;
                ItemStack it = held(n); if (it == null) { off(s, n, 4); return; }
                s.item = it.def.id; s.asked++;
                g.ai.say(n, pitch(n, m, it.def)); g.state.commit("DrugOffer", n.id, m.id, DevCity.CITY, 0, it.def.name + " offered to " + m.name);
                s.yes = buys(m) && city.money.pocketOf(m.id) >= price(it.def); note(n.name + " offered " + m.name + " " + it.def.name); step(s, Step.ANSWER);
            }
            case ANSWER -> {
                look(n, m);
                if (t < 2.3) return;
                if (s.yes) { g.ai.reply(m, regular(m) ? line(m, "The usual.", "Yeah. Same as last time.", "Just the one today.") : line(m, "Yeah, alright. Quick.", "How much? ...Fine.", "Not out here. Okay, okay, here.")); step(s, Step.DEAL); return; }
                refuse(s, n, m); step(s, Step.PART);
            }
            case DEAL -> {
                look(n, m);
                if (t < (s.came ? 2.6 : 1.4)) return;
                if (!deal(s, n, m)) { off(s, n, 6); return; }
                step(s, Step.PART);
            }
            case PART -> {
                if (city.smart.exchange.on(n)) return;
                if (t < 1.6) { if (m != null) look(n, m); return; }
                if (!s.yes && n.speech == null) g.ai.say(n, say(n, "Aight, no pressure. You ain't seen me.", "You ain't gotta be all like that.", "Say less. Have a blessed one."));
                s.lastSeen = s.mark; off(s, n, 9 + g.roll(n.id, s.asked) * 14);
            }
            case RESTOCK -> {
                Container c = source(site);
                if (c == null || t > 60) { off(s, n, 60); return; }
                go(n, c.x, c.z, at(n.x, n.z, c.x, c.z), "going in for more", 20, 1.5f);
                if (n.distTo(c.x, c.z) > 1.9 || Math.abs(n.y - c.y) > 2) return;
                n.grab(g.time, c.x, c.y + .4f, c.z);
                for (int i = 0; i < c.contents.size() && count(n) < CARRY; i++) {
                    ItemStack it = c.contents.get(i);
                    while (it != null && Drug.of(it.def) != null && street(it.def) && it.amount > 0 && count(n) < CARRY) {
                        ItemStack one = it.copy(1);
                        if (!n.store(one)) break;
                        if (--it.amount <= 0) { c.contents.set(i, null); it = null; }
                    }
                }
                long over = city.money.pocketOf(n.id) - FLOAT;
                if (s.takings > 0 && over > 0) { long in = Math.min(over, s.takings); if (city.ledger.transfer(Money.pocket(n.id), "org:" + site.op.operator.name().toLowerCase(Locale.ROOT), in, "street takings", city.ledger.newEvent())) s.takings -= in; }
                s.trips++; note(n.name + " went in for more, " + count(n) + " on him"); city.narcotics.fetched(n, site);
                off(s, n, 4);
            }
        }
    }
    private static float at(float x, float z, float tx, float tz) { return (float) Math.atan2(-(tx - x), -(tz - z)); }
    private void look(Npc n, Npc m) {
        if (m == null) { go(n, n.x, n.z, n.yaw, "talking business", 6, 1); return; }
        n.wantYaw = at(n, m); m.wantYaw = at(m, n); n.lookAt = m.id; m.lookAt = n.id; n.lookUntil = m.lookUntil = g.time + 1;
        go(n, n.x, n.z, at(n, m), "talking business", 6, 1); go(m, m.x, m.z, at(m, n), "stopped by somebody", 6, 1);
    }

    // ------------------------------------------------------------------ who gets asked
    private boolean worth(Npc n, Npc o) {
        if (o == n || !free(o) || o.watch() || o.soldier || o.dummy || o.duty != null || o.hunt != null || o.companionOf != 0 || asked.getOrDefault(o.id, -1) == day()) return false;
        if (city.roles.tight(o.id) || city.ems.out(o) || o.goal == rpg.ai.Brain.Goal.REPORT_CRIME || o.goal == rpg.ai.Brain.Goal.FLEE || o == city.klasp.locked || Math.abs(o.y - n.y) > 1.5) return false;
        // he works the street. people sat in their own front room are not a market
        for (int y = (int) o.y + 2; y < o.y + 9; y++) if (g.vox.solid((int) Math.floor(o.x), y, (int) Math.floor(o.z))) return false;
        return g.ai.canSee(n, o);
    }
    /** Somebody with the habit, the money and nothing on this hour. */
    private Npc customer(Npc n) {
        Npc best = null; double bd = 130, h = g.state.hourOfDay();
        for (Npc o : g.npcs) {
            double d = o.distTo(n); if (d > bd || !free(o) || o.routine == null || o.routine.working(h) || o.watch() || o.soldier || o.dummy || o.duty != null || o.hunt != null || o.companionOf != 0) continue;
            if (asked.getOrDefault(o.id, -1) == day() || city.roles.tight(o.id) || city.ems.out(o) || o == city.klasp.locked || !buys(o) || city.money.pocketOf(o.id) < price(held(n).def)) continue;
            bd = d; best = o;
        }
        return best;
    }
    /** Theirs for life. A regular's a regular. */
    private boolean buys(Npc m) {
        double p = switch (Social.temper(m)) { case OFFICIAL -> 0; case HOTHEADED -> .34; case WARM -> .2; case CALM -> .22; case TIMID -> .1; default -> .28; };
        return g.roll(m.id, 0xD0BEL) < p;
    }
    private final Set<Long> regulars = new HashSet<>();
    private boolean regular(Npc m) { return regulars.contains(m.id); }
    static boolean street(ItemDef d) { return d.id.equals("package_a") || d.id.equals("package_b"); }
    long price(ItemDef d) { var q = city.market.commodities.get(d.id); return q == null ? 0 : q.reference(); }
    private ItemStack held(Npc n) { for (ItemStack i : n.inv.stacks()) if (i != null && Drug.of(i.def) != null && street(i.def)) return i; return null; }
    private int count(Npc n) { int k = 0; for (ItemStack i : n.inv.stacks()) if (i != null && Drug.of(i.def) != null && street(i.def)) k += i.amount; return k; }
    private Container source(Compounds.Site site) { for (Container c : site.stores) if (!c.removed) for (ItemStack i : c.contents.stacks()) if (i != null && Drug.of(i.def) != null && street(i.def)) return c; return null; }

    // ------------------------------------------------------------------ yes, and no
    /** Chris: the bag and the money go across when the hands touch. It used to be done before either of them had moved. */
    private boolean deal(Seller s, Npc n, Npc m) {
        ItemStack it = held(n); if (it == null || city.money.pocketOf(m.id) < price(it.def)) return false;
        return city.smart.instant ? sale(s, n, m) : city.smart.exchange.start(n, m, dark.smart.Exchange.Held.of(it.copy(1)), dark.smart.Exchange.Held.CASH, () -> sale(s, n, m), null);
    }
    private boolean sale(Seller s, Npc n, Npc m) {
        ItemStack it = held(n); if (it == null) return false;
        long due = price(it.def); if (city.money.pocketOf(m.id) < due) return false;
        ItemStack one = it.copy(1); if (!m.store(one)) return false;
        long ev = city.ledger.newEvent(); long got = city.money.hand(m.id, n.id, due, "street sale: " + it.def.name, ev);
        n.inv.remove(it.def, 1);
        float x = (n.x + m.x) / 2, y = (n.chestY() + m.chestY()) / 2 - .18f, z = (n.z + m.z) / 2;
        if (!city.smart.exchange.on(n)) { n.reach(g.time, Actor.Reach.CASH, x, y, z); m.reach(g.time, Actor.Reach.CASH, x, y, z); m.receivedLot = one.copyWhole(); }
        s.sold++; s.takings += got; regulars.add(m.id); note(m.name + " bought " + it.def.name + " for $" + got);
        g.state.commit("StreetSale", n.id, m.id, DevCity.CITY, ev, it.def.name + " $" + got);
        long top = g.state.eventsTotal;
        g.law.crime(n, "DEALING", m.id, Drug.of(it.def).fine * Drug.of(it.def).multiplier(1), null, g.state.newRequestId());
        long in = 0; for (var e : g.state.recent((int) Math.min(60, g.state.eventsTotal - top))) if (e.type().equals("CrimeCommitted") && e.actor() == n.id) in = e.id();
        city.narcotics.sale(n, m, in); return true;
    }
    private void refuse(Seller s, Npc n, Npc m) {
        s.refused++; var temper = Social.temper(m);
        boolean tells = tells(m);
        g.ai.reply(m, switch (temper) {
            case WARM -> tells ? line(m, "There are kids on this street. No.", "No. And you shouldn't be doing this here.") : line(m, "No thanks. You take care, though.", "I'm good, thank you.");
            case HOTHEADED -> tells ? line(m, "Get out of my face before I call somebody.", "You picked the wrong one. Move.") : line(m, "Do I look like I want that? Move.", "Back up. I said no.");
            case OFFICIAL -> line(m, "I'm going to pretend... no. I'm not, actually.", "You know I have to report this.");
            case TIMID -> line(m, "Oh. No. No, thank you. I have to go.", "Please, I just want to get home.");
            case CALM -> tells ? line(m, "No. I live round here, you know.", "Not interested. Not on this corner, either.") : line(m, "Not for me.", "No. Have a good one.");
            default -> line(m, "No thanks.", "I'm all right.", "Not today.");
        });
        note(m.name + " said no" + (tells ? " and means to tell somebody" : ""));
        String what = "offered " + rpg.item.Items.find(s.item).name.toLowerCase(Locale.ROOT) + " outside the " + DevCity.place(n.routine.postPlace).name;
        offer(n, m, m, what, tells);
        for (Npc o : g.npcs) if (o != m && o != n && free(o) && !o.watch() && !city.roles.tight(o.id) && o.distTo(n) < OVERHEAR && g.ai.canSee(o, n)) offer(n, m, o, what, tells(o));
    }
    private void offer(Npc n, Npc m, Npc who, String what, boolean tells) {
        Memory k = new Memory("OFFER", n.id, m.id, DevCity.jurisdiction(n.x, n.z), g.state.minutes, 1, "witnessed", g.state.commit("OfferWitnessed", who.id, n.id, DevCity.CITY, 0, what).id(), 0, what);
        k.witness = who.id; k.withheld = !tells; k.navKnown = true; k.navX = n.x; k.navY = n.y; k.navZ = n.z; who.remember(k, Npc.MEMORIES);
    }
    /** Whether this one picks the phone up. */
    boolean tells(Npc m) {
        if (city.roles.tight(m.id) || city.market.dealerFor(m) != null || regulars.contains(m.id)) return false;
        double p = switch (Social.temper(m)) { case OFFICIAL -> 1; case WARM -> .7; case CALM -> .5; case TIMID -> .35; case HOTHEADED -> .4; default -> .3; };
        return g.roll(m.id, 0x911L) < p;
    }

    private String say(Npc n, String... l) { String x = g.ai.fresh(n, l); return x == null ? l[0] : x; }
    private String line(Npc n, String... l) { return l[(int) Math.floorMod(n.id * 31 + day(), l.length)]; }
    private String pitch(Npc n, Npc m, ItemDef d) {
        if (regular(m)) return say(n, "There go my people. Same thing?", "You back already? I got you.");
        return d.id.equals("package_a") ? say(n, "I got that gas, twenty-five a bag. You smoke?", "Got that loud if you need it. Twenty-five.", "You tryna smoke? I got you, no cap.")
                : say(n, "I got them pills, fifty. You need somethin' for the pain?", "Beans, fifty apiece. Real ones.", "Whatever you need, I got it. Pills, trees, whatever.");
    }

    /** An hour nobody was watching: the people who always buy still buy, out of the crates and into the pot. Nobody new, and nobody who'd have rung it in. */
    public void quietHour() {
        for (Seller s : sellers.values()) {
            var site = site(s);
            if (site == null || site.op == null || site.op.life != Compounds.Life.OPERATING || !(g.actor(s.id) instanceof Npc n) || !n.alive || g.law.inCustody(n) || n.routine == null || !n.routine.onShift(g.state.hourOfDay())) continue;
            for (long id : regulars) {
                if (!(g.actor(id) instanceof Npc m) || !m.alive || g.law.inCustody(m) || asked.getOrDefault(id, -1) == day() || g.roll(id, (long) (g.state.minutes / 60)) > .12) continue;
                Container c = source(site); if (c == null) break;
                for (int i = 0; i < c.contents.size(); i++) {
                    ItemStack it = c.contents.get(i); if (it == null || Drug.of(it.def) == null || !street(it.def)) continue;
                    long due = price(it.def); if (city.money.pocketOf(id) < due) break;
                    city.ledger.transfer(Money.pocket(id), "org:" + site.op.operator.name().toLowerCase(Locale.ROOT), due, "street sale: " + it.def.name, city.ledger.newEvent());
                    took(m, it); g.state.burn(it.def, 1); if (--it.amount <= 0) c.contents.set(i, null);
                    s.sold++; asked.put(id, day()); break;
                }
            }
        }
    }

    /** Chris: Hoodie, your regulars were buying every day of the week and never once got high. One a night, what's over goes down the sink. */
    private void took(Npc m, ItemStack k) { city.habits.use(m, Drug.of(k.def), Drug.quality(k)); }
    /** Whatever they bought doesn't last the night. */
    public void nightly() {
        for (long id : regulars) if (g.actor(id) instanceof Npc m) for (int i = 0; i < m.inv.size(); i++) { ItemStack k = m.inv.get(i); if (k != null && Drug.of(k.def) != null && street(k.def)) { m.inv.set(i, null); g.state.burn(k.def, k.amount); if (m.alive) took(m, k); } }
    }
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>(), l = new LinkedHashMap<>();
        for (Seller s : sellers.values()) l.put(s.site, List.of(s.asked, s.sold, s.refused, s.trips, s.takings));
        m.put("sellers", l); m.put("regulars", new ArrayList<>(regulars)); return m;
    }
    @SuppressWarnings("unchecked") public void load(Map<String, Object> m) {
        sellers.clear(); regulars.clear(); asked.clear();
        for (Object o : (List<Object>) m.getOrDefault("regulars", List.of())) regulars.add(((Number) o).longValue());
        for (var e : ((Map<String, Object>) m.getOrDefault("sellers", Map.of())).entrySet()) {
            String key = city.compounds.sellerAt(e.getKey()); Long id = key == null ? null : Residents.IDS.get(key); if (id == null) continue;
            var v = (List<Object>) e.getValue(); Seller s = new Seller(e.getKey(), id);
            s.asked = ((Number) v.get(0)).intValue(); s.sold = ((Number) v.get(1)).intValue(); s.refused = ((Number) v.get(2)).intValue(); s.trips = ((Number) v.get(3)).intValue(); s.takings = ((Number) v.get(4)).longValue(); sellers.put(s.site, s);
        }
    }
}
