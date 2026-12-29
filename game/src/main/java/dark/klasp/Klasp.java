package dark.klasp;

import java.util.ArrayList;
import java.util.List;

import dark.City;
import dark.item.CityItems;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.animal.Animal;
import rpg.interact.Interactable;
import rpg.interact.Interactions;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.item.ItemDef;
import rpg.objects.Corpse;
import rpg.objects.GroundItem;

/**
 * KLASP: the one way the player acts on the world. Every frame it keeps three references apart - the
 * <b>direct candidate</b> (the best nearby, visible, reachable thing to use with F), the <b>social candidate</b> found
 * while the aim button is held with nothing drawn, and the <b>locked target</b> that candidate becomes - and resolves
 * the actions each one offers into semantic slots: positive (F), negative (E) and special (G).
 *
 * <p>Candidates are scored 45% camera alignment, 25% distance, 15% facing, 10% authored priority and 5% retention,
 * the stable id breaking ties; within an 8 m query, 6 m social acquisition, 8 m retention, 1.8 m direct reach, a 55
 * degree cone, at 15 Hz, with 350 ms of occlusion grace for a locked target (grace keeps the prompt on screen, it never
 * lets an obstructed action through). Nothing is seen or used through a wall or a pane of glass.
 *
 * <p>A pressed slot runs the very action instance its prompt showed (target, action id and revision). Before anything
 * happens the target, reach, sight and state are checked again; KLASP itself never writes money, health, inventory,
 * law or relationships - the owning services do.
 */
public final class Klasp {
    public static final float QUERY = 8, SOCIAL = 6, RETAIN = 8, REACH = 1.8f, GRACE = 0.35f, SCAN = 1 / 15f;
    public static final float HALF_ANGLE = (float) Math.toRadians(55), CONE_COS = (float) Math.cos(HALF_ANGLE);
    static final float W_ALIGN = 0.45f, W_DIST = 0.25f, W_FACE = 0.15f, W_PRIO = 0.10f, W_KEEP = 0.05f;

    public enum Slot { POSITIVE, NEGATIVE, SPECIAL, ATTACK }
    /** A resolved action: what the prompt shows and what the key will run (one instance for both). */
    public record Action(Slot slot, String id, String label, boolean enabled, String reason) {}

    private final Rpg g;
    private final City city;
    public final Social social;
    /** Quick-time events: while one is open the positive key (F by default) is its, and nothing else's. */
    public final Qte qte;

    /** The direct candidate and its bound actions (F primary, G alternate). */
    public Interactable direct;
    /** Times a gun on the floor took the prompt off the body next to it. */
    public int overBody;
    public final List<Action> directActions = new ArrayList<>();
    /** The aim button held with nothing drawn: searching (no valid target) or locked onto a resident. */
    public boolean targeting;
    public Npc locked;
    public final List<Action> socialActions = new ArrayList<>();
    /** Armed aim at a resident (a drawn gun): the compatible commands only. */
    public Npc aimedAt;
    public final List<Action> armedActions = new ArrayList<>();
    /** (dark.events) someone putting a choice to the player (a mugger's demand): answered without holding aim. */
    public Npc confronted;
    public final List<Action> eventActions = new ArrayList<>();
    /** Bumped whenever the resolved actions change: a press carries the revision it saw. */
    public long revision;
    /** The aim button as the input saw it this frame; released after a mode change before it targets again. */
    public boolean aimHeld;
    /** Suspended under a modal view (revalidated from scratch when it closes). */
    private boolean suspended;
    private boolean aimRearm;
    private double nextScan = -1, lockSeenAt = -99, lockedAt = -99, releasedAt = -99;
    public long scans, presses, refused, executed;
    /** A press of the attack button while locked: an explicit draw, swallowed until it is let go (never a same-press shot). */
    public boolean swallowAttack;

    public Klasp(Rpg g, City city) { this.g = g; this.city = city; this.social = new Social(g, city); this.qte = new Qte(g); }

    // ------------------------------------------------------------------ state
    /** Whether the hands hold nothing drawn: no gun in hand, and any melee weapon or bare fists put away or relaxed. */
    public boolean holstered() { return city.loadout.drawn() == null && g.player.sheathed; }
    /** Death, a reaction, a carry or a window that owns input suppress every prompt and command. */
    public boolean restricted() {
        var p = g.player;
        if (!p.alive || p.reacting || g.carrying.busy(p) || qte.active() || p.restraint != 0) return true;
        return g.ui != null && g.ui.modal();
    }

    private boolean armedAim() {
        return aimHeld && !aimRearm && city.loadout.drawn() != null && !g.player.sheathed;
    }

    private boolean socialAim() {
        return aimHeld && holstered() && !aimRearm;
    }

    private boolean wasArmed;

    private Animal companion;
    public boolean greeting(Animal a) { return companion==a && a.approachable(); }
    private long companionRequest;
    private float startX,startZ;
    private double started;
    private boolean available(Animal a) {
        var p=g.player;
        return a.approachable() && holstered() && !aimHeld && p.riding==0 && p.working==null
                && !p.cs.busy() && p.smoking==null && p.drugAction==null && !p.sprinting
                && Math.abs(a.y-p.y)<.8f && Math.hypot(a.x-p.x,a.z-p.z)<=1.35 && visible(a);
    }
    private void companionTick(float dt) {
        var p=g.player;
        Animal a=companion;
        if(a==null) return;
        if(p.grabAt!=started) { companion=null; return; }
        if(restricted() || !available(a) || p.cs.lastHurt>started || Math.hypot(p.x-startX,p.z-startZ)>.16
                || g.controller.in.mainDown || g.controller.in.jump || g.controller.in.dodge) {
            p.grabAt=-99; companion=null; return;
        }
        boolean pet=p.reachKind==Actor.Reach.PET;
        float dx=a.x-p.x,dz=a.z-p.z;
        p.turnToward((float)Math.atan2(-dx,-dz),8f,dt);
        float distance=Math.max(.01f,(float)Math.hypot(dx,dz));
        float fraction=pet?Math.max(.46f,1-a.radius*.7f/distance):Math.min(1,.55f/distance);
        p.grabX=p.x+dx*fraction; p.grabZ=p.z+dz*fraction;
        p.grabY=pet?a.y+a.height*.85f:p.y+p.height*.77f;
        if(g.time-started>=p.reachKind.release) {
            companion=null;
            g.interact.request(p,a,pet?"pet":"scold",companionRequest);
            afterAction();
        }
    }
    private Corpse searching;
    private static final double SEARCH_HOLD=.4;
    public float searchProgress(Corpse body) {
        return searching==body ? Math.clamp((float)((g.time-searchStarted)/SEARCH_HOLD),0f,1f) : 0;
    }
    private double searchStarted;
    public boolean interactHeld;
    public void update(float dt) {
        dark.life.Smoking.tick(g,g.player,dt,interactHeld && !restricted());
        companionTick(dt);
        if (!aimHeld) aimRearm = false;
        if (restricted()) { clear(); suspended = true; return; }
        if(g.player.drugAction!=null) { clear(); suspended=true; return; }
        if (g.player.smoking!=null) {
            clear();
            suspended=true;
            var s=g.player.smoking;
            if(!s.discarding) {
                directActions.add(new Action(Slot.POSITIVE,"smoke","Smoke",true,null));
                directActions.add(new Action(Slot.NEGATIVE,"discard","Put out",true,null));
            }
            return;
        }
        if (suspended) { suspended = false; nextScan = 0; }
        boolean wasTargeting = targeting;
        // the aim button targets only with nothing drawn; drawn, it aims the gun (armed mode)
        targeting = socialAim();
        boolean armed = armedAim();
        if (wasTargeting != targeting || wasArmed != armed) nextScan = 0;
        wasArmed = armed;
        if (wasTargeting && !targeting) { releasedAt = g.time; if (locked != null) { locked = null; revision++; } }
        if (g.time >= nextScan) { nextScan = g.time + SCAN; scan(); }
        if (locked != null) {
            // occlusion grace: a locked resident briefly hidden keeps the lock (not the right to act)
            if (!valid(locked, RETAIN)) { locked = null; revision++; }
            else if (visible(locked)) lockSeenAt = g.time;
            else if (g.time - lockSeenAt > GRACE) { locked = null; revision++; }
        }
        resolve();
        if (searching != null) {
            Corpse body = searching;
            Action action = bound(Slot.POSITIVE);
            if (targetOf(Slot.POSITIVE) != body || action == null || !action.id.equals("open")
                    || !action.enabled || !body.exists() || qte.active() || !visible(body)) searching = null;
            else if (!interactHeld || g.time - searchStarted >= SEARCH_HOLD) {
                searching = null;
                g.interact.request(g.player, body, g.time-searchStarted>=SEARCH_HOLD ? "open" : "cash");
                afterAction();
            }
        }
        steerCamera(dt);
    }
    private void clear() {
        searching = null;
        if (direct != null || locked != null || targeting || aimedAt != null) revision++;
        direct = null; locked = null; aimedAt = null; targeting = false; confronted = null;
        directActions.clear(); socialActions.clear(); armedActions.clear(); eventActions.clear();
        if (aimHeld) aimRearm = true;
    }
    /** A mode change (a window closed, a gun put away) re-arms the aim button: it must be let go before it targets. */
    public void rearm() { if (aimHeld) aimRearm = true; }

    // ------------------------------------------------------------------ candidates
    private void scan() {
        scans++;
        var p = g.player;
        Interactable bestDirect = null; float bestDirectScore = -1;
        for (Interactable t : g.interact.near(p.x, p.z, QUERY)) {
            if(t instanceof Animal animal) {
                if(!available(animal)) continue;
            } else if(t instanceof Actor && !(t instanceof Npc)) continue;
            if (t instanceof Npc n && !(directNpc(n))) continue;                    // a living resident is social, not direct
            if (t instanceof rpg.world.Foliage.Patch) continue;
            float reach = directReach(t);
            float d = (float) Math.hypot(t.ax() - p.x, t.az() - p.z);
            if (d > reach || Math.abs(t.ay() - p.y - 1) > 2.2f) continue;
            Option primary = Interactions.primaryOf(Interactions.ranked(t.options(g, p)));
            if (primary == null) continue;
            float s = score(t, d, reach, primary.priority(), t == direct);
            if (s < 0 || !visible(t)) continue;
            if (s > bestDirectScore || s == bestDirectScore && bestDirect != null && t.id() < bestDirect.id()) { bestDirect = t; bestDirectScore = s; }
        }
        // a gun lying by a body beats the body: you're looking at the pair of them, and it's the gun you came for
        if (bestDirect instanceof Corpse || bestDirect instanceof Npc) {
            Interactable gun = null; float most = -1, over = alignment(bestDirect.ax(), bestDirect.ay() + (bestDirect instanceof Actor ? .5f : 0), bestDirect.az());
            for (Interactable t : g.interact.near(p.x, p.z, REACH + 1)) {
                if (!(t instanceof GroundItem gi) || gi.removed || gi.stack.def.slot != rpg.item.ItemDef.Slot.MAIN || !p.canStore(gi.stack)) continue;
                float d = (float) Math.hypot(gi.x - p.x, gi.z - p.z), a = alignment(gi.x, gi.y, gi.z);
                if (d > directReach(gi) || Math.abs(gi.y - p.y - 1) > 2.2f || a < CONE_COS || a < over - .12f || a <= most || Math.hypot(gi.x - bestDirect.ax(), gi.z - bestDirect.az()) > 2 || !visible(gi)) continue;
                gun = gi; most = a;
            }
            if (gun != null) { bestDirect = gun; if (direct != gun) overBody++; }
        }
        if (bestDirect != direct) { direct = bestDirect; revision++; }
        // the social candidate: acquired on holding aim, kept until release, invalidation or a deliberate switch
        if (targeting) {
            Npc best = null; float bestScore = -1;
            for (Npc n : g.npcs) {
                if (!valid(n, n == locked ? RETAIN : SOCIAL)) continue;
                float d = n.distTo(p);
                float s = score(n, d, n == locked ? RETAIN : SOCIAL, 0, n == locked);
                if (s < 0 || !visible(n)) continue;
                if (n.companionOf == g.player.id && n != locked && alignment(n.x, n.chestY(), n.z) < .95f) continue;   // David: he's always around, so you gotta mean him
                if (s > bestScore || s == bestScore && best != null && n.id < best.id) { best = n; bestScore = s; }
            }
            if (locked == null) { if (best != null) { locked = best; lockedAt = g.time; lockSeenAt = g.time; revision++; if (g.sfx != null) g.sfx.ui("text_popup", 0.35f); } }
            else if (best != null && best != locked && !inCone(locked)) {
                // a deliberate switch: the camera has been turned off the locked resident and onto another
                locked = best; lockedAt = g.time; lockSeenAt = g.time; revision++;
            }
        }
        // armed: a drawn gun aimed (aim held) at a resident in the crosshair's cone
        Npc aim = null;
        if (armedAim()) {
            float bestA = 0.985f;
            for (Npc n : g.npcs) {
                if (!valid(n, 14)) continue;
                float a = alignment(n.x, n.chestY(), n.z);
                if (a > bestA && visible(n)) { bestA = a; aim = n; }
            }
        }
        if (aim != aimedAt) { aimedAt = aim; revision++; }
        // a gun on someone stops them dead until the player says what this is
        if (aimedAt != null) city.events.holdup.aimed(aimedAt);
        city.events.holdup.tick();
    }
    /** A resident who offers a direct action: one who is down (aid, loot) - the living are reached through targeting. */
    private boolean directNpc(Npc n) { return city.recovery.isDowned(n); }
    private float directReach(Interactable t) {
        // a staffed counter or a long piece of furniture reaches out to its whole front; a small thing to arm's length
        return REACH + Math.min(1.4f, t.focusRadius() * 0.6f);
    }
    private boolean valid(Npc n, float range) {
        return n != null && n.alive && n.loaded && !n.dummy && !city.consciousness.unconscious(n) && n.distTo(g.player) <= range && Math.abs(n.y - g.player.y) < 2.5f;
    }
    /** How squarely the camera looks at a point: the cosine between its forward and the direction to the point. */
    float alignment(float x, float y, float z) {
        var c = g.controller;
        float dx = x - c.cx, dy = y - c.cy, dz = z - c.cz, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float fl = (float) Math.sqrt(c.fx * c.fx + c.fy * c.fy + c.fz * c.fz);
        if (l < 1e-3f || fl < 1e-4f) return 1;
        return (dx * c.fx + dy * c.fy + dz * c.fz) / (l * fl);
    }
    private boolean inCone(Interactable t) { return alignment(t.ax(), t.ay() + 0.4f, t.az()) >= CONE_COS; }
    /** The working score; negative outside the cone. */
    float score(Interactable t, float d, float range, int priority, boolean keep) {
        float a = alignment(t.ax(), t.ay() + (t instanceof Actor ? 0.5f : 0), t.az());
        if (a < CONE_COS) return -1;
        float align = (a - CONE_COS) / (1 - CONE_COS);
        float dist = 1 - Math.min(1, d / Math.max(0.1f, range));
        var p = g.player;
        float fx = (float) -Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw), dx = t.ax() - p.x, dz = t.az() - p.z, l = (float) Math.hypot(dx, dz);
        float face = l < 1e-3f ? 1 : Math.max(0, (dx * fx + dz * fz) / l);
        float prio = Math.max(0, Math.min(1, priority / 20f));
        return W_ALIGN * align + W_DIST * dist + W_FACE * face + W_PRIO * prio + (keep ? W_KEEP : 0);
    }
    /**
     * Whether the player could actually see and reach a target: a clear line from the eyes to one of its anchor points,
     * stopping at walls and glass alike (gamefixes: objects were used through windows). A target's own cells (a counter,
     * a door) do not hide it from itself.
     */
    public boolean visible(Interactable t) {
        var p = g.player;
        float ex = p.x, ey = p.eyeY(), ez = p.z;
        float[] col = t.focusColumn();
        for (float up : col) {
            float tx = t.ax(), ty = t.ay() + up, tz = t.az();
            float dx = tx - ex, dy = ty - ey, dz = tz - ez, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (l < 0.3f) return true;
            var h = g.vox.ray(ex, ey, ez, dx, dy, dz, l, false, false);
            if (!h.hit || h.dist >= l - Math.max(0.35f, t.focusRadius() * 0.8f)) return true;
            if (h.door != null && t == h.door) return true;
            if (t instanceof rpg.objects.Furniture f && h.bx >= f.x0 && h.bx <= f.x1 && h.bz >= f.z0 && h.bz <= f.z1 && h.by >= f.floor && h.by < f.floor + Math.max(1, f.h)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ actions
    private void resolve() {
        directActions.clear(); socialActions.clear(); armedActions.clear();
        var p = g.player;
        if(direct instanceof Animal animal) {
            if(available(animal) && companion==null) {
                directActions.add(new Action(Slot.POSITIVE,"pet","Pet",true,null));
                directActions.add(new Action(Slot.NEGATIVE,"scold","Scold",true,null));
            }
        } else if (direct != null && direct.exists()) {
            List<Option> ranked = Interactions.ranked(direct.options(g, p));
            Option primary = Interactions.primaryOf(ranked);
            if (primary != null) directActions.add(new Action(Slot.POSITIVE, primary.id(), primary.label(), primary.enabled(), primary.reason()));
            // the special slot: the best other enabled option; else a tool's option shown unavailable, saying what it needs
            Option tool = null;
            for (Option o : ranked) if (o != primary && !o.enabled() && o.priority() >= 0 && dark.tools.Tools.Tool.of(o.id()) != null && tool == null) tool = o;
            boolean special = false;
            for (Option o : ranked) if (o != primary && o.enabled() && o.priority() >= 0 && !o.id().equals("examine")) { special = true; break; }
            if (!special && tool != null) directActions.add(new Action(Slot.SPECIAL, tool.id(), tool.label(), false, tool.reason()));
            for (Option o : ranked) if (o != primary && o.enabled() && o.priority() >= 0 && !o.id().equals("examine")) { directActions.add(new Action(Slot.SPECIAL, o.id(), o.label(), true, null)); break; }
        }
        social.keepConversation(locked);
        Npc talking = social.talkingTo();
        if (talking != null) socialActions.addAll(social.actions(talking));
        else if (locked != null) socialActions.addAll(social.actions(locked));
        else if (targeting && city.crew.first() != null && city.crew.spot() != null) socialActions.add(new Action(Slot.SPECIAL, "send", "Send", true, null));   // David: nobody in the way, so it's the floor you mean
        if (aimedAt != null) armedActions.addAll(social.armed(aimedAt));
        eventActions.clear();
        confronted = city.events.presenting();
        if (confronted != null && armedActions.isEmpty() && visible(confronted)) { var l = city.events.actions(confronted); if (l != null) eventActions.addAll(l); }
        if (eventActions.isEmpty()) confronted = null;
    }
    /** Whether the event's choice owns the prompt: nothing aimed, and not locked onto someone else. */
    private boolean eventPrompt() { return !eventActions.isEmpty() && (!targeting || locked == null || locked == confronted); }

    /** The bound action of a slot, in the order the input arbiter takes them: armed, then social, then direct. */
    public Action bound(Slot slot) {
        for (Action a : armedActions) if (a.slot == slot) return a;
        if (!armedActions.isEmpty()) return null;
        if (eventPrompt()) { for (Action a : eventActions) if (a.slot == slot) return a; return null; }
        if (targeting || social.talkingTo() != null) { for (Action a : socialActions) if (a.slot == slot) return a; return null; }
        for (Action a : directActions) if (a.slot == slot) return a;
        return null;
    }
    /** The target a slot's action would land on. */
    public Interactable targetOf(Slot slot) {
        for (Action a : armedActions) if (a.slot == slot) return aimedAt;
        if (!armedActions.isEmpty()) return null;
        if (eventPrompt()) return confronted;
        if (social.talkingTo() != null) return social.talkingTo();
        if (targeting) return locked;
        return direct;
    }

    /** A slot pressed: the action its prompt shows, revalidated, carried out by its owning service. True if something ran. */
    public boolean press(Slot slot) {
        presses++;
        // a quick-time event takes the positive key (every QTE defaults to it)
        if (qte.active()) { if (slot == Slot.POSITIVE) { qte.press(); return true; } refused++; return false; }
        if (restricted()) { refused++; return false; }
        if(g.player.smoking!=null) {
            if(slot==Slot.NEGATIVE) g.player.smoking.discarding=true;
            return slot==Slot.POSITIVE || slot==Slot.NEGATIVE;
        }
        // Input runs before the world tick. Never substitute a newly acquired target or
        // the direct action underneath a social prompt on the same button edge.
        if (targeting != socialAim() || wasArmed != armedAim()) { refused++; return false; }
        Action a = bound(slot);
        Interactable t = targetOf(slot);
        if (a != null && a.id.equals("send") && t == null) {
            var who = city.crew.first(); float[] at = city.crew.spot(); if (who == null || at == null) { refused++; return false; }
            executed++; city.crew.order(who, rpg.ai.Companions.Order.MOVE, at[0], at[1]); afterAction(); return true;
        }
        if (a == null || t == null) return false;
        if (t instanceof Npc n && (t == locked || t == aimedAt || t == confronted || t == social.talkingTo()) && !valid(n, t == aimedAt ? 14 : RETAIN)) {
            refused++; nextScan = 0; return false;
        }
        resolve();
        Action current = bound(slot);
        if (current == null || targetOf(slot) != t || !current.id.equals(a.id)) { refused++; return false; }
        a = current;
        if (!a.enabled) { refused++; if (t instanceof rpg.objects.Door d && d.locked && a.id.equals("open")) d.rattle(g, g.player); if (a.reason != null) city.notices.refuse(a.reason); return true; }
        // revalidate at execution: still there, in reach, in sight (grace never authorises an obstructed action)
        if (!t.exists() || t instanceof Npc n && !n.alive) { refused++; city.notices.refuse("Gone"); return true; }
        if (!visible(t)) { refused++; city.notices.refuse("Out of reach"); return true; }
        long req = g.state.newRequestId();
        if (t instanceof Npc n && (t == locked || t == aimedAt || t == confronted || t == social.talkingTo())) {
            executed++;
            social.perform(n, a.id, req);
            afterAction();
            return true;
        }
        float d = (float) Math.hypot(t.ax() - g.player.x, t.az() - g.player.z);
        if (d > directReach(t) + 0.4f) { refused++; city.notices.refuse("Too far"); return true; }
        executed++;
        if(t instanceof Animal animal) {
            if(companion!=null || !available(animal)) return false;
            var p=g.player;
            companion=animal; companionRequest=req; started=g.time; startX=p.x; startZ=p.z;
            p.reach(started,a.id.equals("pet")?Actor.Reach.PET:Actor.Reach.SCOLD,animal.x,animal.ay(),animal.z);
            companionTick(0);
            return true;
        }
        if (t instanceof Corpse body && slot == Slot.POSITIVE && a.id.equals("open")) {
            searching = body;
            searchStarted = g.time;
            return true;
        }
        searching = null;
        Result r = g.interact.request(g.player, t, a.id, req);
        afterAction();
        return r != null;
    }

    private void afterAction() {
        revision++;
        if (restricted()) { clear(); suspended = true; }
        else resolve();
    }

    /** Attack while locked: the opener (slap/push) and nothing else. Doesn't fit = press wasted, reason shown. */
    public boolean attackPress() {
        if (!targeting || locked == null) return false;
        swallowAttack = true;
        Actor t = locked;
        boolean ok = city.melee.opener(g.player, t);
        // fists up now, social lock ends
        if (!ok) { String why = city.melee.openerWhy(g.player, t); if (why != null) city.notices.refuse(why); }
        rearm();
        return ok;
    }
    /** Opener name for the prompt, or null. */
    public String openerPreview() {
        if (!targeting || locked == null) return null;
        String id = city.melee.openerFor(g.player, locked);
        return id == null ? null : id.equals("opening_slap") ? "Slap" : "Push";
    }

    // ------------------------------------------------------------------ camera: a soft lean toward the locked resident
    private float camBlend;
    private void steerCamera(float dt) {
        float target = locked != null ? 1 : 0;
        // 250 ms to settle on a target, 200 ms to let go
        camBlend += (target - camBlend) * Math.min(1, dt / (target > camBlend ? 0.25f : 0.2f) * 2.5f);
        if (locked == null || camBlend < 0.02f) return;
        var c = g.controller;
        float dx = locked.x - c.cx, dz = locked.z - c.cz, dy = locked.chestY() + 0.25f - c.cy;
        float yaw = (float) Math.atan2(-dx, -dz), pitch = (float) Math.atan2(dy, Math.hypot(dx, dz));
        float k = Math.min(1, dt * 4f) * camBlend;
        c.camYaw = Actor.wrap(c.camYaw + Actor.wrap(yaw - c.camYaw) * k * 0.55f);
        c.camPitch += (Math.max(-0.6f, Math.min(0.5f, pitch)) - c.camPitch) * k * 0.35f;
    }

    // ------------------------------------------------------------------ small items: a glyph by each one in reach
    /** The loose items near enough to show a pickup glyph by (the direct candidate among them carries the key). */
    public List<GroundItem> glyphItems() {
        List<GroundItem> l = new ArrayList<>();
        var p = g.player;
        if (restricted()) return l;
        for (var o : g.objects.near(p.x, p.z, 6)) {
            if (!(o instanceof GroundItem gi) || !gi.exists()) continue;
            if (Math.hypot(gi.x - p.x, gi.z - p.z) > 5.5f || Math.abs(gi.y - p.y) > 2.5f) continue;
            if (!visible(gi)) continue;
            l.add(gi);
        }
        return l;
    }

    /** Whether something is a body (for the prompt's wording). */
    static boolean body(Interactable t) { return t instanceof Corpse; }

    /** The display name of a target: what the player knows it as. */
    public String nameOf(Interactable t) {
        if (t instanceof Npc n) { var k = city.relations.kind(n.id); return (k == dark.social.Relations.Kind.STRANGER || k == dark.social.Relations.Kind.DISLIKED) && !n.knowsPlayer && (city.adversaries.adversary(n.id) == null || !city.adversaries.adversary(n.id).known) ? descriptor(n) : n.name; }
        return t.label();
    }
    /** A stranger is described by what can be seen: their work clothes, or simply a man or a woman. */
    public String descriptor(Npc n) {
        if (n.routine != null && n.routine.title != null && !n.routine.title.equals("Resident")) return n.routine.title;
        return n.look.female ? "Woman" : "Man";
    }

    public static boolean firearm(ItemDef d) { return CityItems.firearm(d); }
}
