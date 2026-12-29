package rpg.actor;

import rpg.Rpg;
import rpg.actor.Actor.Combat.Move;
import rpg.combat.CombatSystem;
import rpg.item.ItemDef;
import rpg.item.ItemDef.Family;
import rpg.skill.Skill;
import rpg.world.Places;
import rpg.world.Voxels;

/**
 * The player's body and hands. Intent comes from the keyboard and mouse - or, in an automated run, from a script -
 * and becomes: movement for the engine's mover (walk, sprint on stamina, jump, dodge, quick turn), the camera (first or
 * third person, free aim with gentle ranged targeting assistance), and independent hands: the main hand on the left button (tap a light swing, hold
 * for a heavy one, draw a bow, cast from a staff) and the off hand on the right (raise a shield or guard, swing an
 * off-hand weapon, cast from a wand, bless with a symbol).
 *
 * <p>The body has weight (gamefixes, Human Walk System): it gathers speed and sheds it rather than starting or stopping
 * at once; a change of direction is carried round an arc whose rate falls with speed, and a sharp reversal at speed
 * brakes first; sprinting is a committed forward run that steers wide and needs a moment to recover from when stopped
 * short; aiming (a guard raised, a bow drawn, a blow charging or under way) slows the body to a deliberate strafe facing
 * the aim and rules out the quick turn; strikes, guards and dodges have start-up and recovery that hold the body back.
 */
public final class PlayerController {
    /** What the player wants this frame. */
    public static final class Intent {
        public float forward, strafe, lookYaw, lookPitch;
        /** sprint: the sprint key held (Shift: a true sprint); jogToggle: Caps Lock was just pressed. */
        /** Space held (noclip's up). */
        public boolean jumpHeld;
        public boolean jogToggle;
        public boolean sprint, sneak, jump, dodge, mainDown, offDown, interact, interactHeld, toggleCamera;
        /** (0.2.2) F was held long enough: sheathe or draw. */
        public boolean sheathe;
        /** The back key was just pressed (two taps of it close together turn the player about). */
        public boolean turnBack;
        /** Fight inputs (only fed during a fight). */
        public boolean heavy, guardPress, guardHeld, grapple, position;
        public void clearEdges() { jump = dodge = interact = toggleCamera = turnBack = jogToggle = sheathe = heavy = guardPress = grapple = position = false; lookYaw = lookPitch = 0; }
    }

    private final Rpg g;
    public final Intent in = new Intent();
    public float camYaw, camPitch = -0.12f;
    /** Recoil the view still owes back (radians). */
    public float climb;
    /** When the player last moved the view themselves (camera assists give way to it). */
    public double lookedAt = -1;
    /** The camera, as last placed, and the aim ray through the crosshair. */
    public float cx, cy, cz, fx, fy, fz;
    public float aimYaw, aimPitch;
    /** A visible target retained only while the player aims a ranged weapon. */
    public long softTarget;
    private boolean mainWas, offWas;
    private float mainHeld;
    /** One near-ready melee release, retained briefly so a recovery frame does not swallow the click. */
    private Move queuedMelee;
    private ItemDef queuedWeapon;
    private double queuedUntil;
    private static final float MELEE_BUFFER = 0.2f;
    private float stepClock;
    /** After a sprint is stopped short, a moment to recover; a quick turn in progress (seconds left) and its heading. */
    private float sprintRecover, quickTurn, quickYaw, quickCam, sprintTime;
    /** When the last sprint was stopped short (the figure plants its feet and leans back: see Rig). */
    public double sprintStopAt = -9;
    private double lastGrounded = -9, lastJump = -9;
    /** The jog kept on (Caps Lock toggles it). */
    public boolean jogging;
    private float jumpBuffer;
    /** Click-to-walk: the route the engine found, followed while no movement key is held. */
    private int[] route;
    private int routeAt, pathRequest = 7000;

    public PlayerController(Rpg g) { this.g = g; }

    public void update(float dt) {
        // cover may rewrite this frame's movement (along the wall, or the run to it); the keys' own intent is put back
        // afterwards, so the rewrite never outlives the frame
        float f0 = in.forward, s0 = in.strafe; boolean sp0 = in.sprint, sn0 = in.sneak;
        try { step(dt); } finally { in.forward = f0; in.strafe = s0; in.sprint = sp0; in.sneak = sn0; }
    }

    private void step(float dt) {
        Player p = g.player;
        if (g.city.story.directs(p)) { queuedMelee = null; in.clearEdges(); return; }   // Hoodie: hands off, there's a scene on
        if (in.lookYaw != 0 || in.lookPitch != 0) lookedAt = g.time;
        camYaw += in.lookYaw;
        camPitch = Math.max(-1.45f, Math.min(1.35f, camPitch + in.lookPitch));
        // most of the kick settles by itself. Whatever he's already pulled down with the mouse doesn't come off twice
        if (climb > 0) { if (in.lookPitch < 0) climb = Math.max(0, climb + in.lookPitch); float back = climb * (1 - (float) Math.exp(-dt * 7)); camPitch -= back; climb = climb < .0004f ? 0 : climb - back; }
        // in cover the keys move the body only along the surface (dark.combat.Cover)
        g.city.cover.steer(in, camYaw);
        // the shoulder-switch action: the over-the-shoulder camera moves to the other side
        if (in.toggleCamera) shoulder = -shoulder;
        placeCamera(p);
        assistAim(p, dt);
        if (!p.alive) {
            queuedMelee = null;
            if (g.death.active) { g.death.camera(this); g.game.commands().listener(cx, cy, cz, (float) Math.atan2(-fx, -fz)); }
            g.game.commands().moverInput(p.body, 0, 0, 0, 0, 0, 0); in.clearEdges(); return;
        }
        if (p.reacting) {
            queuedMelee = null; p.cs.cancel();
            g.game.commands().moverInput(p.body, 0, 0, 0, 0, 0, astratto.bridge.AstrattoNative.MOVER_POSED);
            // Keep the camera clear of the tumbling head and retain free look while recovering.
            g.game.commands().listener(cx, cy, cz, camYaw); in.clearEdges(); return;
        }
        p.aimYaw = aimYaw;
        p.pitch = aimPitch;
        // (0.3.0) in the saddle: the keys are the mount's (Riding) - the body rides where it is carried
        if (p.riding != 0) {
            g.riding.update(dt);
            // (0.3.9, gamefixes: attack and sheathe while mounted) up in the saddle the hands are the rider's own: every
            // weapon, the bow and the sheathe work from it as on foot (the mount has the movement keys)
            var ride = g.riding.of(p);
            if (ride != null && !ride.mounting() && p.riding != 0) { hands(p, dt); g.game.commands().listener(cx, cy, cz, camYaw); in.clearEdges(); return; }
            queuedMelee = null; mainWas = in.mainDown; offWas = in.offDown;
            g.game.commands().listener(cx, cy, cz, camYaw);
            in.clearEdges();
            return;
        }
        // Jim: sat down, or on the way. The looking about and the button are still his
        if (g.city.smart.sitting.drive(in, dt)) {
            queuedMelee = null; mainWas = in.mainDown; offWas = in.offDown;
            if (in.interact) { if (g.interact.focus != null) g.interact.primary(p, g.interact.focus); else g.city.smart.sitting.stand(); }
            g.game.commands().listener(cx, cy, cz, camYaw); in.clearEdges(); return;
        }
        hands(p, dt);
        move(p, dt);
        face(p, dt);
        if (in.interact && g.interact.focus != null) g.interact.primary(p, g.interact.focus);
        g.game.commands().listener(cx, cy, cz, camYaw);
        in.clearEdges();
    }

    private void hands(Player p, float dt) {
        if (g.traversal.busy(p)) { queuedMelee = null; mainWas = offWas = false; mainHeld = 0; return; }
        // (dark.law.Arrests) held or cuffed by an officer: no weapon, no blow, no block - the only answer is to struggle (F)
        if (p.restraint != 0) { queuedMelee = null; p.cs.blocking = false; p.cs.draw = p.cs.charge = 0; mainWas = in.mainDown; offWas = in.offDown; mainHeld = 0; return; }
        if (g.carrying.busy(p)) {
            queuedMelee = null; p.cs.blocking = false; p.cs.draw = p.cs.charge = 0;
            if (in.mainDown) mainHeld += dt;
            if (in.mainDown && mainHeld > 0.12f && g.carrying.ready(p)) p.cs.charge = Math.min(1, (mainHeld - 0.12f) / 0.23f);
            if (!in.mainDown && mainWas && g.carrying.ready(p)) { if (mainHeld >= 0.35f) g.carrying.drop(p, true); else g.carrying.putDown(p); }
            mainWas = in.mainDown; offWas = in.offDown;
            if (!in.mainDown) mainHeld = 0;
            return;
        }
        // the holster key: in the city a gun goes to the holster and leaves bare fists; elsewhere sheathe or draw
        if (in.sheathe) g.city.loadout.holsterKey();
        // (city) bare fists: relaxed they do not guard (the aim button is the social target, KLASP); the first punch
        // raises them, and after a quiet spell with nothing thrown or taken they relax again
        boolean fists = !p.sheathable();
        if (fists && p.sheathed && in.mainDown && !mainWas) { p.sheathed = false; p.armsUsedAt = g.time; }
        if (fists && !p.sheathed && !in.mainDown && !in.guardHeld && !in.heavy && !in.grapple
                && p.cs.phase == Actor.Combat.Phase.IDLE && g.city.melee.canRelax(p)) {
            p.sheathed = true;
            // The social target takes over a continuously held aim. Do not raise fists again on this edge.
            in.offDown = false;
        }
        if (fists && in.mainDown) p.armsUsedAt = g.time;
        if (p.sheathed && p.sheathable() || !g.combat.armsReady(p)) {
            queuedMelee = null; p.cs.blocking = false; p.cs.draw = p.cs.charge = 0;
            if (p.sheathed && (in.mainDown && !mainWas || in.offDown && !offWas)) g.combat.sheathe(p, false);
            mainWas = in.mainDown; offWas = in.offDown; mainHeld = 0;
            return;
        }
        // fists: RMB target, LMB light, E heavy, R guard (tap+move = evade), G grab/tackle. in a hold: LMB strike,
        // Ctrl takedown, R let go. held: hold R to escape, G to reverse, mash F.
        if (g.city != null && fists && g.city.melee.handles(p)) {
            queuedMelee = null;
            var mel = g.city.melee;
            float fx = (float) -Math.sin(camYaw), fz = (float) -Math.cos(camYaw), rx = (float) Math.cos(camYaw), rz = (float) -Math.sin(camYaw);
            float mx = fx * in.forward + rx * in.strafe, mz = fz * in.forward + rz * in.strafe;
            if (in.offDown) mel.focus(p, camYaw);
            p.cs.charge = 0;   // the controller's own pose shows the wind-up, not the old swing's
            if (in.mainDown && !mainWas) mel.attack(p, false, camYaw, mx, mz);
            if (in.heavy) mel.attack(p, true, camYaw, mx, mz);
            boolean moving = Math.abs(in.forward) > 0.2f || Math.abs(in.strafe) > 0.2f;
            if (mel.grapple.holding(p)) {
                if (in.position) mel.positionKey(p, mx, mz);
                if (in.guardPress) mel.releaseKey(p);
                mel.guard(p, false);
            } else if (mel.grapple.held(p)) {
                mel.grapple.escapeHeld(p, in.guardHeld, dt);
                if (in.grapple) mel.grabKey(p);
                mel.guard(p, false);
            } else {
                if (in.grapple) mel.grabKey(p);
                if (in.guardPress && moving && p.riding == 0) { if (!mel.evade(p, mx, mz)) mel.guard(p, true); }
                else mel.guard(p, in.guardHeld && !in.mainDown);
            }
            mainWas = in.mainDown; offWas = in.offDown;
            mainHeld = 0;
            return;
        }
        ItemDef main = p.main(), off = p.off();
        if (queuedMelee != null && (g.time > queuedUntil || main != queuedWeapon || in.offDown || in.dodge)) queuedMelee = null;
        boolean bow = main != null && main.family == Family.BOW;
        boolean crossbow = main != null && main.family == Family.CROSSBOW;
        // (0.2.9, gamefixes: a crossbow is not a bow) a crossbow is shouldered to be shot: the trigger pressed with it at
        // the waist brings it up to the cheek first, and the bolt goes once it is there - never loosed from the hip
        if (!crossbow) crossbowQueued = false;
        else if (in.mainDown && p.cs.reload <= 0 && (!mainWas || automatic != null && automatic.test(main))) crossbowQueued = true;
        aimHeld = crossbow && in.offDown;
        float aim = crossbow && (in.offDown || crossbowQueued) ? 1 : 0;
        p.cs.aim += (aim - p.cs.aim) * (1 - (float) Math.exp(-16 * dt));
        // main hand
        if (in.mainDown) mainHeld += dt;
        if (bow) {
            if (in.mainDown && !mainWas && g.sfx != null) g.sfx.play("bow.draw", p.x, p.eyeY(), p.z, 0.45f);
            if (in.mainDown && !p.cs.busy()) p.cs.draw = Math.min(1, p.cs.draw + dt / 0.9f);
            if (!in.mainDown && mainWas && p.cs.draw > 0) { g.combat.shoot(p, aimYaw, aimPitch, p.cs.draw); p.cs.draw = 0; }
        } else if (main != null && main.family == Family.CROSSBOW) {
            // a crossbow: press to loose the loaded bolt (it loads itself again)
            if (crossbowQueued && p.cs.aim >= 0.85f) { crossbowQueued = false; g.combat.shootCrossbow(p, aimYaw, aimPitch); }
        } else if (main != null && main.family == Family.THROWN) {
            // a throw: hold to wind up (a moment), let go to throw one from the stack
            if (in.mainDown && !p.cs.busy()) p.cs.draw = Math.min(1, p.cs.draw + dt / 0.35f);
            if (!in.mainDown && mainWas && p.cs.draw > 0) { g.combat.throwOne(p, aimYaw, aimPitch, p.cs.draw); p.cs.draw = 0; }
        } else if (main != null && main.toolSkill == rpg.skill.Skill.FISHING) {
            // a net, a rod or a cage is cast, not swung: at the fishing spot the crosshair is on (or the nearest one ahead)
            if (in.mainDown && !mainWas) castLine(p);
        } else {
            p.cs.charge = in.mainDown && !p.cs.busy() ? Math.min(1, mainHeld / 0.45f) : 0;
            if (!in.mainDown && mainWas && !in.offDown) {
                Move move = mainHeld >= 0.32f ? Move.HEAVY : CombatSystem.lightMove(p, false);
                queuedMelee = null;
                float held = Math.min(1, mainHeld / 0.45f);
                if (!g.combat.attack(p, false, move) && p.cs.phase == Actor.Combat.Phase.RECOVER) {
                    queuedMelee = move; queuedWeapon = main; queuedUntil = g.time + MELEE_BUFFER;
                } else if (move == Move.HEAVY && p.cs.phase == Actor.Combat.Phase.WINDUP) {
                    // (0.3.0, gamefixes: combat animations) a blow charged and let go goes from where the charge cocked it:
                    // the wind-up starts at its drawn-back point (it used to begin again from rest - the weapon dropped and
                    // was raised a second time before the strike)
                    p.cs.t = Math.max(p.cs.t, p.cs.windup * 0.63f * held);
                }
            }
            if (queuedMelee != null && !in.mainDown && p.cs.phase == Actor.Combat.Phase.IDLE) {
                Move move = queuedMelee; queuedMelee = null;
                g.combat.attack(p, false, move);
            }
        }
        if (!in.mainDown) mainHeld = 0;
        mainWas = in.mainDown;
        // off hand: guard with a shield (or the main weapon when the off hand is empty), or use what it holds
        boolean guardItem = main == null && off == null || off != null && off.family == Family.SHIELD || off == null && main != null && main.guard > 0 && !bow && !crossbow;
        // (0.3.0, gamefixes) a drawn torch: the guard key strikes a light to it (while it is out; a burning one guards as anything held does)
        // (0.4.3, gamefixes: torches could not be lit with a shield on the arm) whatever the other hand holds - a lit
        // torch then guards with the shield as before
        boolean torch = main != null && main.family == Family.TORCH;
        if (torch && !p.torchLit) { g.combat.setBlock(p, false); if (in.offDown && !offWas) g.combat.lightTorch(p); }
        else if (guardItem) g.combat.setBlock(p, in.offDown && !(fists && p.sheathed));
        else {
            g.combat.setBlock(p, false);
            if (in.offDown && !offWas && off != null) g.combat.attack(p, true, CombatSystem.lightMove(p, true));
        }
        offWas = in.offDown;
        if (in.dodge && p.riding == 0) {
            float fx = (float) -Math.sin(camYaw), fz = (float) -Math.cos(camYaw), rx = (float) Math.cos(camYaw), rz = (float) -Math.sin(camYaw);
            float dx = fx * in.forward + rx * in.strafe, dz = fz * in.forward + rz * in.strafe;
            if (dx == 0 && dz == 0) { dx = -fx; dz = -fz; }
            g.combat.dodge(p, dx, dz);
        }
    }

    private void assistAim(Player p, float dt) {
        ItemDef weapon = p.main(), off = p.off();
        boolean ranged = weapon != null && (weapon.family == Family.BOW || weapon.family == Family.CROSSBOW || weapon.family == Family.THROWN);
        if (!p.alive || p.reacting || p.sheathed || !ranged || !(in.mainDown || in.offDown || p.cs.draw > 0.01f || p.cs.aim > 0.1f)) { softTarget = 0; return; }
        Actor best = null; float bestScore = Float.MAX_VALUE;
        for (Actor candidate : g.actors()) {
            if (candidate == p || !candidate.alive || candidate.team != 0 && candidate.team == p.team) continue;
            float dx = candidate.x - cx, dy = candidate.chestY() - cy, dz = candidate.z - cz;
            float distance = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance < 1 || distance > 32) continue;
            float dot = (dx * fx + dy * fy + dz * fz) / distance;
            float cone = candidate.id == softTarget ? 0.985f : 0.995f;
            if (dot < cone || !g.vox.sight(cx, cy, cz, candidate.x, candidate.chestY(), candidate.z)
                    || !g.vox.sight(p.x, p.eyeY(), p.z, candidate.x, candidate.chestY(), candidate.z)) continue;
            float score = 1 - dot + distance * 0.00001f - (candidate.id == softTarget ? 0.002f : 0);
            if (score < bestScore) { best = candidate; bestScore = score; }
        }
        softTarget = best == null ? 0 : best.id;
        if (best == null) return;
        float dx = best.x - cx, dy = best.chestY() - cy, dz = best.z - cz;
        float yaw = (float)Math.atan2(-dx, -dz), pitch = (float)Math.atan2(dy, Math.hypot(dx, dz));
        float limit = dt * 0.45f;
        camYaw = Actor.wrap(camYaw + Math.clamp(Actor.wrap(yaw - camYaw) * dt * 5, -limit, limit));
        camPitch += Math.clamp((pitch - camPitch) * dt * 5, -limit, limit);
        placeCamera(p, true);
    }

    /** noclip: the body flies where the camera looks, through everything (Space up, Ctrl down, Shift fast). */
    private void fly(Player p, float dt) {
        // (0.4.4, gamefixes: swimming, noclipped out and back, threw the player back into the water left) the flight takes
        // the body out of any swim it was in - the swim's own state, held while the flight ran past it, resumed on landing
        if (g.swimming.active(p)) g.swimming.cancel(p);
        float cp = (float) Math.cos(camPitch), sp = (float) Math.sin(camPitch);
        float fx = (float) -Math.sin(camYaw) * cp, fy = sp, fz = (float) -Math.cos(camYaw) * cp, rx = (float) Math.cos(camYaw), rz = (float) -Math.sin(camYaw);
        float speed = in.sprint ? 22 : 8;
        float vx = (fx * in.forward + rx * in.strafe) * speed, vz = (fz * in.forward + rz * in.strafe) * speed;
        float vy = fy * in.forward * speed + (in.jumpHeld ? speed : 0) - (in.sneak ? speed : 0);
        p.x += vx * dt; p.y += vy * dt; p.z += vz * dt;
        g.game.commands().moverPlace(p.body, p.x, p.y + 0.05f, p.z, 0, 0, 0);
        p.vx = 0; p.vz = 0; p.sprinting = false; p.running = false; p.sneaking = false;
    }

    /** Casts the wielded fishing tool at the spot in the sights, or the nearest one in front within a cast's reach. */
    private void castLine(Player p) {
        rpg.objects.Node best = g.interact.focus instanceof rpg.objects.Node n && n.kind == rpg.objects.Node.Kind.FISH ? n : null;
        if (best == null) {
            float bestD = 6.5f;
            float fx = (float) -Math.sin(aimYaw), fz = (float) -Math.cos(aimYaw);
            for (rpg.objects.Node n : g.objects.nodes) {
                if (n.kind != rpg.objects.Node.Kind.FISH) continue;
                float dx = n.x - p.x, dz = n.z - p.z, d = (float) Math.hypot(dx, dz);
                if (d < bestD && (dx * fx + dz * fz) / Math.max(0.1f, d) > 0.5f) { bestD = d; best = n; }
            }
        }
        if (best == null) { g.chat.warn("No fish here"); return; }
        if (g.interact.of(p) != null && g.interact.of(p).target == best) return;
        g.interact.request(p, best, "gather");
    }

    /** Asks the engine for a route to a point (the minimap's click-to-walk). */
    public void walkTo(float x, float z) {
        pathRequest++;
        route = null;
        g.game.commands().pathRequest(pathRequest, 1, g.player.x, g.player.y, g.player.z, x, rpg.world.Ground.at(x, z), z, 20000);
    }

    public void onPath(int request, int[] cells) {
        if (request != pathRequest) return;
        if (cells == null || cells.length < 3) { g.chat.warn("Out of reach"); g.ui.flag = null; return; }
        route = cells; routeAt = 0;
    }

    /** Whether the player is aiming or committed to an action: the body faces the aim and moves in a deliberate strafe. */
    public boolean strafing(Player p) { return aiming(p); }

    /** Whether a weapon is raised: that, not the first-person camera, is what rules out a sprint. */
    public boolean aiming(Player p) {
        Actor.Combat c = p.cs;
        return c.aim > 0.1f || c.blocking || c.draw > 0 || c.charge > 0 || c.phase != Actor.Combat.Phase.IDLE || c.castCooldown > 0.35f;
    }

    private void move(Player p, float dt) {
        if (g.ui != null && g.ui.console.noclip) { fly(p, dt); return; }
        // (0.2.9) hanging from an edge: the keys choose the next move (see Traversal.hang)
        // (a leap or a letting go gives the mover its own push this frame: nothing after may overwrite it)
        if ((g.traversal.hanging(p) || p.traversal != null && p.traversal.hold) && g.traversal.hang(p, in.strafe, in.forward, in.jump, in.sneak, in.sprint, dt)) return;
        // A cover approach can request sprint. Keep that automatic movement from starting a vault.
        boolean approaching = g.city.cover.approach != null;
        if (!approaching && !g.traversal.busy(p) && in.sprint && in.forward > 0.1f && !in.sneak) g.traversal.begin(p, camYaw);
        // (0.3.0) a jump at a high edge ahead takes it without the sprint: the hands catch it and the body hangs to shimmy
        else if (!g.traversal.busy(p) && in.jump && in.forward > 0.1f && !in.sneak && p.agility() >= rpg.actor.Traversal.HANG_LEVEL && g.traversal.highEdge(p, camYaw)) g.traversal.begin(p, camYaw);
        // a controlled drop: crouch-walking over an edge with a fall beyond lowers one onto it (Agility 6)
        else if (!g.traversal.busy(p) && in.sneak && in.forward > 0.1f && p.grounded) g.traversal.lower(p, camYaw);
        // (0.2.1) a jump into a fence or a low wall while moving toward it is a vault over it (Agility 2)
        else if (!g.traversal.busy(p) && in.jump && p.grounded && in.forward > 0.1f && !in.sneak && g.traversal.vault(p, camYaw) != null) g.traversal.begin(p, camYaw);
        if (g.traversal.update(p, dt)) return;
        // (0.3.0) on a ladder: forward climbs, back goes down, jump pushes off (see Ladders)
        if (g.ladders.update(p, in.forward, in.jump, dt)) return;
        // (0.3.4) in water: the swimming owns the body (its own fixed step), the keys are its strokes
        if (g.swimming.update(p, in.forward, in.strafe, in.sprint, in.jumpHeld || in.jump, in.sneak, camYaw, camPitch, dt)) { p.yaw = Actor.wrap(p.yaw + Actor.wrap(camYaw - p.yaw) * Math.min(1, dt * (p.swimMode == rpg.actor.Swimming.SWIM ? 6 : 3))); return; }
        float fwd = in.forward, side = in.strafe;
        float fx = (float) -Math.sin(camYaw), fz = (float) -Math.cos(camYaw), rx = (float) Math.cos(camYaw), rz = (float) -Math.sin(camYaw);
        float dx = fx * fwd + rx * side, dz = fz * fwd + rz * side, l = (float) Math.hypot(dx, dz);
        // walking at a ladder's front (or off the ledge at its top) takes hold of it
        if (l <= 0.3f) p.ladderLatch = false;
        if (l > 0.3f && !g.traversal.busy(p) && g.ladders.mount(p, dx / l, dz / l) && g.ladders.update(p, 0, false, dt)) return;
        if (l > 0.1f || in.jump) { route = null; if (g.ui != null) g.ui.flag = null; }
        else if (route != null) {
            while (routeAt * 3 < route.length && Math.hypot(route[routeAt * 3] + 0.5f - p.x, route[routeAt * 3 + 2] + 0.5f - p.z) < 0.45f) routeAt++;
            if (routeAt * 3 >= route.length) { route = null; if (g.ui != null) g.ui.flag = null; }
            else {
                float tx = route[routeAt * 3] + 0.5f - p.x, tz = route[routeAt * 3 + 2] + 0.5f - p.z, tl = (float) Math.hypot(tx, tz);
                dx = tx / tl; dz = tz / tl; l = 1; fwd = 1;
                if (route[routeAt * 3 + 1] > p.y + 0.6f && p.grounded) in.jump = true;
            }
        }
        if (g.time < p.throwFreezeUntil) { dx = 0; dz = 0; l = 0; }   // the feet stay put through a release
        if (l > 1) { dx /= l; dz /= l; l = 1; }
        Actor.Combat c = p.cs;
        boolean coverMovement = g.city.cover.active();
        boolean strafe = strafing(p) || coverMovement;
        // the quick turn: Ctrl+S (crouch and back together), never while aiming
        if (in.turnBack && !strafe && p.grounded && quickTurn <= 0 && c.staggered <= 0 && c.dodgeT <= 0) {
            quickTurn = 0.32f;
            quickYaw = Actor.wrap(p.yaw + (float) Math.PI);
            quickCam = Actor.wrap(camYaw + (float) Math.PI);
        }
        int agility = p.agility();
        boolean moving = l > 0.1f && quickTurn <= 0;
        // the body's velocity as it really is (walls, and whatever it walked into, have had their say)
        float bvx = p.vx, bvz = p.vz;
        float speedNow = (float) Math.hypot(bvx, bvz);
        // the wish relative to the way the body faces: backward and sideways are slower than forward
        float bfx = (float) -Math.sin(p.yaw), bfz = (float) -Math.cos(p.yaw);
        float along = l > 0.1f ? (dx * bfx + dz * bfz) / l : 1;
        boolean wasSprinting = p.sprinting;
        // a sprint goes any way the keys point (gamefixes): in third person the body turns to run that way; in first person
        // the body keeps facing the view, so a sprint to the side or back is slower than one straight ahead
        boolean mayRun = !aiming(p) && !(strafe);
        // Shift held is a sprint (gamefixes: a true sprint by default, not a jog), for as long as the stamina lasts; the
        // jog is a pace kept on with Caps Lock; out of breath, a sprint falls back to the jog until Shift is let go
        if (in.jogToggle) jogging = !jogging;
        boolean sprintKey = in.sprint;
        p.running = (sprintKey || jogging) && moving && mayRun && c.staggered <= 0;
        p.sprinting = p.running && sprintKey && p.stamina > 1 && sprintRecover <= 0;
        sprintTime = p.sprinting ? sprintTime + dt : 0;
        p.sneaking = in.sneak && !p.sprinting && p.alive;
        // stopped short from a run: the feet plant and the body takes a moment to gather itself (the recovery)
        if (wasSprinting && !p.sprinting && speedNow > g.cfg.walkSpeed * 1.15f && !moving) { sprintRecover = 0.45f; sprintStopAt = g.time; }
        sprintRecover = Math.max(0, sprintRecover - dt);
        quickTurn = Math.max(0, quickTurn - dt);
        float max = p.sprinting ? g.cfg.runSpeed * (1 + agility * 0.0015f) : p.running ? g.cfg.jogSpeed * (1 + agility * 0.001f) : g.cfg.walkSpeed;
        if (!p.running) max *= aiming(p) ? 0.75f : along < -0.3f ? 0.8f : 1f;
        if (sprintRecover > 0) max *= 0.5f;
        if (g.time < p.pinnedUntil) max = Math.min(max, g.cfg.walkSpeed * 0.18f);   // a dog has hold: hardly a step
        // a hurt leg takes the sprint out of a run first, never so much that help is out of reach
        float leg = p.hurtLegs();
        if (leg > 0) max *= p.running ? 1 - 0.45f * leg : 1 - 0.2f * leg;
        if (p.sneaking || p.crouched) max = Math.min(max, g.cfg.sneakSpeed);
        // committed actions: their start-up and recovery hold the body back
        switch (c.phase) {
            case WINDUP -> max *= 0.45f;
            case ACTIVE -> max *= 0.25f;
            case RECOVER -> max *= 0.5f;
            default -> { }
        }
        if (c.blocking) max *= g.time - c.blockStart < g.cfg.parryWindow ? 0.3f : 0.55f;
        if (c.charge > 0) max *= 0.7f;
        if (c.draw > 0) max *= 0.75f;
        if (c.slowT > 0) max *= 0.6f;
        if (c.frozenT > 0 || c.heldT > 0) max = 0;
        // the load: a heavy pack slows every gait, makes the body slower to get going and tires a sprint sooner
        float burden = p.burden();
        max *= burden * p.actionRate() * p.drug(dark.life.Habits.Stat.SPEED);
        if (g.carrying.busy(p)) max *= g.carrying.ready(p) ? 0.55f : 0;
        // a blow being taken this moment checks the stride (a stun stops it outright, below); a lasting leg wound is above
        if (g.time - c.lastHurt < 0.4) max *= 0.7f;
        // (0.3.6) wading: the water holds the legs back, more the deeper it is
        max *= g.swimming.wadePace(p);
        if (c.staggered > 0) max = 0;
        // (0.2.2, gamefixes: Shift held against a wall still drained stamina) the sprint is paid for in ground actually
        // covered at a sprint: the share of the way from a walk to a full run the body is really making - nothing while
        // it pushes at a wall, a little while it gathers speed
        if (p.sprinting) {
            float covered = Math.max(0, Math.min(1, (speedNow - g.cfg.walkSpeed) / Math.max(0.1f, g.cfg.runSpeed - g.cfg.walkSpeed)));
            p.stamina = Math.max(0, p.stamina - g.cfg.staminaSprint * p.drug(dark.life.Habits.Stat.SPRINT) * p.drug(dark.life.Habits.Stat.DRAIN) * (1 - agility * 0.004f) / burden * dt * covered);
            if (covered > 0) c.regenDelay = 0.6f;
        }
        // (0.2.9, gamefixes) the shoulder charge: at Agility 10 a full sprint is run shoulder-first, and whoever stands in
        // the way is barged aside rather than run into - see barge()
        // (0.3.0, gamefixes) the charge only starts after two full seconds of sprinting, and only a charge kept up a while
        // longer has the weight to knock someone off their feet (CHARGE_KNOCKDOWN); before that they are only sent reeling
        p.charging = p.sprinting && sprintTime >= rpg.actor.Traversal.CHARGE_AFTER && agility >= rpg.actor.Traversal.CHARGE_LEVEL && p.grounded && !aiming(p) && !g.carrying.busy(p);
        chargeTime = p.charging ? chargeTime + dt : 0;
        // (the bodies' movers hold people a little apart, and check the run as they meet: the charge is read from the
        // sprint itself, at anything over a walk, along the way the run is going)
        if (p.charging && speedNow > g.cfg.walkSpeed * 1.1f) max *= barge(p, bvx, bvz, speedNow);
        if (p.charging && speedNow > g.cfg.walkSpeed * 1.3f) max *= burst(p, bvx, bvz);
        // Cover supplies proportional correction near its line and peek target. Turning
        // every small correction into full walking speed makes the body hunt back and forth.
        float want = moving ? max * (coverMovement ? l : 1) : 0;
        // a body gathers speed over a few strides and sheds it in a step or two: weight without the slide (it used to coast
        // a metre or more after a sprint at 7 m/s per second of braking)
        float accel = p.sprinting ? (sprintTime < 0.6f ? 7f : 9f) : p.running ? 12f : 14f;
        float decel = wasSprinting || speedNow > g.cfg.walkSpeed * 1.15f ? 26f : 32f;
        if (c.staggered > 0) decel = 22f;
        accel *= 0.55f + 0.45f * burden;
        if (!p.grounded) { accel *= 0.15f; decel *= 0.15f; }
        float nvx, nvz;
        if (speedNow > 0.5f && moving && !strafe) {
            // carried round an arc: the heading turns at a rate that falls as speed rises
            float cur = (float) Math.atan2(bvx, bvz), wantAng = (float) Math.atan2(dx, dz), diff = Actor.wrap(wantAng - cur);
            float rate = p.sprinting ? 4.5f : p.running ? 9f : 14f;
            float ns;
            if (Math.abs(diff) > 2.3f && speedNow > g.cfg.walkSpeed + 0.2f) ns = approach(speedNow, 0, decel * dt);    // reversing at speed: it brakes first
            else {
                cur += Math.max(-rate * dt, Math.min(rate * dt, diff));
                // a sharp turn is paid for in speed (the feet dig in round it), not slid round at full pace
                float turning = Math.min(1, Math.abs(diff) / 1.6f);
                float inTurn = want * (1 - (p.sprinting ? 0.35f : 0.5f) * turning);
                ns = approach(speedNow, inTurn, (inTurn > speedNow ? accel : decel) * dt);
            }
            nvx = (float) Math.sin(cur) * ns; nvz = (float) Math.cos(cur) * ns;
        } else {
            // from rest, or strafing: the velocity itself goes toward the wish, still at the body's acceleration
            float wx = moving ? dx / Math.max(1e-3f, l) * want : 0, wz = moving ? dz / Math.max(1e-3f, l) * want : 0;
            float ex = wx - bvx, ez = wz - bvz, el = (float) Math.hypot(ex, ez);
            float a = (moving && (wx * bvx + wz * bvz) >= 0 ? accel : decel) * dt;
            if (el <= a) { nvx = wx; nvz = wz; } else { nvx = bvx + ex / el * a; nvz = bvz + ez / el * a; }
        }
        if (c.dodgeT > 0) { nvx = c.dodgeX * g.cfg.dodgeSpeed; nvz = c.dodgeZ * g.cfg.dodgeSpeed; }
        // (0.3.6) wading in running water: the current leans on the legs, the more the deeper they stand in it
        if (p.swimMode == rpg.actor.Swimming.WADE) {
            float[] flow = g.fluids.flow(p.x, p.y + 0.3f, p.z);
            float share = g.swimming.wadeShare(p) * rpg.actor.Swimming.WADE_FLOW;
            nvx += flow[0] * share; nvz += flow[1] * share;
        }
        // a jump press is held for a moment (pressed just before landing, or while a swing finishes, it still jumps), and
        // the feet count as planted a moment after leaving an edge; the late part of a swing's recovery may be jumped out of
        if (in.jump) jumpBuffer = 0.18f; else jumpBuffer = Math.max(0, jumpBuffer - dt);
        if (p.grounded) lastGrounded = g.time;
        boolean free = c.staggered <= 0 && c.dodgeT <= 0 && (c.phase == Actor.Combat.Phase.IDLE || c.phase == Actor.Combat.Phase.RECOVER && c.t >= c.recover * 0.4f);
        boolean jump = jumpBuffer > 0 && free && (p.grounded || g.time - lastGrounded < 0.12) && g.time - lastJump > 0.3;
        if (jump) { jumpBuffer = 0; lastJump = g.time; lastGrounded = -9; if (c.phase != Actor.Combat.Phase.IDLE) c.cancel(); }
        // (0.3.0) the engine's own climbing of a ladder cell (any way one faced) is not the player's: Ladders is
        p.onLadder = false;
        g.game.commands().moverInput(p.body, nvx, nvz, 0, jump ? g.cfg.jumpSpeed : 0, 80, p.sneaking ? astratto.bridge.AstrattoNative.MOVER_CROUCH : 0);
        // a footfall each time a foot is planted, in step with the gait the figure walks
        float speed = (float) Math.hypot(nvx, nvz);
        if (speed > Gait.STILL && p.grounded) {
            // (0.4.6) the figure's own feet when it is drawn (third person, a mirror); the gait's clock when it is not
            int planted = p.newFootPlants();
            if (planted < 0) stepClock += dt * Gait.steps(speed, p.sneaking);
            else stepClock = planted > 0 ? 1 : Math.min(stepClock, 0.99f);
            if (stepClock >= 1) {
                stepClock -= 1;
                float force = p.sprinting ? 1f : 0.3f + 0.5f * Math.min(1, speed / g.cfg.runSpeed);
                if (g.sfx != null) g.sfx.footstep(p, force);
                g.footfall(p, force);
                g.noise(p, p.x, p.y, p.z, (p.sprinting ? 9 : p.sneaking ? 0.8f : speed > 3 ? 5 : 2) * (g.city == null ? 1 : 2 - g.city.needs.help('n')), 0.2f);
            }
        } else stepClock = 0.5f;
    }

    /** How long the present shoulder charge has been kept up (s). */
    private float chargeTime;

    /** A crossbow's trigger pressed before it was shouldered: it fires as soon as it is up. */
    private boolean crossbowQueued;
    /** Whether the aim key is held with a gun or crossbow in hand (aimed fire is steadier). */
    public boolean aimHeld;
    /** (DarkProject) Automatic weapons keep firing while the trigger is held (the game layer names them). */
    public static java.util.function.Predicate<ItemDef> automatic;

    /**
     * (0.3.1, gamefixes: a charge should barge through doors and bust through glass) what stands in the charge's way a
     * stride ahead: a pane of glass at body height is burst through (shards out the far side, the law's for a pane in
     * town); a shut door is shouldered open - flung wide, a latch or a lock torn - and a door barged in someone else's
     * house is forced entry. Each slows the charge a little. Returns the speed kept.
     */
    private float burst(Player p, float vx, float vz) {
        float sp = (float) Math.hypot(vx, vz);
        if (sp < 0.1f) return 1;
        float dx = vx / sp, dz = vz / sp, keep = 1;
        float ax = p.x + dx * (p.radius + 0.45f), az = p.z + dz * (p.radius + 0.45f);
        int bx = (int) Math.floor(ax), bz = (int) Math.floor(az);
        // glass: every pane at the body's height in that column goes
        for (int y = (int) Math.floor(p.y + 0.2f); y <= (int) Math.floor(p.y + p.height - 0.1f); y++) {
            if (!g.glass.isGlass(bx, y, bz)) continue;
            g.glass.shatter(bx, y, bz, ax, y + 0.5f, az, dx, 0.1f, dz, 1.8f, p);
            keep = Math.min(keep, 0.85f);
            if (p.hp > 2) g.combat.environmentalDamage(p, 1, "broken glass");
        }
        // a door: shouldered open
        for (var o : g.objects.all()) {
            if (!(o instanceof rpg.objects.Door d) || d.open || d.removed) continue;
            boolean here = false;
            for (int[] c : d.cells) if (c[0] == bx && c[1] == bz) { here = true; break; }
            if (!here || Math.abs(p.y - rpg.world.Ground.at(p.x, p.z)) > 1.5f && Math.abs(p.y - d.y) > 1.5f) continue;
            boolean forced = d.locked;
            if (forced) d.setLocked(g, false);
            d.setOpen(g, true, p, g.state.newRequestId());
            d.knock(g, ax, az, dx, dz);
            keep = Math.min(keep, forced ? 0.55f : 0.75f);
            if (g.sfx != null) g.sfx.play("door", d.x, d.y, d.z, 1.0f, 0.7f, 24);
            g.noise(p, d.x, d.y, d.z, 16, forced ? 0.85f : 0.6f);
            var ev = g.state.commit("DoorBarged", p.id, d.id, d.jurisdiction(), 0, d.name + (forced ? " (lock forced)" : ""));
            if (forced && d.owner() != 0 && d.owner() != p.id && !Places.OUTSIDE.equals(d.jurisdiction())) g.law.crime(p, "VANDALISM", d.owner(), 10, null, ev.id());
            break;
        }
        return keep;
    }

    /** Who was barged and when (each once a second at most), so a charge through a crowd strikes each body once. */
    private final java.util.Map<Long, Double> barged = new java.util.HashMap<>(), chargeCrime = new java.util.HashMap<>();
    /** (0.4.6) Shoves given each person lately {count, when last}: how many are let go, and how long (s) they are remembered. */
    private final java.util.Map<Long, double[]> shoves = new java.util.HashMap<>();
    static final int SHOVE_TOLERANCE = rpg.Tuning.i("law.shoveTolerance", 3);
    static final double SHOVE_MEMORY = rpg.Tuning.f("law.shoveMemory", 120f);

    /**
     * The shoulder charge's contact: anyone close ahead in the line of the run is knocked aside - an ordinary townsman
     * off their feet, a fighter (the police, a brute) sent reeling - the impulse along the run, the charger's stride
     * checked a little by each. Bumping people about is disorderly conduct where it is seen. Returns the speed kept.
     */
    private float barge(Player p, float vx, float vz, float speed) {
        float dx = vx / speed, dz = vz / speed, kept = 1;
        for (Actor o : g.actors()) {
            if (o == p || !o.alive || o.dummy || o.reacting || o instanceof rpg.animal.Animal) continue;
            if (o instanceof rpg.ai.Npc n && !n.loaded) continue;
            float ox = o.x - p.x, oz = o.z - p.z;
            // in the corridor the run sweeps: ahead within a stride, and no further to the side than the two bodies' width
            // (the bodies' own movers keep them a little apart, so contact is read from just short of touching)
            float ahead = ox * dx + oz * dz, aside = Math.abs(ox * dz - oz * dx);
            if (ahead <= 0 || ahead > p.radius + o.radius + 0.95f || aside > p.radius + o.radius + 0.3f || Math.abs(o.y - p.y) > 1.2f) continue;
            Double last = barged.get(o.id);
            if (last != null && g.time - last < 1.0) continue;
            barged.put(o.id, g.time);
            p.chargeAt = g.time;
            // only a charge run long enough topples anyone; fresh, it jostles even a townsman aside on his feet
            // (0.4.6, gamefixes: people got angry at a single sprint shove) the first shoves are shrugged off - jostled aside
            // on their feet, with a word; only the one that makes it a habit (the third inside a while) is taken badly
            boolean tolerated = false;
            if (o instanceof rpg.ai.Npc tn) {
                double[] tally = shoves.computeIfAbsent(tn.id, k -> new double[]{0, -1e9});
                if (g.time - tally[1] > SHOVE_MEMORY) tally[0] = 0;
                tally[0]++; tally[1] = g.time;
                tolerated = tally[0] < SHOVE_TOLERANCE;
            }
            boolean sturdy = tolerated || (o instanceof rpg.ai.Npc n ? n.combatant() : true) || chargeTime < rpg.actor.Traversal.CHARGE_KNOCKDOWN;
            float heft = 0.6f + p.skills.level(Skill.STRENGTH) / 99f * 0.6f;
            // the blow lands on their chest along the run, a little to the side the charger's shoulder leads with
            float side = 0.25f;
            float ix = dx + -dz * side, iz = dz + dx * side;
            if (tolerated) g.reactions.struck(o, ix, 0.05f, iz, 30 * heft, 0.6f, o.x - dx * 0.2f, o.chestY(), o.z - dz * 0.2f);
            else if (sturdy) g.reactions.struck(o, ix, 0.15f, iz, 70 * heft, 1.2f, o.x - dx * 0.2f, o.chestY(), o.z - dz * 0.2f);
            else g.reactions.barged(o, ix, iz, 120 * heft);
            o.cs.cancel();
            kept *= sturdy ? 0.72f : 0.85f;
            p.stamina = Math.max(0, p.stamina - 4);
            if (g.sfx != null) g.sfx.play("punch", o.x, o.chestY(), o.z, 0.7f);
            var ev = g.state.commit("ShoulderCharge", p.id, o.id, rpg.world.Places.jurisdiction(o.x, o.z), 0, (sturdy ? "sent reeling: " : "knocked down: ") + o.name);

            if (o instanceof rpg.ai.Npc n) {
                // (0.4.6, gamefixes: people got angry at a single sprint shove) the first shoves are shrugged off with a word;
                // only the one that makes it a habit - the third inside a while - is taken badly (a fight, the law)
                if (tolerated) { g.ai.say(n, shoves.get(n.id)[0] < 2 ? (n.watch() ? "Careful, there." : "Easy!") : (n.watch() ? "Watch yourself." : "Hey - again?")); continue; }
                g.ai.say(n, n.watch() ? "Oi! Mind where you're going!" : sturdy ? "Watch it!" : "Ow! What was that for?");
                // an outlaw or a brute takes it as the start of a fight; the police and the townsfolk take it up with the law
                if (n.combatant() && !n.watch()) { n.cs.lastAttacker = p.id; n.cs.lastHurt = g.time; }
                // knocking people about is disorderly conduct where it is seen (once in a while per person), whatever is in hand
                Double charged = chargeCrime.get(n.id);
                if (g.law.unlawful(p, n) && (charged == null || g.time - charged > 15)) { chargeCrime.put(n.id, g.time); g.law.crime(p, "DISORDERLY", n.id, 0, null, ev.id()); }
            }
        }
        if (barged.size() > 64) barged.values().removeIf(t -> g.time - t > 5);
        return kept;
    }

    /**
     * Where the body faces: the aim while aiming (fast while a blow starts or a guard rises), otherwise the way it goes;
     * standing, it turns to the aim only when the head can no longer follow it.
     */
    /** Who a melee blow is meant for: the nearest body within the weapon's reach (and a step) inside a cone about the aim. */
    private Actor meleeMark(Player p) {
        float reach = rpg.combat.CombatSystem.reach(p) + 0.6f;
        Actor best = null; float bestScore = Float.MAX_VALUE;
        for (Actor a : g.actors()) {
            if (a == p || !a.alive || a.dummy) continue;
            float dx = a.x - p.x, dz = a.z - p.z, d = (float) Math.hypot(dx, dz);
            if (d > reach || d < 0.05f || Math.abs(a.y - p.y) > 1.2f) continue;
            float off = Math.abs(Actor.wrap((float) Math.atan2(-dx, -dz) - p.aimYaw));
            if (off > 0.8f) continue;
            float score = d + off * 1.5f;
            if (score < bestScore) { bestScore = score; best = a; }
        }
        return best;
    }

    private void face(Player p, float dt) {
        float speed = (float) Math.hypot(p.vx, p.vz);
        Actor.Combat c = p.cs;
        if (quickTurn > 0) {
            p.turnToward(quickYaw, (float) Math.PI / 0.28f, dt);
            camYaw = Actor.wrap(camYaw + Actor.wrap(quickCam - camYaw) * Math.min(1, dt / Math.max(dt, quickTurn)));
            return;
        }
        // a blow thrown at someone close in front squares the body up to them (a soft lock, as street fighting has it): the
        // shoulder camera's crosshair passes beside a body that near, and the swing went to the wall behind it
        Actor mark = c.move != null && (c.phase == Actor.Combat.Phase.WINDUP || c.phase == Actor.Combat.Phase.ACTIVE) ? meleeMark(p) : null;
        if (mark != null) p.turnToward((float) Math.atan2(-(mark.x - p.x), -(mark.z - p.z)), 16f, dt);
        else if (strafing(p)) p.turnToward(p.aimYaw,c.phase == Actor.Combat.Phase.WINDUP || c.blocking ? 16f: 11f, dt);
        else if (speed > 0.4f) p.turnToward((float) Math.atan2(-p.vx, -p.vz), p.sprinting ? 7f : 14f, dt);
        // at work on something (a fire, a forge, a fishing spot): the body turns to face it
        else if (p.working != null && p.working.target instanceof rpg.interact.WorldObject o && Math.hypot(o.x - p.x, o.z - p.z) > 0.2)
            p.turnToward((float) Math.atan2(-(o.x - p.x), -(o.z - p.z)), 6f, dt);
        // Standing in third person, looking moves the head; the feet turn with movement or an action.
    }

    private static float approach(float v, float to, float step) { return Math.abs(to - v) <= step ? to : v + Math.signum(to - v) * step; }

    /** The camera behind the chosen shoulder, pulled in front of walls. Then the aim. */
    /** Which shoulder the camera looks over: 1 the right, -1 the left. */
    public float shoulder = 1;
    /** Eye to the glass: asked for, and how far there (0..1). Let go of the aim and it's over, he's back on his shoulder. */
    private boolean sight; public float through;
    public void sightView() { sight = !sight && glass() != null; }
    /** What he could be looking through this second, or null. Reloading, cuffed, dead, in a menu: null. */
    public String glass() {
        Player p = g.player; var gun = g.city == null ? null : g.city.loadout.drawn(); boolean up = gun != null && aimHeld && !p.sheathed && p.alive && !p.reacting && p.restraint == 0 && p.riding == 0 && p.gunReloadU(g.time) < 0 && !(g.ui != null && g.ui.modal());
        return up ? dark.item.Guns.glass(gun) : null;
    }
    private void placeCamera(Player p) { placeCamera(p,true); }
    public void syncCamera() {
        if(g.death.active)g.death.camera(this);else placeCamera(g.player,false);
    }
    private void placeCamera(Player p,boolean focus) {
        float grab = p.sharkHold;
        float pitch = camPitch + (-.54f-camPitch)*grab;
        float yaw = camYaw + grab*.86f;
        float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        fx = (float) -Math.sin(yaw) * cp; fy = sp; fz = (float) -Math.cos(yaw) * cp;
        float ex = p.x, ey = p.alive ? p.eyeY() : p.y + 0.5f, ez = p.z;
        if (sight && glass() == null) sight = false;
        if (focus) through = sight ? Math.min(1, through + (float) g.lastDt / .16f) : Math.max(0, through - (float) g.lastDt / .12f);
        {
            float rx = (float) Math.cos(camYaw), rz = (float) -Math.sin(camYaw);
            float side = 0.55f * shoulder * (1 - through) + g.city.cover.lean();
            float px = ex + rx * side, py = ey + 0.15f * (1 - through), pz = ez + rz * side;
            if (!g.vox.clear(ex, ey, ez, px, py, pz)) { px = ex; py = ey + 0.15f; pz = ez; }
            float back = (p.camDist + (p.riding != 0 ? 2.0f : 0) + grab*1.35f) * (1 - through);
            Voxels.Hit h = g.vox.ray(px, py, pz, -fx, -fy, -fz, back + 0.3f, false);
            if (h.hit) back = Math.min(back, Math.max(0.3f, h.dist - 0.3f));
            cx = px - fx * back; cy = py - fy * back; cz = pz - fz * back;
        }
        // aim: from the eyes at whatever the crosshair falls on - the world, or a body standing in front of it (0.3.0: the
        // bodies were left out, so with the shoulder camera a shot at someone flew past them to the wall behind)
        Voxels.Hit h = g.vox.ray(cx, cy, cz, fx, fy, fz, 80, false);
        float t = h.hit ? h.dist : 80;
        t = Math.min(t, bodyOnRay(p, cx, cy, cz, fx, fy, fz, t));
        p.aimPoint[0] = cx + fx * t; p.aimPoint[1] = cy + fy * t; p.aimPoint[2] = cz + fz * t; p.aimAt = g.time;
        p.aimEye[0] = ex; p.aimEye[1] = ey; p.aimEye[2] = ez;
        float ax = cx + fx * t - ex, ay = cy + fy * t - ey, az = cz + fz * t - ez;
        if (Math.sqrt(ax * ax + ay * ay + az * az) < 1.5f) { ax = fx; ay = fy; az = fz; }
        aimYaw = (float) Math.atan2(-ax, -az);
        aimPitch = (float) Math.atan2(ay, Math.hypot(ax, az));
        if(focus)g.interact.computeFocus(p, cx, cy, cz, fx, fy, fz);
        ringside(p, focus); acrossFrom(p, focus);
        if (g.staged != null) g.staged.accept(this);
    }
    /** How far the camera's gone over to watching the fight. */
    private float ringside;
    /** Chris: in a scrap you could only see your own back. Out to the side and in close, so you get to see his face when it lands. */
    private void ringside(Player p, boolean tick) {
        Actor t = p.alive && p.riding == 0 && g.city != null ? g.city.melee.rival(p) : null;
        float d = t == null ? 9 : (float) Math.hypot(t.x - p.x, t.z - p.z), ahead = t == null ? 0 : ((t.x - p.x) * (float) -Math.sin(camYaw) + (t.z - p.z) * (float) -Math.cos(camYaw)) / Math.max(.05f, d);
        float want = t == null ? 0 : Math.clamp((ahead - .2f) / .5f, 0, 1) * Math.clamp((3.4f - d) / .8f, 0, 1);
        if (tick) ringside += (want - ringside) * (1 - (float) Math.exp(-(float) g.lastDt / (want > ringside ? .1f : .22f)));
        if (ringside < .004f || t == null && !tick && ringside < .02f) return;
        // off the line between them, not off the mouse: slip round him and the view slips with you. the mouse still gets a say
        float line = t == null ? ringLine : (float) Math.atan2(p.x - t.x, p.z - t.z), to = line + .12f * Actor.wrap(camYaw - line);
        if (ringside < .03f) ringLine = camYaw; else if (tick && t != null) ringLine += Actor.wrap(to - ringLine) * (1 - (float) Math.exp(-(float) g.lastDt / .13f));
        if (tick && t != null) ringD += (d - (g.city.melee.slipped(p) ? .6f : 0) - ringD) * (1 - (float) Math.exp(-(float) g.lastDt / .15f));   // nose to nose they hide each other, so get right round the side
        float k = ringside, tight = Math.clamp(1.5f - ringD, 0, .7f), side = (2.4f + 1.1f * tight) * shoulder, back = .3f - .7f * tight, rx = (float) Math.cos(ringLine), rz = (float) -Math.sin(ringLine), bx = (float) Math.sin(ringLine), bz = (float) Math.cos(ringLine);
        float ex = p.x, ey = p.eyeY(), ez = p.z, wx = ex + rx * side + bx * back, wy = ey + .34f - fy * back * .8f, wz = ez + rz * side + bz * back, l = (float) Math.sqrt((wx - ex) * (wx - ex) + (wy - ey) * (wy - ey) + (wz - ez) * (wz - ez));
        Voxels.Hit h = g.vox.ray(ex, ey, ez, (wx - ex) / l, (wy - ey) / l, (wz - ez) / l, l + .25f, false);
        if (h.hit) { float s = Math.max(.25f, h.dist - .25f) / l; wx = ex + (wx - ex) * s; wy = ey + (wy - ey) * s; wz = ez + (wz - ez) * s; if (s < .55f) k *= s / .55f; }   // no room, no fancy angles
        cx += (wx - cx) * k; cy += (wy - cy) * k; cz += (wz - cz) * k;
        if (t != null) { ringX = (p.x + t.x) * .5f; ringY = p.y + p.height * .72f; ringZ = (p.z + t.z) * .5f; }
        float mx = ringX - cx, my = ringY - cy, mz = ringZ - cz, ml = Math.max(.1f, (float) Math.sqrt(mx * mx + my * my + mz * mz)), q = .85f * k;
        float ny = my / ml; fx += (mx / ml - fx) * q; fz += (mz / ml - fz) * q; fy += (ny - fy) * q * .7f;
        float n = (float) Math.sqrt(fx * fx + fy * fy + fz * fz); fx /= n; fy /= n; fz /= n;
    }
    /** Who you're haggling with, and how far the camera's come round to look at the both of you. */
    private float across, acrossYaw; private final float[] acrossAt = new float[3];
    /** Chris, I shot this and couldn't see nothing but my own back and his haircut. Now it's side on, and high enough that the panel don't sit on his face. */
    private void acrossFrom(Player p, boolean tick) {
        var d = p.alive && g.ui != null ? g.ui.open() : null; Actor t = d == null || d.haggle == null || d.npc == 0 ? null : g.actor(d.npc); if (t != null && t.distTo(p) > 6) t = null;
        if (tick) across += ((t == null ? 0 : 1) - across) * (1 - (float) Math.exp(-(float) g.lastDt / .16f)); if (across < .004f) return;
        if (t != null) { acrossYaw = (float) Math.atan2(p.x - t.x, p.z - t.z); acrossAt[0] = (p.x + t.x) * .5f; acrossAt[1] = p.y + p.height * .86f; acrossAt[2] = (p.z + t.z) * .5f; }
        float ax = acrossAt[0], ay = acrossAt[1], az = acrossAt[2], best = -1, gx = 0, gz = 0, room = 0, far = 2.5f + (t == null ? 0 : Math.max(0, t.distTo(p) - 1.5f) * .6f);
        for (int s = 0; s < 2; s++) {   // whichever side's got the room, yours first
            float a = acrossYaw + (s == 0 ? 1 : -1) * shoulder * 1.12f, nx = (float) Math.sin(a), nz = (float) Math.cos(a); Voxels.Hit h = g.vox.ray(ax, ay, az, nx, 0, nz, far + .25f, false); float r = h.hit ? Math.max(.3f, h.dist - .25f) : far;
            if (r > best + .6f) { best = r; gx = nx; gz = nz; room = r; }
        }
        float k = across * Math.clamp((room - .9f) / .8f, 0, 1), tilt = .3f; cx += (ax + gx * room - cx) * k; cy += (ay + .1f - cy) * k; cz += (az + gz * room - cz) * k;
        fx += (-gx * (float) Math.cos(tilt) - fx) * k; fz += (-gz * (float) Math.cos(tilt) - fz) * k; fy += (-(float) Math.sin(tilt) - fy) * k;
        float n = Math.max(.01f, (float) Math.sqrt(fx * fx + fy * fy + fz * fz)); fx /= n; fy /= n; fz /= n;
    }
    private float ringX, ringY, ringZ, ringLine, ringD = 1.4f;

    /** The nearest living body (an upright capsule, not the player's own) the camera's ray passes through short of max. */
    private float bodyOnRay(Player p, float ox, float oy, float oz, float dx, float dy, float dz, float max) {
        float best = max;
        for (Actor o : g.actors()) {
            if (o == p || !o.alive) continue;
            float rx = o.x - ox, rz = o.z - oz, hl = dx * dx + dz * dz;
            if (hl < 1e-6f) continue;
            // closest approach of the ray to the capsule's axis, in the ground plane
            float t = (rx * dx + rz * dz) / hl;
            if (t < 0.6f || t > best) continue;
            float ex = ox + dx * t - o.x, ez = oz + dz * t - o.z, r = o.radius * 1.05f, d2 = ex * ex + ez * ez;
            if (d2 > r * r) continue;
            // the entry into the cylinder, then whether the ray is within the body's height there
            float back = (float) Math.sqrt((r * r - d2) / hl), enter = Math.max(0.6f, t - back);
            float y = oy + dy * enter;
            if (y < o.y || y > o.y + o.height) { float y2 = oy + dy * t; if (y2 < o.y || y2 > o.y + o.height) continue; enter = t; }
            best = Math.min(best, enter);
        }
        return best;
    }

    /** Menus and respawns must not turn an old held button into a new attack on release. */
    public void cancelHandInput() { queuedMelee = null; mainWas = offWas = false; mainHeld = 0; }

    public void snapTo(float yaw) { camYaw = yaw; g.player.yaw = yaw; g.player.aimYaw = yaw; cancelHandInput(); }
}
