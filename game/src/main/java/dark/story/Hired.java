package dark.story;

import astratto.script.Servello;
import astratto.script.Servello.Answer;
import dark.City;
import dark.ai.People;
import dark.item.CityItems;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.*;
import rpg.world.Ground;

/**
 * Hoodie: everybody a mission brings in, and what it's told them to do. They're real people with real heads, so an order here is
 * an errand for the town's own brain: it finds the way, and it still ducks when somebody shoots.
 */
final class Hired {
    /** One thing to do. what: goto, kill, chase, flee, stay, hands, duck, phone, die, turn, pause, chat or act. */
    record Order(String what, float x, float z, int who, double secs, boolean run, String how) {
        static Order of(String what, double secs) { return new Order(what, Float.NaN, Float.NaN, 0, secs, false, ""); }
        static Order at(String what, float x, float z, boolean run, double secs) { return new Order(what, x, z, 0, secs, run, ""); }
        static Order on(String what, int who, double secs) { return new Order(what, Float.NaN, Float.NaN, who, secs, false, ""); }
        List<Object> save() { return Arrays.asList(what, Float.isNaN(x) ? null : x, Float.isNaN(z) ? null : z, who, secs, run, how); }
        static Order load(List<?> l) { return new Order((String) l.get(0), f(l.get(1)), f(l.get(2)), ((Number) l.get(3)).intValue(), ((Number) l.get(4)).doubleValue(), (Boolean) l.get(5), (String) l.get(6)); }
        private static float f(Object o) { return o instanceof Number n ? n.floatValue() : Float.NaN; }
    }
    private static final class Job { final List<Order> list; int at; double since = -1, again; boolean loop, held; Job(List<Order> l, boolean loop) { list = l; this.loop = loop; } }
    /** Somebody of ours and what's different about them. */
    private static final class Hand { final Set<String> hates = new TreeSet<>(); boolean kept = true, frozen, onlyPlayer, mute; float[] proof = new float[5]; double looked; float fx, fz; }

    private final Rpg g; private final City city; private final Story story; private static final String WHY = "a mission's got them";
    private final Map<Long, Job> jobs = new LinkedHashMap<>(); final Map<Long, Hand> hands = new LinkedHashMap<>(); private final Map<Integer, Job> sequences = new LinkedHashMap<>(); private int open, seq = 1; private final Map<String, Set<String>> hate = new TreeMap<>();
    Hired(Rpg g, City city, Story story) { this.g = g; this.city = city; this.story = story; }

    Actor who(Servello.Call c, int i) { Actor a = story.actor(c.whole(i)); if (a == null) throw new IllegalStateException("nobody's got the number " + c.whole(i)); return a; }
    private Npc npc(Servello.Call c, int i) { if (who(c, i) instanceof Npc n) return n; throw new IllegalStateException("that's the player, not somebody you can give orders"); }
    private Hand hand(Actor a) { return hands.computeIfAbsent(a.id, k -> new Hand()); }

    /** Gives an order, or writes it in the open list when it's for -1. */
    private void order(Servello.Call c, Order o) {
        if (c.whole(0) == -1) { if (open == 0) throw new IllegalStateException("there's no OPEN_SEQUENCE_TASK to put that in"); sequences.get(open).list.add(o); return; }
        if (who(c, 0) instanceof Npc n) set(n, new Job(List.of(o), false)); else if (o.what.equals("act")) act(g.player, o); else if (o.what.equals("turn")) { Actor b = story.actor(o.who); if (b != null) g.player.yaw = g.player.aimYaw = yaw(g.player, b.x, b.z); } else throw new IllegalStateException("the player only takes TASK_PLAY_ANIM and TASK_TURN_CHAR_TO_FACE_CHAR");
    }
    /** What the player's been told to do. Only what a scene needs: walk there, look at them, do the move, wait. The rest is up to whoever's holding the controller. */
    private Job mine;
    private void player() {
        if (mine == null) return; if (!g.player.alive || mine.at >= mine.list.size() && !mine.loop) { mine = null; return; } if (mine.at >= mine.list.size()) mine.at = 0;
        Order o = mine.list.get(mine.at); boolean fresh = mine.since < 0; if (fresh) mine.since = g.time; double t = g.time - mine.since; boolean done;
        switch (o.what) {
            case "goto" -> { if (fresh) story.stage.send(g.player, o.x, o.z, o.run ? 3.4f : 1.6f); done = !story.stage.going(g.player); }
            case "turn" -> { Actor b = story.actor(o.who); if (b != null) g.player.yaw = g.player.aimYaw = yaw(g.player, b.x, b.z); done = true; }
            case "act" -> { if (fresh) act(g.player, o); done = t >= o.secs; } case "pause" -> done = t >= o.secs;
            default -> done = true;
        }
        if (done) { mine.at++; mine.since = -1; }
    }
    private void set(Npc n, Job j) { stop(n); jobs.put(n.id, j); }
    private void stop(Npc n) {
        Job j = jobs.remove(n.id); if (n.duty != null && WHY.equals(n.duty.why)) n.duty = null; n.phoneEar = false; if (j != null && j.at < j.list.size()) switch (j.list.get(j.at).what) { case "kill" -> g.ai.calm(n); case "hands" -> n.handsUpUntil = g.time; case "duck" -> n.duckUntil = g.time; default -> { } } n.nextThink = 0;
    }

    void teach(Map<String, Servello.Command> does) {
        does.put("CREATE_CHAR", c -> { float[] at = {c.number(2), c.number(3)}; Npc n = make(c.text(0), c.text(1), at[0], at[1]); g.teleport(n, at[0], Stage.high(at[0], at[1], c.number(4)), at[1]); c.give(5, story.number(n)); return Answer.YES; });
        does.put("DELETE_CHAR", c -> { if (c.whole(0) != 0 && story.actor(c.whole(0)) instanceof Npc n) { story.forget(c.whole(0)); if (!story.stage.dismiss(n) && hands.remove(n.id) != null) { jobs.remove(n.id); g.ai.discard(n); } } return Answer.YES; });
        for (String s : List.of("MARK_CHAR_AS_NO_LONGER_NEEDED", "REMOVE_CHAR_ELEGANTLY")) does.put(s, c -> { if (story.actor(c.whole(0)) instanceof Npc n && hands.containsKey(n.id)) { stop(n); hand(n).kept = false; g.ai.brain().companions.leave(n); } return Answer.YES; });
        does.put("DOES_CHAR_EXIST", c -> Answer.of(story.actor(c.whole(0)) != null)); for (String s : List.of("IS_CHAR_DEAD", "IS_PLAYER_DEAD")) does.put(s, c -> { Actor a = story.actor(c.whole(0)); return Answer.of(a == null || !a.alive); });
        does.put("IS_PLAYER_PLAYING", c -> Answer.of(g.player.alive && !g.law.inCustody(g.player)));
        does.put("GET_PLAYER_CHAR", c -> { c.give(1, 1); return Answer.YES; });
        does.put("SET_CHAR_HEADING", c -> { Actor a = who(c, 0); a.yaw = a.aimYaw = (float) Math.toRadians(c.number(1)); return Answer.YES; }); does.put("SET_PLAYER_HEADING", c -> { g.player.yaw = g.player.aimYaw = g.controller.camYaw = (float) Math.toRadians(c.number(1)); return Answer.YES; });
        for (String s : List.of("SET_CHAR_COORDINATES", "SET_PLAYER_COORDINATES", "WARP_CHAR_FROM_CAR_TO_COORD")) does.put(s, c -> { g.teleport(who(c, 0), c.number(1), Stage.high(c.number(1), c.number(2), c.number(3)), c.number(2)); return Answer.YES; });
        for (String s : List.of("GET_CHAR_COORDINATES", "GET_PLAYER_COORDINATES")) does.put(s, c -> { Actor a = who(c, 0); c.give(1, a.x); c.give(2, a.z); c.give(3, a.y); return Answer.YES; });
        does.put("GET_CHAR_HEALTH", c -> { Actor a = who(c, 0); c.give(1, Math.round(100 * a.hp / a.maxHp())); return Answer.YES; }); does.put("SET_CHAR_HEALTH", c -> { Actor a = who(c, 0); if (c.number(1) <= 0) die(a); else a.hp = Math.min(a.maxHp(), a.maxHp() * c.number(1) / 100); return Answer.YES; });
        does.put("IS_CHAR_MODEL", c -> Answer.of(c.text(1).equalsIgnoreCase(models.get(who(c, 0).id))));
        // who's with who
        does.put("SET_PLAYER_AS_LEADER", c -> { g.ai.brain().companions.join(npc(c, 0)); return Answer.YES; }); does.put("LEAVE_GROUP", c -> { if (who(c, 0) instanceof Npc n) g.ai.brain().companions.leave(n); return Answer.YES; }); does.put("IS_CHAR_IN_PLAYERS_GROUP", c -> Answer.of(who(c, 0) instanceof Npc n && n.companionOf == g.player.id));
        does.put("SET_CHAR_AS_PLAYER_FRIEND", c -> { if (c.yes(2)) hand(npc(c, 0)).hates.remove("PLAYER1"); return Answer.YES; });
        does.put("SET_CHAR_THREAT_SEARCH", c -> { hand(npc(c, 0)).hates.add(c.text(1).replaceFirst("^THREAT_", "")); return Answer.YES; }); does.put("CLEAR_CHAR_THREAT_SEARCH", c -> { hand(npc(c, 0)).hates.clear(); return Answer.YES; });
        does.put("SET_CHAR_RELATIONSHIP", c -> { String k = c.text(2).replaceFirst("^PEDTYPE_", ""); if (c.text(1).endsWith("HATE")) hand(npc(c, 0)).hates.add(k); else hand(npc(c, 0)).hates.remove(k); return Answer.YES; });
        does.put("SET_RELATIONSHIP", c -> { String a = c.text(1).replaceFirst("^PEDTYPE_", ""), b = c.text(2).replaceFirst("^PEDTYPE_", ""); var l = hate.computeIfAbsent(a, k -> new TreeSet<>()); if (c.text(0).endsWith("HATE")) l.add(b); else l.remove(b); return Answer.YES; });
        // hurting and not getting hurt
        does.put("SET_CHAR_PROOFS", c -> { var p = hand(who(c, 0)).proof; for (int i = 0; i < 5; i++) p[i] = c.yes(i + 1) ? 1 : 0; return Answer.YES; }); does.put("SET_CHAR_ONLY_DAMAGED_BY_PLAYER", c -> { hand(who(c, 0)).onlyPlayer = c.yes(1); return Answer.YES; });
        does.put("GIVE_WEAPON_TO_CHAR", c -> { arm(who(c, 0), c.text(1), c.whole(2)); return Answer.YES; }); does.put("REMOVE_ALL_CHAR_WEAPONS", c -> { disarm(who(c, 0)); return Answer.YES; });
        does.put("HAS_CHAR_BEEN_DAMAGED_BY_CHAR", c -> Answer.of(who(c, 0).cs.lastAttacker == who(c, 1).id)); does.put("HAS_CHAR_SPOTTED_CHAR", c -> Answer.of(who(c, 0) instanceof Npc n && n.alive && g.ai.canSee(n, who(c, 1)))); does.put("IS_CHAR_TOUCHING_CHAR", c -> Answer.of(who(c, 0).distTo(who(c, 1)) < .75f));
        does.put("EXPLODE_CHAR_HEAD", c -> { Actor a = who(c, 0); if (g.fx != null) g.fx.bloodMist(a.x, a.eyeY(), a.z, 0, 1, 1.5f); die(a); return Answer.YES; });
        does.put("SET_CHAR_NEVER_TARGETTED", c -> Answer.YES);
        for (String s : List.of("SHUT_CHAR_UP", "DISABLE_CHAR_SPEECH")) does.put(s, c -> { hand(who(c, 0)).mute = c.yes(1); if (c.yes(1)) city.banter.scene.cut(who(c, 0)); return Answer.YES; }); does.put("ENABLE_CHAR_SPEECH", c -> { hand(who(c, 0)).mute = false; return Answer.YES; });
        for (String s : List.of("FREEZE_CHAR_POSITION", "SET_CHAR_STAY_IN_SAME_PLACE", "SET_CHAR_KINDA_STAY_IN_SAME_PLACE")) does.put(s, c -> { Actor a = who(c, 0); Hand h = hand(a); h.frozen = c.yes(1); h.fx = a.x; h.fz = a.z; if (!h.frozen && a instanceof Npc n && n.duty != null && WHY.equals(n.duty.why)) n.duty = null; return Answer.YES; });
        // orders
        for (String s : List.of("SET_CHAR_OBJ_KILL_PLAYER_ON_FOOT", "SET_CHAR_OBJ_KILL_PLAYER_ANY_MEANS", "TASK_KILL_CHAR_ON_FOOT")) does.put(s, c -> { order(c, Order.on("kill", c.whole(1), 0)); return Answer.YES; }); does.put("TASK_KILL_CHAR_ON_FOOT_TIMED", c -> { order(c, Order.on("kill", c.whole(1), Stage.ms(c, 2))); return Answer.YES; });
        does.put("SET_CHAR_OBJ_GOTO_PLAYER_ON_FOOT", c -> { order(c, Order.on("chase", 1, 0)); return Answer.YES; }); does.put("SET_CHAR_OBJ_RUN_TO_COORD", c -> { order(c, Order.at("goto", c.number(1), c.number(2), true, 0)); return Answer.YES; });
        for (String s : List.of("TASK_GO_STRAIGHT_TO_COORD", "TASK_FOLLOW_PATH_NODES_TO_COORD")) does.put(s, c -> { order(c, Order.at("goto", c.number(1), c.number(2), !c.text(4).endsWith("WALK"), Math.max(0, Stage.ms(c, 5)))); return Answer.YES; });
        does.put("TASK_FLEE_CHAR", c -> { order(c, new Order("flee", Float.NaN, Float.NaN, c.whole(1), Math.max(0, Stage.ms(c, 3)), true, "")); return Answer.YES; }); does.put("TASK_FLEE_POINT", c -> { order(c, Order.at("flee", c.number(1), c.number(2), true, Math.max(0, Stage.ms(c, 5)))); return Answer.YES; });
        does.put("TASK_STAY_IN_SAME_PLACE", c -> { if (c.yes(1)) order(c, Order.of("stay", 0)); else if (c.whole(0) != -1) stop(npc(c, 0)); return Answer.YES; }); does.put("TASK_HANDS_UP", c -> { order(c, Order.of("hands", Stage.ms(c, 1))); return Answer.YES; }); for (String s : List.of("TASK_DUCK", "TASK_TOGGLE_DUCK")) does.put(s, c -> { order(c, Order.of("duck", s.endsWith("TOGGLE_DUCK") ? c.yes(1) ? 0 : .01 : Math.max(0, Stage.ms(c, 1)))); return Answer.YES; });
        does.put("TASK_USE_MOBILE_PHONE", c -> { order(c, Order.of("phone", c.yes(1) ? 0 : .01)); return Answer.YES; }); does.put("TASK_DIE", c -> { order(c, Order.of("die", 0)); return Answer.YES; }); does.put("TASK_PAUSE", c -> { order(c, Order.of("pause", Stage.ms(c, 1))); return Answer.YES; });
        does.put("TASK_TURN_CHAR_TO_FACE_CHAR", c -> { order(c, Order.on("turn", c.whole(1), 1.2)); return Answer.YES; }); does.put("TASK_CHAT_WITH_CHAR", c -> { order(c, Order.on("chat", c.whole(1), 0)); return Answer.YES; });
        for (String s : List.of("TASK_PLAY_ANIM", "TASK_PLAY_ANIM_NON_INTERRUPTABLE")) does.put(s, c -> { order(c, new Order("act", Float.NaN, Float.NaN, 0, c.number(8) > 0 ? Stage.ms(c, 8) : c.yes(4) ? 3600 : 2.5, false, c.text(1))); return Answer.YES; });
        does.put("SET_CHAR_WAIT_STATE", c -> { String w = c.text(1); order(c, switch (w) { case "WAITSTATE_PLAYANIM_COWER", "WAITSTATE_PLAYANIM_DUCK" -> Order.of("duck", Stage.ms(c, 2)); case "WAITSTATE_PLAYANIM_CHAT" -> Order.on("chat", 1, Stage.ms(c, 2)); default -> Order.of("pause", .01); }); return Answer.YES; });
        for (String s : List.of("CLEAR_CHAR_TASKS", "CLEAR_CHAR_TASKS_IMMEDIATELY", "CLEAR_ALL_CHAR_ANIMS")) does.put(s, c -> { Actor a = who(c, 0); a.actTill = Math.min(a.actTill, g.time + .3); if (a instanceof Npc n) stop(n); else mine = null; return Answer.YES; });
        does.put("OPEN_SEQUENCE_TASK", c -> { open = seq++; sequences.put(open, new Job(new ArrayList<>(), false)); c.give(0, open); return Answer.YES; }); does.put("CLOSE_SEQUENCE_TASK", c -> { open = 0; return Answer.YES; }); does.put("SET_SEQUENCE_TO_REPEAT", c -> { list(c.whole(0)).loop = c.yes(1); return Answer.YES; });
        does.put("PERFORM_SEQUENCE_TASK", c -> { Job j = list(c.whole(1)), k = new Job(List.copyOf(j.list), j.loop); if (who(c, 0) instanceof Npc n) set(n, k); else mine = k; return Answer.YES; }); does.put("CLEAR_SEQUENCE_TASK", c -> { sequences.remove(c.whole(0)); return Answer.YES; });
        does.put("GET_SCRIPT_TASK_STATUS", c -> { Job j = who(c, 0) == g.player ? mine : jobs.get(who(c, 0).id); c.give(2, j == null ? 7 : 1); return Answer.YES; });
        does.put("SET_CHAR_RUNNING", c -> { Job j = jobs.get(who(c, 0).id); if (j != null) j.held = false; return Answer.YES; });
        does.put("IS_CHAR_PLAYING_ANIM", c -> { Actor a = who(c, 0); return Answer.of(a.act != null && a.actNow(g.time) > .05f && a.act.name().equalsIgnoreCase(c.text(1))); });
        does.put("CLEAR_AREA_OF_CHARS", c -> { float x0 = Math.min(c.number(0), c.number(3)), x1 = Math.max(c.number(0), c.number(3)), z0 = Math.min(c.number(1), c.number(4)), z1 = Math.max(c.number(1), c.number(4)); story.empty(c.script(), x0, z0, x1, z1); return Answer.YES; });
        does.put("CLEAR_AREA", c -> { float x = c.number(0), z = c.number(1), r = c.number(3); story.empty(c.script(), x - r, z - r, x + r, z + r); return Answer.YES; });
    }
    private Job list(int i) { Job j = sequences.get(i); if (j == null) throw new IllegalStateException("there's no list " + i); return j; }
    private final Map<Long, String> models = new HashMap<>();
    private Npc make(String type, String model, float x, float z) {
        var k = switch (type.replaceFirst("^PEDTYPE_", "")) { case "COP" -> People.Kind.POLICE; case "GANG_MAFIA" -> People.Kind.MAFIA; case "GANG_YAKUZA" -> People.Kind.YAKUZA; case "GANG_DEMONIOS" -> People.Kind.DEMONIOS; case "GANG_KINFOLK" -> People.Kind.KINFOLK; case "CRIMINAL" -> People.Kind.HUSTLER; default -> People.Kind.CIVILIAN; };
        Npc n = story.stage.dressed(model, k, x, z); hand(n); models.put(n.id, model); n.homeX = x; n.homeZ = z; return n;
    }
    private static String gun(String w) { return switch (w.replaceFirst("^WEAPONTYPE_", "")) { case "KNIFE" -> "knife"; case "BASEBALLBAT" -> "bat"; case "NIGHTSTICK" -> "baton"; case "PISTOL", "SILENCED_PISTOL" -> "pistol"; case "SHOTGUN" -> "pump_shotgun"; case "STUBBY_SHOTGUN" -> "twin_tube_shotgun"; case "UZI", "MICRO_UZI" -> "micro_smg"; case "MP5" -> "smg"; case "M4" -> "carbine_rifle"; case "AK47" -> "assault_rifle"; case "RIFLE" -> "rifle"; case "GRENADE" -> "grenade"; default -> null; }; }
    private void arm(Actor a, String w, int rounds) {
        String id = gun(w); if (id == null) { if (w.endsWith("UNARMED")) { disarm(a); return; } throw new IllegalStateException("the game hasn't got a " + w); } ItemDef d = Items.find(id); if (d == null) throw new IllegalStateException("the game hasn't got a " + w); var st = CityItems.GUNS.get(id); var s = new ItemStack(d, 1); if (st != null) { s.charges = st.magazine(); s.origin = g.state.newEntityId(); }
        if (st != null && st.ammo() != null && rounds > 0) { int n = Math.min(rounds, 240); if (a.store(new ItemStack(st.ammo(), n))) g.state.mint(st.ammo(), n); }
        if (a.eq.def(ItemDef.Slot.MAIN) == null) { a.eq.set(ItemDef.Slot.MAIN, s); g.state.mint(d, 1); } else if (a.store(s)) g.state.mint(d, 1);
    }
    private void disarm(Actor a) { if (a == g.player) throw new IllegalStateException("nobody takes the player's guns off them but the police"); var m = a.eq.get(ItemDef.Slot.MAIN); if (m != null) { g.state.burn(m.def, m.amount); a.eq.set(ItemDef.Slot.MAIN, null); } }
    private void die(Actor a) { if (a.alive) g.combat.environmentalDamage(a, (int) Math.ceil(a.hp) + 1, "the script said so"); }
    private void act(Actor a, Order o) { story.stage.act(a, o.how, (float) o.secs); }
    private static float yaw(Actor a, float x, float z) { return (float) Math.atan2(-(x - a.x), -(z - a.z)); }

    /** What a script can hate: the way people are put in lists over there. */
    private String kind(Actor a) { if (a == g.player) return "PLAYER1"; if (!(a instanceof Npc n)) return ""; if (n.watch()) return "COP"; var c = city.roles.role(n.id); return switch (c) { case MAFIA, YAKUZA, DEMONIOS, KINFOLK -> true; default -> false; } ? "GANG_" + c : n.look.female ? "CIVFEMALE" : "CIVMALE"; }

    void update(float dt) {
        player();
        for (var i = hands.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next(); Actor a = g.actor(e.getKey()); Hand h = e.getValue(); if (a == null) { i.remove(); jobs.remove(e.getKey()); continue; } if (!(a instanceof Npc n)) continue;
            if (!h.kept && (!n.alive || Math.hypot(n.x - g.player.x, n.z - g.player.z) > 45) && !seen(n)) { i.remove(); g.ai.discard(n); continue; } if (!n.alive) { jobs.remove(n.id); continue; }
            Job j = jobs.get(n.id); if (j != null) work(n, j); else if (h.frozen) hold(n, h.fx, h.fz, n.yaw);
            if (!h.kept || g.time < h.looked) continue; h.looked = g.time + .5; var all = new TreeSet<>(h.hates); var more = hate.get(kind(n)); if (more != null) all.addAll(more); if (all.isEmpty() || j != null && j.at < j.list.size() && j.list.get(j.at).what.equals("kill")) continue;
            Actor best = null; for (Actor b : g.actors()) if (b != n && b.alive && all.contains(kind(b)) && n.distTo(b) < 30 && (best == null || n.distTo(b) < n.distTo(best)) && !(b == g.player && g.notarget()) && g.ai.canSee(n, b)) best = b;
            if (best != null) { if (best == g.player) n.hostileToPlayer = true; g.ai.provoked(n, best); }
        }
    }
    private boolean seen(Npc n) { var k = g.controller; float dx = n.x - k.cx, dz = n.z - k.cz, d = (float) Math.hypot(dx, dz); return d < 70 && (dx * k.fx + dz * k.fz) / Math.max(.1f, d) > .3f; }
    private void hold(Npc n, float x, float z, float yaw) { if (n.duty == null || !WHY.equals(n.duty.why) || g.time > n.duty.until - 5) { n.duty = new Duty(Duty.Kind.EVENT, 0, x, z, yaw, false, g.time + 60, WHY); n.duty.within = .5f; n.nextThink = 0; } }
    private void send(Npc n, float x, float z, boolean run, float within) { if (n.duty != null && WHY.equals(n.duty.why) && Math.hypot(n.duty.x - x, n.duty.z - z) < 1 && g.time < n.duty.until - 5) return; n.duty = new Duty(Duty.Kind.EVENT, 0, x, z, Float.NaN, run, g.time + 60, WHY); n.duty.within = within; n.legs = null; n.hasGoalPos = false; n.nextThink = 0; }
    private void work(Npc n, Job j) {
        if (j.at >= j.list.size()) { if (j.loop) j.at = 0; else { stop(n); return; } }
        Order o = j.list.get(j.at); boolean fresh = j.since < 0; if (fresh) j.since = g.time; double t = g.time - j.since; Actor b = o.who == 0 ? null : story.actor(o.who); boolean late = o.secs > 0 && t > o.secs, done = late;
        if (o.who != 0 && b == null) done = true; else if (!done) switch (o.what) {
            case "goto" -> { send(n, o.x, o.z, o.run, .8f); done = Math.hypot(n.x - o.x, n.z - o.z) < 1.1; }
            case "chase" -> { if (g.time > j.again) { j.again = g.time + 1; send(n, b.x, b.z, true, 1.6f); } done = n.distTo(b) < 2.2f; }
            case "kill" -> { if (fresh || g.time > j.again) { j.again = g.time + 5; if (b == g.player) n.hostileToPlayer = true; g.ai.provoked(n, b); } done = !b.alive; }
            case "flee" -> { float x = b != null ? b.x : o.x, z = b != null ? b.z : o.z, dx = n.x - x, dz = n.z - z, d = Math.max(.5f, (float) Math.hypot(dx, dz)); if (g.time > j.again) { j.again = g.time + 2; send(n, n.x + dx / d * 18, n.z + dz / d * 18, true, 2); } done = o.secs <= 0 && d > 45; }
            case "stay" -> hold(n, n.x, n.z, n.yaw); case "hands" -> { n.handsUpUntil = g.time + .5; hold(n, n.x, n.z, n.yaw); } case "duck" -> { n.duckUntil = g.time + .5; hold(n, n.x, n.z, n.yaw); }
            case "phone" -> { n.phoneEar = true; hold(n, n.x, n.z, n.yaw); } case "pause" -> hold(n, n.x, n.z, n.yaw); case "die" -> { die(n); done = true; }
            case "turn" -> { float y = yaw(n, b.x, b.z); hold(n, n.x, n.z, y); done = Math.abs(Actor.wrap(y - n.yaw)) < .15; } case "chat" -> { hold(n, n.x, n.z, yaw(n, b.x, b.z)); n.glance(g.time, b.x, b.z, 1); if (g.time > j.again) { j.again = g.time + 3; city.banter.scene.gesture(n, Npc.Reply.NOD); } }
            case "act" -> { if (fresh) act(n, o); hold(n, n.x, n.z, n.yaw); } default -> done = true;
        }
        if (done) { if (o.what.equals("kill")) g.ai.calm(n); if (n.duty != null && WHY.equals(n.duty.why)) n.duty = null; n.phoneEar = false; j.at++; j.since = -1; j.again = 0; }
    }

    /** Whether it hurts at all. Same order the script says them in: bullets, fire, explosions, bumps, fists. */
    boolean proof(Actor v, Actor by, int kind) { Hand h = hands.get(v.id); return h != null && (kind >= 0 && kind < 5 && h.proof[kind] > 0 || h.onlyPlayer && by != g.player); }
    boolean mute(Actor a) { Hand h = hands.get(a.id); return h != null && h.mute; }
    boolean ours(Npc n) { return hands.containsKey(n.id); }

    Map<String, Object> save() {
        var m = new LinkedHashMap<String, Object>(); var hs = new ArrayList<Object>(); hands.forEach((id, h) -> { var l = new LinkedHashMap<String, Object>(); l.put("id", id); l.put("hates", List.copyOf(h.hates)); l.put("flags", List.of(h.kept, h.frozen, h.onlyPlayer, h.mute)); l.put("at", List.of(h.fx, h.fz)); l.put("proof", List.of(h.proof[0], h.proof[1], h.proof[2], h.proof[3], h.proof[4])); if (models.containsKey(id)) l.put("model", models.get(id)); Job j = jobs.get(id); if (j != null) l.put("job", job(j)); hs.add(l); });
        var ss = new LinkedHashMap<String, Object>(); sequences.forEach((k, j) -> ss.put("" + k, job(j))); var hh = new LinkedHashMap<String, Object>(); hate.forEach((k, l) -> hh.put(k, List.copyOf(l))); m.put("hands", hs); m.put("lists", ss); m.put("open", open); m.put("next", seq); m.put("hate", hh); return m;
    }
    private static Object job(Job j) { return List.of(j.at, j.loop, j.list.stream().map(o -> (Object) o.save()).toList()); }
    private static Job job(Object o) { var l = (List<?>) o; var os = new ArrayList<Order>(); for (Object x : (List<?>) l.get(2)) os.add(Order.load((List<?>) x)); var j = new Job(os, (Boolean) l.get(1)); j.at = ((Number) l.get(0)).intValue(); return j; }
    @SuppressWarnings("unchecked") void load(Map<String, Object> m) {
        jobs.clear(); hands.clear(); sequences.clear(); mine = null; hate.clear(); models.clear(); open = m.get("open") instanceof Number n ? n.intValue() : 0; seq = m.get("next") instanceof Number n ? n.intValue() : 1;
        for (Object x : (List<Object>) m.getOrDefault("hands", List.of())) { var l = (Map<String, Object>) x; long id = ((Number) l.get("id")).longValue(); Hand h = new Hand(); for (Object s : (List<Object>) l.get("hates")) h.hates.add((String) s); var f = (List<Boolean>) l.get("flags"); h.kept = f.get(0); h.frozen = f.get(1); h.onlyPlayer = f.get(2); h.mute = f.get(3); var at = (List<Number>) l.get("at"); h.fx = at.get(0).floatValue(); h.fz = at.get(1).floatValue(); var p = (List<Number>) l.get("proof"); for (int i = 0; i < 5; i++) h.proof[i] = p.get(i).floatValue(); hands.put(id, h); if (l.get("model") instanceof String s) models.put(id, s); if (l.get("job") != null) jobs.put(id, job(l.get("job"))); }
        ((Map<String, Object>) m.getOrDefault("lists", Map.of())).forEach((k, v) -> sequences.put(Integer.parseInt(k), job(v))); ((Map<String, Object>) m.getOrDefault("hate", Map.of())).forEach((k, v) -> { var l = new TreeSet<String>(); for (Object s : (List<Object>) v) l.add((String) s); hate.put(k, l); });
    }
}
