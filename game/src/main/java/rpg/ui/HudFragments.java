package rpg.ui;

import astratto.bridge.AstrattoNative;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.system.MemoryUtil;
import rpg.Chat;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.actor.Actor;
import rpg.actor.Player;
import rpg.ai.Brain;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.ai.Stealth;
import rpg.interact.Interactable;
import rpg.interact.Option;
import rpg.interact.Work;
import rpg.interact.WorldObject;
import rpg.objects.Container;
import rpg.objects.Fixtures;
import rpg.objects.Furniture;
import rpg.render.Fx;
import rpg.skill.Skill;
import rpg.skill.XpTable;
import rpg.state.DomainEvent;
import rpg.world.Blocks;
import rpg.world.Places;

/**
 * The world's HUD fragments: what floats over the world (names, speech bubbles, hit splats), the prompt at the
 * crosshair, the minimap, the vitals, XP drops, the wanted and combat read-outs, the chat, the dialogue card, the
 * context menu and the developer inspectors. Each is wanted only while its state is live.
 */
public final class HudFragments {
    /** (0.4.7) Minimap dots for wild animals: the big hunters (dire wolves, wolves, bears, lions) and everything else. */
    static final int PREDATOR = 0xFFF08A24, WILDLIFE = 0xB0D8C890;

    private HudFragments() { }

    static void register(Hud hud) {
        Rpg g = hud.g;
        hud.add(new Overlays(hud));
        hud.add(new Prompt(hud));
        hud.add(Fragment.of("death", 0, 0, () -> !g.player.alive, (ui, x, y) -> deathScreen(hud, ui)));
        hud.add(Fragment.of("arrested", 0, 0, () -> arrestShowing(hud), (ui, x, y) -> arrestScreen(hud, ui)));
        hud.add(new SneakMeter(hud));
        hud.add(new Target(hud)).wake("combat").linger(5);
        hud.add(new WorkBar(hud));
        hud.add(new DialogueCard(hud));
        hud.add(new OfferCard(hud));
        hud.add(new PauseCard(hud));
        hud.add(new MenuFrag(hud));
        hud.add(new Inspector(hud, "ai", 440, () -> hud.aiInspector, "AI inspector", HudFragments::aiLines));
        hud.add(new Inspector(hud, "state", 480, () -> hud.stateInspector, "World state inspector", HudFragments::stateLines));
        hud.add(new Inspector(hud, "telemetry", 820, () -> hud.telemetry, "Combat telemetry", HudFragments::telemetryLines));
    }

    /** A five-pointed outline star (the map's markers). */
    static void star(Ui2D ui, float cx, float cy, float r, int col) {
        for (int k = 0; k < 5; k++) {
            double a0 = -Math.PI / 2 + k * 2 * Math.PI / 5, a1 = a0 + 2 * Math.PI / 5 * 2;
            ui.line(cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, 2, col);
        }
    }

    private static float ease(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }


    /** The death's card (SKALETECH): red, the heart slowing at the edges. */
    static final astratto.skaletech.Ending DEATH = astratto.skaletech.Ending.death(rpg.PlayerDeath.RAGDOLL, rpg.PlayerDeath.FREEZE);
    static void deathScreen(Hud hud, Ui2D ui) {
        var d = hud.g.death;
        if (!d.active) return;
        boolean reduced = hud.settings != null && hud.settings.values.reducedMotion;
        card(ui, hud.w, hud.h, DEATH, DEATH.at(d.elapsed(), reduced), "D E A D", d.killerName == null ? null : "Killed by " + d.killerName);
    }

    // ------------------------------------------------------------------ the arrest: blue, the lights going round
    /** Seconds the arrest card holds after the cuffs are on (booking happens underneath it). */
    static final float ARREST_HOLD = 2.8f;
    static final astratto.skaletech.Ending ARREST = astratto.skaletech.Ending.arrest(dark.law.Arrests.CUFF, ARREST_HOLD);
    private static long arrestFrom = -1;
    /** Real seconds into the arrest card (booking can move the world's clock, so it keeps its own); -1 when not showing. */
    public static float arrestT() { return arrestFrom < 0 ? -1 : (System.nanoTime() - arrestFrom) / 1e9f; }
    static boolean arrestShowing(Hud hud) {
        var a = hud.g.city == null ? null : hud.g.city.arrests;
        if (a == null) return false;
        boolean cuffing = a.phase == dark.law.Arrests.Phase.CUFFING;
        if (cuffing && arrestFrom < 0) arrestFrom = System.nanoTime();
        if (!cuffing && arrestFrom >= 0 && (ARREST.done(arrestT()) || String.valueOf(a.lastEnd).startsWith("aborted"))) arrestFrom = -1;
        return arrestFrom >= 0;
    }
    static void arrestScreen(Hud hud, Ui2D ui) {
        float t = arrestT();
        if (t < 0) return;
        boolean reduced = hud.settings != null && hud.settings.values.reducedMotion;
        var a = hud.g.city.arrests;
        card(ui, hud.w, hud.h, ARREST, ARREST.at(t, reduced), "A R R E S T E D", a.officerName == null ? null : "Taken in by Officer " + a.officerName);
    }

    /**
     * Draws a SKALETECH ending card's frame: side lights (if the scheme has them), the soak at the edges, the wash, the
     * letterbox, then the title - a feathered matte, the word settling into
     * register, a rule drawn out from the middle - and the line beneath it.
     */
    static void card(Ui2D ui, float w, float h, astratto.skaletech.Ending e, astratto.skaletech.Ending.Frame f, String word, String sub) {
        var c = e.scheme;
        if (c.light() != 0) {
            side(ui, w, h, true, c.light(), 0.55f * f.left());
            side(ui, w, h, false, c.light(), 0.55f * f.right());
            // the other colour of the bar, faint, on the off beat: it reads as a police bar, not a blue room
            if (c.lightOff() != 0) side(ui, w, h, f.right() > f.left(), c.lightOff(), 0.08f * Math.abs(f.left() - f.right()));
        }
        edges(ui, w, h, c.edge(), f.edge(), f.edgeReach());
        if (f.wash() > 0) ui.rect(0, 0, w, h, Style.fade(0xFF000000 | c.wash(), f.wash()));
        letterbox(ui, w, h, f.letterbox(), 0x000000);
        if (!f.titled()) return;
        boolean arrest = c.light() != 0;
        float s = f.title(), cx = w * .5f, cy = h * .36f;
        float size = Math.min(h * .137f, w * .72f / ui.width(ui.splash, word, 1));
        float arrival = f.split();
        size *= 1 + (arrest ? -.06f : .18f) * arrival;
        float tw = ui.width(ui.splash, word, size);
        float x = cx - tw / 2 + (arrest ? -arrival * size * .4f : 0);
        float y = cy - size * .58f + (arrest ? 0 : arrival * size * .18f);
        // Feather the matte around the attribution as well as the title.
        for (int i = 0; i < 24; i++) {
            float half = size * (1.52f - i * .042f);
            ui.rect(0, cy + size * .16f - half, w, half * 2, Style.fade(0xFF000000 | c.band(), s * .063f));
        }
        ui.text(ui.splash, word, x + 2, y + 5, size, Style.fade(0xFF000000, s * .85f));
        ui.text(ui.splash, word, x, y + size * .033f, size, Style.fade(0xFF000000 | c.accent(), s * .86f));
        ui.text(ui.splash, word, x, y, size, Style.fade(0xFF000000 | c.face(), s));
        float length = tw * .49f * f.rule(), ry = cy + size * .60f;
        if (length > 1) {
            int color = Style.fade(0xFF000000 | c.rule(), s);
            float gap = size * .15f;
            for (int side = -1; side <= 1; side += 2) {
                float start = cx + side * gap;
                ui.line(start, ry, start + side * length, ry, 2, color);
                float end = start + side * length;
                ui.rect(end - 2, ry - 3, 4, 6, color);
            }
            if (arrest) {
                for (int side : new int[]{-1, 1}) ui.ring(cx + side * gap * .41f, ry, gap * .35f, 2, color);
            } else {
                ui.line(cx - gap, ry, cx - gap * .33f, ry, 2, color);
                ui.line(cx - gap * .33f, ry, cx, ry - gap * .68f, 2, color);
                ui.line(cx, ry - gap * .68f, cx + gap * .35f, ry + gap * .4f, 2, color);
                ui.line(cx + gap * .35f, ry + gap * .4f, cx + gap, ry, 2, color);
            }
        }
        if (sub != null && f.sub() > 0) {
            float fs = Math.min(Math.min(26, h * .028f), w * .82f / ui.width(ui.body, sub, 1));
            ui.flatCentered(ui.body, sub, cx + 1, ry + fs * .79f + 2, fs, Style.fade(0xFF000000, f.sub()));
            ui.flatCentered(ui.body, sub, cx, ry + fs * .79f, fs, Style.fade(0xFF000000 | c.sub(), f.sub()));
        }
    }

    // ------------------------------------------------------------------ the pieces the cards are drawn with
    /** Colour soaking in from all four edges (a vignette in rgb), reach the share of the screen it covers. */
    static void edges(Ui2D ui, float w, float h, int rgb, float strength, float reach) {
        if (strength <= 0.003f) return;
        // nested frames, each band one step deeper: the colour thickens toward the edge with no seam between steps
        int steps = 14;
        float rx = w * reach * 0.5f, ry = h * reach * 0.5f, a = Math.min(1, strength * 0.16f);
        int col = Style.fade(0xFF000000 | rgb, a);
        for (int i = 0; i < steps; i++) {
            float k = (float) Math.pow(i / (float) steps, 1.6), x = rx * (1 - k), y = ry * (1 - k);
            ui.rect(0, 0, w, y, col); ui.rect(0, h - y, w, y, col);
            ui.rect(0, y, x, h - 2 * y, col); ui.rect(w - x, y, x, h - 2 * y, col);
        }
    }
    /** Colour washing in from one side only (a light off to that side). */
    static void side(Ui2D ui, float w, float h, boolean leftSide, int rgb, float strength) {
        if (strength <= 0.003f) return;
        int steps = 12; float reach = w * 0.45f;
        int col = Style.fade(0xFF000000 | rgb, Math.min(1, strength * 0.17f));
        for (int i = 0; i < steps; i++) { float bw = reach * (float) Math.pow(1 - i / (float) steps, 1.5); ui.rect(leftSide ? 0 : w - bw, 0, bw, h, col); }
    }
    static void letterbox(Ui2D ui, float w, float h, float k, int rgb) {
        float bar = h * 0.11f * k;
        if (bar <= 0) return;
        ui.rect(0, 0, w, bar, 0xF0000000 | rgb);
        ui.rect(0, h - bar, w, bar, 0xF0000000 | rgb);
    }

    /**
     * A skull (gamefixes: the grave's map marker is just a skull): the cranium, cheekbones narrowing to the jaw, dark
     * sockets, the nose, a row of teeth; outlined so it reads on any ground.
     */
    static void skull(Ui2D ui, float x, float y, float s, int bone) {
        int edge = 0xE0101010, hole = 0xFF141414;
        ui.disc(x, y - s * 0.1f, s * 0.5f + 1.2f, edge);
        ui.rect(x - s * 0.3f - 1.2f, y + s * 0.1f, s * 0.6f + 2.4f, s * 0.36f + 1.2f, edge);
        ui.disc(x, y - s * 0.1f, s * 0.5f, bone);
        ui.rect(x - s * 0.3f, y + s * 0.1f, s * 0.6f, s * 0.36f, bone);
        ui.disc(x - s * 0.19f, y + s * 0.0f, s * 0.14f, hole);
        ui.disc(x + s * 0.19f, y + s * 0.0f, s * 0.14f, hole);
        ui.rect(x - s * 0.05f, y + s * 0.16f, s * 0.1f, s * 0.1f, hole);
        for (int i = -1; i <= 1; i++) ui.rect(x + i * s * 0.12f - 0.5f, y + s * 0.32f, 1, s * 0.14f, hole);
    }

    // ------------------------------------------------------------------ over the world
    static final class Overlays extends Fragment {
        private final float[] p2 = new float[3]; private boolean small, under; /** Set for a line out of a script: the picture's edges, and his chin if there's no room over his head. */ private float roof, floor, chin;
        Overlays(Hud h) { super("overlays"); }
        @Override public float width() { return 0; }
        @Override public float height() { return 0; }
        @Override public void draw(Ui2D ui, float x0, float y0) {
            Rpg g = hud.g;
            var gfx = hud.gfx;
            Dialog talk = hud.dialog;
            var lines=new java.util.ArrayList<SpeechBudget.Line>();
            var light=g.city==null?null:g.city.banter.light;
            for(Npc n:g.npcs)if(n.alive && n.loaded && n.distTo(g.player)<=(light!=null && light.featured(n)?22:18) && gfx.project(n.x,n.y+n.height+.35f,n.z,p2)) {
                boolean speaking=talk!=null && talk.npc==n.id;
                boolean hush=!speaking && light!=null && (light.muted(n) || g.city.banter.scene.talking(n));
                String words=speaking?talk.text:hush?null:hud.settings.values.subtitles?n.speech:null;
                int priority=speaking?1000:light!=null && light.featured(n)?800:g.interact.focus==n?700:switch(n.goal){case FIGHT,FLEE->400;case REPORT_CRIME,HIDE->350;case REPORT_DAMAGE,INVESTIGATE->250;default->0;};
                lines.add(new SpeechBudget.Line(n.id,words,priority,n.distTo(g.player)));
            }
            var audible=SpeechBudget.select(lines);
            placed.clear(); scripted(ui, 0);
            // whoever's got the street goes first and gets the room. Everybody else fits round that or don't get drawn
            var order=new java.util.ArrayList<>(g.npcs); if(light!=null) order.sort(java.util.Comparator.comparingInt(n->light.featured(n)?0:1));
            for (Npc n : order) {
                boolean star = light != null && light.featured(n); small = light != null && light.dim(n) && !(talk != null && talk.npc == n.id) && g.city.klasp.locked != n && n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.REPORT_CRIME;
                if (!n.alive || !n.loaded) continue;
                float d = n.distTo(g.player);
                if (d > 26 || !gfx.project(n.x, n.y + n.height + 0.35f, n.z, p2)) continue;
                boolean focus = g.city.klasp.locked == n || g.city.klasp.direct == n;
                String says = talk != null && talk.npc == n.id ? talk.text : light != null && (light.muted(n) || n.scripted > g.time) ? null : hud.settings.values.subtitles ? n.speech : null;
                float top = p2[1] - 16;
                if (d <= 18) {
                    if (focus || d < 7) {
                        // a stranger's name is not known: they are shown by what can be seen of them
                        String name = g.city.klasp.nameOf(n);
                        String tag = !focus || n.routine == null || name.equals(n.routine.title) ? "" : "  " + n.routine.title;
                        String label = name + tag;
                        float lw = ui.width(label, 12), lx = p2[0] - lw / 2;
                        ui.text(name, lx, top, 12, n.hostileToPlayer ? 0xFFFF6040 : Style.NPC);
                        if (!tag.isEmpty()) ui.text(tag, lx + ui.width(name, 12), top, 12, Style.DIM);
                        // what they think of you, if they know of you at all: a pip by the name (and a word when focused)
                        if (n.knowsPlayer && !n.hostileToPlayer) {
                            float op = g.ai.rumors.opinion(n), px = p2[0] - ui.width(label, 12) / 2 - 9;
                            int pc = op > 0.25f ? 0xFF6AC46A : op < -0.25f ? 0xFFE0574C : 0xFFB8B2A6;
                            ui.disc(px, top + 7, 4, 0xE0101010); ui.disc(px, top + 7, 3, pc);
                            if (focus) ui.centered(op > 0.5f ? "thinks well of you" : op > 0.25f ? "friendly" : op < -0.6f ? "dreads you" : op < -0.25f ? "wary of you" : "knows of you", p2[0], top + 15, 10, pc);
                        }
                    }
                    if (g.time - n.cs.lastHurt < 6 || n.goal == Brain.Goal.FIGHT) { bar(ui, p2[0], p2[1], n.hp / n.maxHp()); }
                    // (dark.law.Records) a police employee sees a resident's wanted level over their head (the HUD's star icons)
                    int ws = g.city.records.starsShown(n);
                    if (ws > 0) {
                        String icon = g.city.records.starIcon(n.id);
                        // on a dark plate so they read against sky and walls alike, above the name and below any bubble
                        float sz = d < 7 ? 24 : d < 16 ? 20 : 16, gap = 2, wdt = ws * sz + (ws - 1) * gap;
                        float sy = top - (focus || d < 7 ? 26 : 8) - sz * 0.25f, sx = p2[0] - wdt / 2;
                        ui.rect(sx - 4, sy - 3, wdt + 8, sz + 6, 0xA0101014);
                        for (int i = 0; i < ws; i++) ui.img(icon, sx + i * (sz + gap), sy, sz, 0xFFFFFFFF);
                    }
                }
                if (says != null && d <= (star ? 22 : 18) && audible.contains(n.id)) {
                    // talking: the words in the bubble, and how they are (if anything) at the bubble's side
                    float appear = says == n.speech && n.speechAt >= 0 ? (float) Math.min(Math.min(1, (g.time - n.speechAt) / 0.18), Math.max(0, (n.speechUntil - g.time) / 0.35)) : 1;
                    appear = Math.max(0.02f, appear * appear * (3 - 2 * appear));
                    boolean dialog=talk!=null && talk.npc==n.id;
                    Object source=dialog?talk:null;
                    if(n.speechTrack==null || n.dialogueSource!=source || !n.speechTrack.raw.equals(says)) {
                        n.dialogueSource=source;
                        n.speechTrack=new rpg.audio.SpeechTrack(says,n.id,dialog?g.time:n.speechAt);
                    }
                    var track=n.speechTrack;
                    int visible=track.index(g.time);
                    if(visible==0) continue;
                    voice(g, n, track, visible);
                    float bw = bubble(ui, track.prefix(g.time), p2[0], top - 4, star ? 4 : d, talk != null && talk.npc == n.id ? Npc.Voice.SAY : n.voice, appear);
                    mood(ui, n, Math.max(14, p2[0] - bw / 2 - 14), top - 20, d);
                } else if (!awareness(ui, n, p2[0], top - 14)) mood(ui, n, p2[0], top - 16, d);
            }
            for (Actor d : g.dummies) if (g.time - d.cs.lastHurt < 4 && gfx.project(d.x, d.y + 2.1f, d.z, p2)) ui.centered(d.name, p2[0], p2[1] - 16, 12, Style.NPC);
            // (0.3.6, gamefixes: fish had no health bars) a fish hurt, fighting or in the sights shows its health over it
            if (g.fishery != null) for (rpg.fishing.Fish f : g.fishery.live) {
                if (!f.alive || g.time - f.lastHurt >= 6 && g.interact.focus != f && f.state != rpg.fishing.Fish.State.DEFEND) continue;
                float d = (float) Math.hypot(f.x - g.player.x, f.z - g.player.z);
                // over the fish, or over the water above it when it is deep (its damage shows just above its back)
                float surface = g.fluids.surface(f.x, f.y + 1, f.z), over = Math.max(f.y + f.girth(), Float.isNaN(surface) ? f.y : surface) + 0.85f;
                if (d > 26 || !gfx.project(f.x, over, f.z, p2)) continue;
                if (g.interact.focus == f) {
                    float lx = p2[0] - ui.width(f.label(), 12) / 2;
                    ui.text(f.label(), lx, p2[1] - 16, 12, f.kind.attacksSwimmers() || f.state == rpg.fishing.Fish.State.DEFEND ? 0xFFFF6040 : Style.NPC);
                }
                bar(ui, p2[0], p2[1], f.hp / f.maxHp());
            }
            for (Fx.Floating f : g.fx.floating) {
                float t = (float) (g.time - f.born());
                if (!f.near(g.player.x, g.player.y, g.player.z)) continue;
                if (!gfx.project(f.x(), f.y() + t * f.rise(), f.z(), p2)) continue;
                float a = Math.max(0, Math.min(1, (1.6f - t) / 0.5f));
                boolean number = f.text().chars().allMatch(Character::isDigit);
                if (number) {
                    boolean zero = f.text().equals("0");
                    // the damage over a body: big, in Skurri, on its splat
                    ui.disc(p2[0], p2[1] + 10, 14, Style.fade(zero ? 0xFF2F5CA8 : 0xFFA82A22, a));
                    ui.flatCentered(ui.combat, f.text(), p2[0], p2[1] - 2, 23, Style.fade(0xFFFFFFFF, a));
                } else ui.centered(ui.chat, f.text(), p2[0], p2[1], 17, Style.fade(0xFF000000 | f.color(), a));   // (words: info text, Arial Narrow)
            }
            if (g.player.alive && g.time - g.player.cs.lastHurt < 6 && gfx.project(g.player.x, g.player.y + 2.15f, g.player.z, p2))
                bar(ui, p2[0], p2[1], g.player.hp / g.player.maxHp());
        }

        private static void voice(Rpg g, Actor who, rpg.audio.SpeechTrack track, int visible) {
            if (visible <= track.cursor || g.sfx == null) return;
            // Drop missed sounds after an occlusion instead of playing a burst.
            for (int j = visible - 1; j >= track.cursor; j--) {
                var beat = track.beats.get(j); if (beat.slice() < 0) continue;
                if (g.time - track.lastSound >= .03 && g.time - track.start - beat.at() < .085) { g.sfx.letter(who, beat); track.lastSound = g.time; }
                break;
            }
            track.cursor = visible;
        }
        /**
         * David: whoever a script's got talkin', the player too. bar: how much of the top and bottom's black. In a scene the HUD's off, so Hud calls this one itself.
         * He's off the picture, his words sit at that edge. Close-up with no room up top, they go under his chin, never on his face.
         */
        void scripted(Ui2D ui, float bar) {
            Rpg g = hud.g; if (g.city == null || !hud.settings.values.subtitles) return; roof = bar + 8; floor = hud.h - bar - 8; small = false;
            try {
                for (Actor a : g.city.banter.scene.speakers()) {
                    var t = a.speechTrack; if (a.speech == null || t == null) continue; int seen = t.index(g.time); if (seen == 0) continue; voice(g, a, t, seen);
                    float in = (float) Math.clamp(Math.min((g.time - a.speechAt) / .18, (a.speechUntil - g.time) / .35), .02, 1); boolean there = hud.gfx.project(a.x, a.y + a.height * .8f, a.z, p2); chin = there ? p2[1] : floor;
                    if (!there || !hud.gfx.project(a.x, a.y + a.height + .2f, a.z, p2)) { p2[0] = hud.w / 2f; p2[1] = floor; }
                    bubble(ui, t.prefix(g.time), p2[0], Math.min(p2[1] - 6, floor), 4, a.voice, in * in * (3 - 2 * in));
                }
            } finally { roof = floor = 0; under = false; }
        }
        void scene(Ui2D ui, float bar) { placed.clear(); scripted(ui, bar); }

        /**
         * How aware an NPC is of the player, over its head: a ring that fills as it grows, with "?" while it wonders or
         * searches and "!" once it is sure. Shown while the player creeps, or for a moment after it changes.
         */
        private boolean awareness(Ui2D ui, Npc n, float x, float y) {
            Rpg g = hud.g;
            Stealth.Aware w = g.ai.stealth.of(n, g.player);
            if (w == null || w.level < 0.04f) return false;
            boolean recent = g.time - w.changedAt < 3;
            if (!g.player.sneaking && !recent) return false;
            Stealth.Level lv = w.level();
            float a = g.player.sneaking ? 1 : Math.min(1, (float) (3 - (g.time - w.changedAt)) / 0.8f);
            int c = switch (lv) { case ALERT -> 0xFFE0573C; case INVESTIGATING -> 0xFFE8B84A; case CURIOUS -> 0xFFE8E2D4; default -> 0xFF9A958C; };
            float share = Math.min(1, w.level / Stealth.ALERT), r = 9;
            ui.disc(x, y, r + 2, Style.fade(0xB0141518, a));
            // the ring: segments lit up to the share
            int segs = 20;
            for (int i = 0; i < segs; i++) {
                double t = i / (double) segs * 2 * Math.PI - Math.PI / 2;
                boolean lit = i < Math.round(share * segs);
                ui.rect(x + (float) Math.cos(t) * r - 1, y + (float) Math.sin(t) * r - 1, 2.4f, 2.4f, Style.fade(lit ? c : 0x50FFFFFF, a));
            }
            if (lv != Stealth.Level.UNAWARE) ui.flatCentered(lv == Stealth.Level.ALERT ? "!" : "?", x, y - 7, 13, Style.fade(c, a));
            return true;
        }

        /**
         * How an NPC is, at a glance (gamefixes: visual feedback on what the AI feels and knows): a badge over the head -
         * afraid (an orange "!" with a bead of sweat) when fleeing or hiding, a "?" while looking into something (its ring
         * filling as the look goes on), a blue "!" running for the guard, an eye while a guard watches you, a fist when
         * fighting, "..." while trading news, "z" asleep. Faded with distance; nothing over the ordinary and content.
         */
        private void mood(Ui2D ui, Npc n, float x, float y, float d) {
            Rpg g = hud.g;
            float a = Math.max(0, Math.min(1, (26 - d) / 8)) * 0.95f;
            if (a <= 0.02f) return;
            float bob = (float) Math.sin(g.time * 3 + n.id) * 1.2f;
            y += bob;
            var v = n.investigation;
            switch (n.goal) {
                case FLEE, HIDE -> { badge(ui, x, y, 0xFFE8913A, "!", a); ui.disc(x + 9, y - 7, 3, Style.fade(0xFF7CC8F0, a)); ui.rect(x + 8, y - 12, 2, 4, Style.fade(0xFF7CC8F0, a)); }
                case FIGHT -> badge(ui, x, y, 0xFFC8362C, "!", a);
                case REPORT_CRIME, WARN -> badge(ui, x, y, 0xFF3C78C8, "!", a);
                case SEARCH -> badge(ui, x, y, 0xFFE07A2C, "?", a);
                case WATCH -> eye(ui, x, y, a);
                case SLEEP -> { if (n.speech == null) for (int i = 0; i < 3; i++) { float t = (float) ((g.time * 0.6 + i / 3.0) % 1.0); ui.text("z", x + 4 + t * 10, y - t * 18, 10 + t * 5, Style.fade(0xFFE8E2D4, a * (1 - t))); } }
                case INVESTIGATE, LOOK -> {
                    if (v != null && v.stage == rpg.ai.Investigation.Stage.FETCHING) { badge(ui, x, y, 0xFF3C78C8, "!", a); break; }
                    if (v != null && v.stage == rpg.ai.Investigation.Stage.HIDING) { badge(ui, x, y, 0xFFE8913A, "!", a); break; }
                    int c = n.goal == Brain.Goal.LOOK ? 0xFF9A958C : 0xFFE8B84A;
                    badge(ui, x, y, c, "?", a);
                    if (v != null) {   // the look going on: a ring round the badge filling with the plan's progress
                        float share = Math.min(1, (float) (g.time - v.startedAt) / 12f);
                        int segs = 16;
                        for (int i = 0; i < Math.round(share * segs); i++) {
                            double t = i / (double) segs * 2 * Math.PI - Math.PI / 2;
                            ui.rect(x + (float) Math.cos(t) * 11 - 1, y + (float) Math.sin(t) * 11 - 1, 2.2f, 2.2f, Style.fade(c, a));
                        }
                    }
                }
                default -> {
                    if (g.time < n.gossipUntil) {
                        ui.rect(x - 11, y - 8, 22, 14, Style.fade(0xF0F4EEE0, a));
                        for (int i = 0; i < 3; i++) ui.disc(x - 6 + i * 6, y - 1, 1.6f, Style.fade(0xFF2A2620, a));
                        for (int i = 0; i < 4; i++) ui.rect(x - 4 + i, y + 6 + i, 4 - i, 1, Style.fade(0xF0F4EEE0, a));
                    }
                }
            }
        }

        private void badge(Ui2D ui, float x, float y, int c, String s, float a) {
            ui.disc(x, y, 9.5f, Style.fade(0xE0101010, a));
            ui.disc(x, y, 8, Style.fade(c, a));
            ui.flatCentered(s, x, y - 7.5f, 13, Style.fade(0xFFFFFFFF, a));
        }

        private void eye(Ui2D ui, float x, float y, float a) {
            ui.disc(x, y, 9.5f, Style.fade(0xE0101010, a));
            for (int i = -6; i <= 6; i++) { float hh = (float) Math.sqrt(Math.max(0, 1 - (i / 7f) * (i / 7f))) * 4.2f; ui.rect(x + i - 0.5f, y - hh, 1.2f, hh * 2, Style.fade(0xFFF2EEE6, a)); }
            ui.disc(x, y, 2.6f, Style.fade(0xFF2A4A7A, a));
            ui.disc(x, y, 1.2f, Style.fade(0xFF101010, a));
        }

        private void bar(Ui2D ui, float x, float y, float share) {
            ui.rect(x - 16, y, 32, 4, 0xC0101010);
            ui.rect(x - 16, y, 32 * Math.max(0, Math.min(1, share)), 4, share > 0.35f ? Style.GOOD : Style.BAD);
        }

        /**
         * What an NPC says, in a balloon over their head (dialogue is text, never a voice). (0.3.1, gamefixes: four kinds of
         * overhead dialogue, redesigned for readability) each kind its own shape, all in the comic face on a solid paper
         * with a heavy outline and a soft drop shadow, the words wrapped to a short measure and kept large:
         * SAY - a rounded white balloon, a tail kinked to the speaker; SHOUT - a jagged yellow burst, bigger lettering;
         * WHISPER - a smaller cool-grey balloon with a broken (dashed) outline, grey lettering and a dotted tail; THINK - a
         * scalloped cloud with a trail of three shrinking puffs down to the head, the lettering a soft charcoal.
         * It fades with distance, never below readable.
         */
        /** The balloons laid out so far this frame (left, top, right, bottom), so none is drawn over another. */
        private final List<float[]> placed = new ArrayList<>();
        /**
         * (0.3.3, gamefixes: overhead dialogue boxes redone - more pleasant, less jarring) a speech bubble in the manner of
         * the classic MMO's: a compact dark glass panel, a hair-thin warm border, cream lettering, a small tail - quiet
         * enough to sit over a crowd without shouting at the eye. The kinds differ only by tint: SHOUT warm amber
         * lettering in the bold face and a rust edge (no spikes); WHISPER a fainter panel and lilac lettering; THINK grey
         * lettering and a trail of dots instead of a tail. Lettering shrinks a little with distance and the whole bubble
         * fades past ten metres; each eases in (a short rise and fade) and fades as the line ends - appear is that 0..1.
         */
        private float bubble(Ui2D ui, String text, float x, float bottom, float dist, Npc.Voice voice, float appear) {
            boolean caps = text.length() > 3 && text.equals(text.toUpperCase()) && text.chars().anyMatch(Character::isLetter);
            if (voice == Npc.Voice.SAY && (text.endsWith("!") || caps)) voice = Npc.Voice.SHOUT;
            boolean shout = voice == Npc.Voice.SHOUT, whisper = voice == Npc.Voice.WHISPER, think = voice == Npc.Voice.THINK;
            Ui2D.Face face = shout ? ui.comicBold : ui.comic;
            float near = Math.max(0, Math.min(1, (dist - 4) / 14f));
            float big = roof > 0 ? Math.max(1, 1.7f * hud.h / 1080f) : 1;   // David: in a scene you're readin' it off a movie, not off some dude next to you
            float size = ((shout ? 17.5f : 16.5f) - 2.0f * near) * (small ? .78f : big), maxW = (240 - 30 * near) * big, padX = 11 * big, padY = 6 * big, lh = size + 2.5f * big;
            List<String> lines = wrapIn(ui, face, text, size, maxW);
            // balanced lines: the narrowest box that keeps the same number of lines (no lone word on the last one)
            if (lines.size() > 1) {
                float lo = maxW * 0.45f, hi = maxW;
                for (int k = 0; k < 7; k++) { float mid = (lo + hi) / 2; if (wrapIn(ui, face, text, size, mid).size() > lines.size()) lo = mid; else hi = mid; }
                lines = wrapIn(ui, face, text, size, hi + 1);
            }
            float bw = 0;
            for (String l : lines) bw = Math.max(bw, ui.width(face, l, size));
            bw += padX * 2;
            float bh = lines.size() * lh + padY * 2;
            float rise = (1 - appear) * 5;
            float lift = (think ? 16 : 9) + rise;
            float bx = Math.max(6, Math.min(hud.w - bw - 6, x - bw / 2)), by = bottom - bh - lift;
            if (small) for (float[] r : placed) if (bx - 3 < r[2] && bx + bw + 3 > r[0] && by - 3 < r[3] && by + bh + 3 > r[1]) return bw;
            under = roof > 0 && by < roof; if (under) by = Math.min(Math.max(roof, chin + 12), floor - bh);
            // stacked, never overlapping: a later (farther) bubble steps up over the ones already placed
            for (int guard = 0; guard < 8; guard++) {
                boolean moved = false;
                for (float[] r : placed) if (bx - 3 < r[2] && bx + bw + 3 > r[0] && by - 3 < r[3] && by + bh + 3 > r[1]) { by = under ? r[3] + 4 : r[1] - bh - 4; moved = true; }
                if (!moved) break;
            }
            placed.add(new float[]{bx - 3, by - 3, bx + bw + 3, by + bh + 3});
            float a = Math.max(0.5f, Math.min(1, 1 - (dist - 10) / 16f)) * appear * (whisper ? 0.85f : 1) * (small ? .6f : 1);
            int panel = Style.fade(whisper ? 0xA8141218 : 0xC4120F0C, a);
            int edge = Style.fade(shout ? 0xD0B0603A : whisper ? 0x907A6A8A : 0xB0B89C64, a);
            int letters = Style.fade(shout ? 0xFFFFB46A : whisper ? 0xFFD9C2EC : think ? 0xFFC9C6BE : 0xFFF2EBDA, a);
            float round = 5;
            float tx = Math.max(bx + 10, Math.min(bx + bw - 10, x)), ty = by + bh, tipY = Math.min(bottom - 2, ty + 7);
            // a soft drop shadow, the border, the panel, and a faint sheen along the top
            ui.roundRect(bx + 1, by + 2, bw, bh, round, Style.fade(0x30000000, a));
            ui.roundRect(bx - 1, by - 1, bw + 2, bh + 2, round + 1, edge);
            ui.roundRect(bx, by, bw, bh, round, panel);
            ui.rect(bx + round, by + 1, bw - 2 * round, 1, Style.fade(0x22FFFFFF, a));
            if (think) {
                for (int i = 0; i < 3; i++) { float k = (i + 1) / 4f, r = 3.2f - i * 0.8f; ui.disc(tx, ty + 4 + (bottom - 2 - ty - 4) * k, r + 1, edge); ui.disc(tx, ty + 4 + (bottom - 2 - ty - 4) * k, r, panel); }
            } else if (under) {
                ui.tri(tx, by - 8, tx - 6, by, tx + 6, by, edge); ui.tri(tx, by - 7, tx - 5, by + 1, tx + 5, by + 1, panel);
            } else {
                ui.tri(tx - 6, ty, tx + 6, ty, tx, tipY + 1, edge);
                ui.tri(tx - 5, ty - 1, tx + 5, ty - 1, tx, tipY, panel);
            }
            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i);
                float lx = bx + (bw - ui.width(face, l, size)) / 2, ly = by + padY - 1 + i * lh;
                ui.text(face, l, lx + 1, ly + 1, size, Style.fade(0x90000000, a));
                ui.text(face, l, lx, ly, size, letters);
            }
            return bw;
        }
    }

    /** The same wrapping in a given face (the bubbles' comic one). */
    static List<String> wrapIn(Ui2D ui, Ui2D.Face face, String text, float size, float maxW) {
        Ui2D.Face was = ui.use(face);
        try { return wrap(ui, text, size, maxW); } finally { ui.use(was); }
    }

    static List<String> wrap(Ui2D ui, String text, float size, float maxW) {
        List<String> lines = new ArrayList<>();
        for (String para : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String original : para.split(" ")) {
                String word=original;
                if(ui.width(word,size)>maxW) {
                    if(line.length()>0){lines.add(line.toString());line.setLength(0);}
                    while(ui.width(word,size)>maxW && word.length()>1) {
                        int split=word.length()-1;
                        while(split>1 && ui.width(word.substring(0,split),size)>maxW)split--;
                        lines.add(word.substring(0,split));word=word.substring(split);
                    }
                }
                String t = line.length() == 0 ? word : line + " " + word;
                if (ui.width(t, size) > maxW && line.length() > 0) { lines.add(line.toString()); line = new StringBuilder(word); }
                else { line.setLength(0); line.append(t); }
            }
            lines.add(line.toString());
        }
        return lines;
    }

    // ------------------------------------------------------------------ the crosshair and what it is on
    static final class Prompt extends Fragment {
        Prompt(Hud h) { super("prompt"); fadeIn = 0.08f; fadeOut = 0.15f; }
        @Override protected boolean active() { return hud.g.player.alive && hud.menu == null && hud.dialog == null; }
        @Override public float width() { return 0; }
        @Override public float height() { return 0; }
        @Override public void draw(Ui2D ui, float x0, float y0) {
            Rpg g = hud.g;
            float cx = hud.w / 2f, cy = hud.h / 2f;
            Player p = g.player;
            // (0.3.4) under water: the view goes green-blue and dim, and the breath left shows as a row of bubbles that
            // burst one by one as it runs out (flashing red with none left)
            if (hud.scene == Hud.Scene.WORLD && g.fluids != null && g.fluids.in(g.controller.cx, g.controller.cy, g.controller.cz))
                ui.rect(0, 0, hud.w, hud.h, 0x5A0E4250);
            float lungs = rpg.actor.Swimming.lungs(p);
            if (hud.scene == Hud.Scene.WORLD && p.oxygen >= 0 && p.oxygen < lungs - 0.05f) {
                int n = 10;
                float left = p.oxygen / lungs * n, bx = cx - n * 9 + 9, by = hud.h - 178;
                boolean out = p.oxygen <= 0;
                for (int i = 0; i < n; i++) {
                    float fill = Math.max(0, Math.min(1, left - i));
                    float bxx = bx + i * 18;
                    if (fill > 0) {
                        float r = 4 + 3 * fill;
                        ui.disc(bxx, by, r, 0xC0A8E4F4); ui.ring(bxx, by, r, 1.2f, 0xE0FFFFFF); ui.disc(bxx - r * 0.35f, by - r * 0.35f, r * 0.25f, 0xE0FFFFFF);
                    } else ui.ring(bxx, by, 3, 1, out && (int) (g.time * 4) % 2 == 0 ? 0xC0E04030 : 0x40FFFFFF);
                }
            }
            // (0.3.0) in the saddle: the jump's charge (its peak marked) and the mount's wind
            var ride = hud.scene == Hud.Scene.WORLD ? g.riding.of(p) : null;
            if (ride != null) {
                var mount = ride.mount;
                float bw = 220, bx = cx - bw / 2, by = hud.h - 150;
                ui.rect(bx - 8, by - 8, bw + 16, 40, 0x90101010);
                ui.rect(bx, by, bw, 6, 0x60000000); ui.rect(bx, by, bw * Math.max(0, Math.min(1, mount.stamina / Math.max(1, mount.maxStamina()))), 6, 0xFFC8A060);
                ui.text("Wind", bx, by + 8, 11, Style.DIM);
                if (ride.chargeTicks > 0) {
                    ui.rect(bx, by + 22, bw, 6, 0x60000000); ui.rect(bx, by + 22, bw * ride.charge, 6, ride.chargeTicks <= rpg.mount.Riding.CHARGE_PEAK_TICKS + 2 ? Style.GOLD : 0xFFB0B0B0);
                    ui.rect(bx + bw - 2, by + 20, 2, 10, 0xFFFFFFFF);
                }
            }
            boolean glass = hud.scene == Hud.Scene.WORLD && g.controller.through > .55f && g.reviewCam == null;
            if (glass) sight(ui, g.city.loadout.drawn(), cx, cy);
            if (hud.scene == Hud.Scene.WORLD) {
                ItemDef held = p.main();
                boolean ranged = held != null && (held.family == ItemDef.Family.BOW || held.family == ItemDef.Family.CROSSBOW);
                float gap = ranged ? 6 + 10 * (1 - p.cs.draw) : 4;
                int aimColor = p.cs.reload > 0 ? Style.DIM : 0xD0FFFFFF;
                if (g.controller.softTarget != 0) aimColor = Style.GOLD;
                if (!glass) ui.rect(cx - 1, cy - 1, 2, 2, aimColor);
                if (glass) { if (p.cs.reload > 0) ui.flatCentered("Reloading", cx, cy + 29, 11, Style.DIM); }
                else if (ranged) {
                    if (held.family == ItemDef.Family.CROSSBOW) gap = Math.clamp(4 + cy * (float) (Math.tan(g.city.firearms.cone()) / Math.tan(Math.toRadians(35))), 6, 90);   // where the next one could go, no lyin
                    ui.line(cx - gap - 5, cy, cx - gap, cy, 1.5f, aimColor);
                    ui.line(cx + gap, cy, cx + gap + 5, cy, 1.5f, aimColor);
                    ui.line(cx, cy - gap - 5, cx, cy - gap, 1.5f, aimColor);
                    ui.line(cx, cy + gap, cx, cy + gap + 5, 1.5f, aimColor);
                    if (p.cs.reload > 0) ui.flatCentered("Reloading", cx, cy + 29, 11, Style.DIM);
                } else ui.ring(cx, cy, 6, 1.2f, 0x50FFFFFF);
                double hitAge = g.time - g.combat.lastPlayerHit, killAge = g.time - g.combat.lastPlayerKill;
                if (hitAge >= 0 && hitAge < 0.22 || killAge >= 0 && killAge < 0.3) {
                    boolean kill = killAge >= 0 && killAge < 0.3;
                    float fade = (float) (1 - (kill ? killAge / 0.3 : hitAge / 0.22));
                    int color = Style.fade(kill ? 0xFFFF3434 : 0xFFFFFFFF, fade);
                    for (int sx : new int[]{-1, 1}) for (int sy : new int[]{-1, 1})
                        ui.line(cx + sx * 7, cy + sy * 7, cx + sx * 12, cy + sy * 12, 2, color);
                    if (hitAge >= 0 && hitAge < 0.06) ui.rect(0, 0, hud.w, hud.h, Style.fade(0x0CFFF0D0, (float) (1 - hitAge / 0.06)));
                }
            }
            if (p.cs.charge > 0.05f) Style.bar(ui, cx - 16, cy + 14, 32, 2, p.cs.charge, p.cs.charge >= 0.7f ? Style.ACCENT : Style.TEXT);
            if (p.cs.draw > 0) ui.ring(cx, cy, 16 - p.cs.draw * 8, 1.5f, p.cs.draw >= 1 ? Style.GOOD : 0xA0FFFFFF);
            // the interaction prompts are KLASP's, lower right (dark.ui.CityHud)
        }
    }

    /** What's in the glass. David: a tube's black round the outside, the little ones are just a frame and a dot. */
    private static void sight(Ui2D ui, rpg.item.ItemStack gun, float cx, float cy) {
        String k = gun == null ? null : dark.item.Guns.glass(gun); if (k == null) return; float r = cy * .86f, u = cy / 540f;
        if (k.equals("reddot") || k.equals("holo")) {
            boolean holo = k.equals("holo"); float f = cy * (holo ? .62f : .56f), wide = holo ? f * 1.25f : f, t = 26 * u;
            if (holo) { ui.rect(cx - wide - t, cy - f - t, wide * 2 + t * 2, t, 0xFF0B0C0E); ui.rect(cx - wide - t, cy + f, wide * 2 + t * 2, t * 1.6f, 0xFF0B0C0E); ui.rect(cx - wide - t, cy - f, t, f * 2, 0xFF0B0C0E); ui.rect(cx + wide, cy - f, t, f * 2, 0xFF0B0C0E); ui.rect(cx - wide, cy - f, wide * 2, f * 2, 0x10A8C8FF); ui.ring(cx, cy, 34 * u, 2.2f * u, 0xE6FF3A2A); }
            else { ui.ring(cx, cy, f + t, t, 0xFF0B0C0E); ui.ring(cx, cy, f, 3 * u, 0x60000000); ui.rect(cx - f * .32f, cy + f + t * .7f, f * .64f, cy - f - t * .7f, 0xFF0B0C0E); }
            ui.disc(cx, cy, 3.2f * u, 0xFFFF3A2A); return;
        }
        float out = (float) Math.hypot(cx, cy) + 60; ui.ring(cx, cy, out, out - r, 0xFF040405); for (int i = 1; i <= 6; i++) ui.ring(cx, cy, r + 2, i * 6 * u, 0x22000000);   // the edge of the tube goes soft
        int ink = 0xE0101010; boolean prism = k.equals("prism"); float gap = 14 * u;
        for (int s : new int[]{-1, 1}) { ui.line(cx + s * gap, cy, cx + s * r, cy, 1.4f, ink); ui.line(cx + s * r * .45f, cy, cx + s * r, cy, 5 * u, ink); }
        ui.line(cx, cy + gap, cx, cy + r, 1.4f, ink); ui.line(cx, cy + r * .45f, cx, cy + r, 5 * u, ink); if (!prism) { ui.line(cx, cy - gap, cx, cy - r, 1.4f, ink); ui.line(cx, cy - r * .45f, cx, cy - r, 5 * u, ink); }
        for (int i = 1; i <= 4; i++) { float d = r * .1f * i, w = (prism ? 22 - i * 3 : 6) * u; ui.line(cx - w, cy + d, cx + w, cy + d, 1.4f, ink); if (!prism) for (int s : new int[]{-1, 1}) ui.line(cx + s * d, cy - w, cx + s * d, cy + w, 1.4f, ink); }
        ui.disc(cx, cy, 2.4f * u, prism ? 0xFFFF3A2A : 0xF0101010);
    }

    static final class WorkBar extends Fragment {
        WorkBar(Hud h) { super("work"); fadeOut = 0.25f; }
        @Override protected boolean active() { return hud.g.interact.of(hud.g.player) != null; }
        @Override public float width() { return 180; }
        @Override public float height() { return 32; }
        @Override public void draw(Ui2D ui, float x, float y) {
            Work wk = hud.g.interact.of(hud.g.player);
            if (wk == null) return;
            Cue.slab(ui, x, y, width(), height(), Cue.BLUE);
            Cue.line(ui, ui.menu, wk.verb, x + 14, y + 5, 14, width() - 28, Cue.TEXT);
            Cue.bar(ui, x + 4, y + height() - 4, width() - 4, 4, wk.progress(), Cue.BLUE);
        }
    }



    // ------------------------------------------------------------------ the sneak meter: only while creeping
    static final class SneakMeter extends Fragment {
        private float shown;
        SneakMeter(Hud h) { super("sneak"); fadeOut = 0.4f; }
        @Override protected boolean active() { return hud.g.player.sneaking && hud.g.player.alive; }
        @Override public float width() { return 220; }
        @Override public float height() { return 28; }
        @Override public void draw(Ui2D ui, float x, float y) {
            Rpg g = hud.g;
            Player p = g.player;
            float light = g.ai.stealth.light(p), seen = g.ai.stealth.mostExposed(p);
            shown += (Math.min(1, seen / Stealth.CLEAR) - shown) * 0.2f;
            Npc who = g.ai.stealth.mostAware(p);
            Stealth.Level lv = who == null ? Stealth.Level.UNAWARE : g.ai.stealth.level(who, p);
            // (0.3.1, gamefixes: detection wording) one ladder, the same words the wanted panel uses: Hidden (unseen),
            // In view (seen, not yet noticed), Noticed (someone is curious), Searching (they are looking), Spotted
            String word = lv == Stealth.Level.ALERT ? "Spotted" : lv == Stealth.Level.INVESTIGATING ? "Searching" : lv == Stealth.Level.CURIOUS ? "Noticed" : shown > 0.25f ? "In view" : "Hidden";
            int hue = lv == Stealth.Level.ALERT ? Cue.RED : lv == Stealth.Level.INVESTIGATING || lv == Stealth.Level.CURIOUS ? Cue.AMBER : Cue.BLUE;
            Cue.slab(ui, x, y, width(), height(), hue);
            ui.text(ui.menu, word, x + 13, y + 5, 14, lv == Stealth.Level.ALERT ? Cue.RED : Cue.TEXT);
            // how exposed, and under it how lit the ground is
            Cue.bar(ui, x + 96, y + 8, width() - 108, 6, shown, hue);
            Cue.bar(ui, x + 96, y + 18, width() - 108, 2, light, Cue.MUTED);
        }
    }



    // ------------------------------------------------------------------ combat: who you are fighting
    static final class Target extends Fragment {
        Target(Hud h) { super("target"); }
        private record Shown(String name, float hp, float max, boolean hostile) {}
        private Shown shown() {
            Actor t = target();
            if (t != null) return new Shown(t.name, t.hp, t.maxHp(), t instanceof Npc n && n.hostileToPlayer);
            // a fish: in the sights once hurt (or a danger), or one set on the player
            Rpg g = hud.g;
            if (g.fishery == null) return null;
            rpg.fishing.Fish f = g.interact.focus instanceof rpg.fishing.Fish ff && ff.alive && (g.time - ff.lastHurt < 8 || ff.kind.attacksSwimmers() || ff.kind.defends()) ? ff : g.fishery.foeOf(g.player);
            return f == null ? null : new Shown(f.kind.title, f.hp, f.maxHp(), f.kind.attacksSwimmers() || f.state == rpg.fishing.Fish.State.DEFEND);
        }
        private Actor target() {
            Rpg g = hud.g;
            Actor best = null;
            if (g.interact.focus instanceof Npc n && n.alive && g.time - n.cs.lastHurt < 8) best = n;
            if (best == null && g.interact.focus instanceof rpg.animal.Animal an && an.alive && (g.time - an.cs.lastHurt < 8 || an.dangerous())) best = an;
            for (Npc n : g.npcs) if (best == null && n.alive && n.loaded && n.goal == Brain.Goal.FIGHT && n.fightTarget == g.player.id && n.distTo(g.player) < 20) best = n;
            if (best == null && g.player.cs.lastAttacker != 0 && g.time - g.player.cs.lastHurt < 8) { Actor a = g.actor(g.player.cs.lastAttacker); if (a != null && a.alive) best = a; }
            return best;
        }
        @Override protected boolean active() { return shown() != null; }
        @Override public float width() { return 240; }
        @Override public float height() { return 38; }
        @Override public void draw(Ui2D ui, float x, float y) {
            Shown t = shown();
            if (t == null) return;
            float w = width(); int hue = t.hostile() ? Cue.RED : Cue.BLUE;
            Cue.slab(ui, x, y, w, height(), hue);
            float hw = ui.right(ui.body, String.valueOf((int) Math.ceil(Math.max(0, t.hp()))), x + w - 10, y + 6, 13, Cue.MUTED);
            Cue.line(ui, ui.menu, t.name(), x + 14, y + 5, 14, w - hw - 36, Cue.TEXT);
            Cue.bar(ui, x + 14, y + 26, w - 24, 5, t.hp() / Math.max(1, t.max()), hue);
        }
    }




    // ------------------------------------------------------------------ Chatbox: speech replaces the Worldbox during a conversation
    static final class DialogueCard extends Fragment {
        private static final int TEXT = 14, ROWS = 8, LINE = 18, CHOICE_LINE = 17;
        private Dialog measured;
        private float measuredWidth;
        private List<String> textLines = List.of();
        /** Each reply, word-wrapped to the card (gamefixes: long replies wrap rather than shrink). */
        private final List<List<String>> choiceLines = new ArrayList<>();
        private List<String> lines(Dialog d) {
            float width = width() - (hud.g.actor(d.npc) instanceof Npc ? 144 : 34);
            if (d != measured || width != measuredWidth || choiceLines.size() != d.choices.size()) {
                measured = d; measuredWidth = width; textLines = wrap(hud.ui, d.text, TEXT, width);
                choiceLines.clear();
                for (int i = 0; i < d.choices.size(); i++) choiceLines.add(wrap(hud.ui, d.choices.get(i).label(), 13, width - 38));
            }
            return textLines;
        }
        private float choiceHeight(int i) { return choiceLines.get(i).size() * CHOICE_LINE + 12; }
        DialogueCard(Hud h) { super("dialogue"); fadeIn = 0.12f; fadeOut = 0.15f; }
        @Override protected boolean active() { return hud.dialog != null && !hud.dialog.pauseMenu && hud.dialog.offer == null; }
        @Override public float width() { return Math.min(780, hud.w - 32); }
        @Override public float height() {
            Dialog d = hud.dialog;
            if (d == null || hud.ui == null) return 200;
            if (d.haggle != null) return d.haggle.height();
            int rows = Math.min(ROWS, lines(d).size());
            float replies = 0;
            for (int i = 0; i < Math.min(8, d.choices.size()); i++) replies += choiceHeight(i);
            return Math.min(hud.h - 160, Math.max(hud.g.actor(d.npc) instanceof Npc ? 182 : 0, 60 + Math.max(2, rows) * LINE + Math.max(24, replies)));
        }
        @Override public void draw(Ui2D ui, float x, float y) {
            Dialog d = hud.dialog;
            if (d == null || d.pauseMenu || d.offer != null) return;
            if (d.haggle != null) { float hw = Math.min(840, hud.w - 32); d.haggle.draw(hud, ui, (hud.w - hw) / 2, hud.h - height() - 30, hw, live); return; }
            float cw = width(), ch = height();
            Cue.slab(ui, x, y, cw, ch, Cue.BLUE); Cue.head(ui, x, y, cw, 34);
            Cue.line(ui, ui.menu, d.speaker, x + 18, y + 8, 17, cw - 36, Cue.TEXT);
            boolean portrait = hud.g.actor(d.npc) instanceof Npc;
            float tx = x + (portrait ? 128 : 18), textWidth = cw - (tx - x) - 18;
            if (portrait) {
                ui.rect(x + 16, y + 44, 96, 126, 0xFF1A2430);
                ui.flush();
                hud.gfx.portrait((Npc) hud.g.actor(d.npc), x + 16, y + 44, 96, 126, hud.now, ui.alpha);
            }
            List<String> lines = lines(d);
            int rows = Math.min(ROWS, lines.size());
            if (live && ui.hover(tx, y + 40, textWidth, Math.max(32, rows * LINE))) d.textOffset = Math.max(0, Math.min(Math.max(0, lines.size() - rows), d.textOffset - (int) ui.scroll));
            for (int i = 0; i < rows; i++) ui.text(lines.get(i + d.textOffset), tx, y + 45 + i * LINE, TEXT, Cue.TEXT);
            float top = y + 50 + Math.max(2, rows) * LINE;
            int count = d.choices.size();
            int visible = Math.min(8, count);
            if (live && ui.hover(tx, top, textWidth, ch - (top - y))) d.choiceOffset = Math.max(0, Math.min(Math.max(0, count - visible), d.choiceOffset - (int) ui.scroll));
            float yy = top;
            for (int i = d.choiceOffset; i < d.choiceOffset + visible && i < count; i++) {
                float rh = choiceHeight(i);
                if (yy + rh > y + ch - 6) break;
                boolean hover = live && ui.hover(tx - 4, yy, textWidth + 4, rh - 2);
                Cue.choice(ui, tx - 4, yy, textWidth + 4, rh - 3, hover);
                List<String> label = choiceLines.get(i);
                // the number is the key that picks it (counted from the first reply in view)
                ui.text(Integer.toString(i - d.choiceOffset + 1), tx + 6, yy + 5, 13, hover ? Cue.TEXT : Cue.BLUE);
                for (int k = 0; k < label.size(); k++) ui.text(label.get(k), tx + 24, yy + 5 + k * CHOICE_LINE, 13, Cue.TEXT);
                if (live && ui.clicked(tx - 4, yy, textWidth + 4, rh - 2)) { hud.choose(i); return; }
                yy += rh;
            }
            if (count > visible) ui.right(ui.body, (d.choiceOffset + 1) + "-" + (d.choiceOffset + visible) + " of " + count + "   scroll", x + cw - 14, y + 10, 12, Cue.MUTED);
            if (count == 0) { ui.text("Click to continue", tx, top + 8, 12, Cue.MUTED); if (live && ui.clicked(x, y, cw, ch)) hud.continueDialog(); }
        }
    }

    /**
     * An NPC holding something out to the player (gamefixes): a small parchment card over the lower middle of the screen
     * - who offers, the item itself on a lit plinth with its name and what it does, and Accept / Decline. The game runs
     * on behind it (it is the dialogue's input: 1 or Enter accepts, 2 declines).
     */
    static final class OfferCard extends Fragment {
        private static final float W = 320, H = 134;
        OfferCard(Hud h) { super("offer"); fadeIn = 0.18f; fadeOut = 0.15f; }
        @Override protected boolean active() { return hud.dialog != null && hud.dialog.offer != null; }
        @Override public float width() { return W; }
        @Override public float height() { return H; }
        @Override public void draw(Ui2D ui, float x, float y) {
            Dialog d = hud.dialog;
            if (d == null || d.offer == null) return;
            y += (1 - alpha) * 12;
            Cue.slab(ui, x, y, W, H, Cue.GREEN); Cue.head(ui, x, y, W, 30);
            float ow = ui.right(ui.body, "Offers", x + W - 12, y + 8, 13, Cue.MUTED);
            Cue.line(ui, ui.menu, d.speaker, x + 16, y + 6, 15, W - ow - 40, Cue.TEXT);
            ui.rect(x + 16, y + 40, 44, 44, 0xFF1A2430);
            hud.itemIcon(ui, d.offer, x + 19, y + 43, 38, 38, 1);
            Cue.line(ui, ui.menu, d.offer.def.name, x + 72, y + 42, 16, W - 84, Cue.TEXT);
            Cue.line(ui, ui.body, d.offer.def.heal > 0 ? "+" + d.offer.def.heal + " health" : d.offer.amount > 1 ? "x" + d.offer.amount : "Free", x + 72, y + 64, 13, W - 84, d.offer.def.heal > 0 ? Cue.GREEN : Cue.MUTED);
            float bw = (W - 40) / 2;
            for (int i = 0; i < Math.min(2, d.choices.size()); i++) {
                float bx = x + 16 + i * (bw + 8), by = y + H - 40;
                Cue.choice(ui, bx, by, bw, 30, live && ui.hover(bx, by, bw, 30));
                ui.text(ui.menu, String.valueOf(i + 1), bx + 10, by + 7, 13, i == 0 ? Cue.GREEN : Cue.MUTED);
                Cue.line(ui, ui.menu, d.choices.get(i).label(), bx + 28, by + 7, 14, bw - 34, Cue.TEXT);
                if (live && ui.clicked(bx, by, bw, 30)) { hud.choose(i); return; }
            }
        }
    }

    /**
     * The pause menu (shares dialogue input; the city HUD palette). The game dims behind a vignette and a tall panel slides
     * in from the left: the title, its rule, the choices set as type with an accent bar that glides to the one in focus,
     * who and where at the foot, the keys along the bottom.
     *
     * <p>Its motion is cut to its two recordings (Asset Queue: pausemenu_open, pausemenu_close), measured: the open is silent
     * to 0.15 s, swells to its peak by 0.35 s and has died away by 0.75 s - so the backdrop swells with it (0.10-0.40), the
     * panel arrives on the swell (0.15-0.45) and the choices land one after another through the sustain (0.25-0.75). The
     * close rises to a first peak at 0.45 s and a second hit at 0.65 s, gone by 0.9 s - so the choices leave by the first
     * (0.05-0.45), the panel goes on the second (0.30-0.70) and the dimming lifts as the sound ends (0.40-0.90).
     */
    static final class PauseCard extends Fragment {
        private static final float PW = 470, ROW = 50, TOP = 210;
        /** The sound's measured envelope points (s): see the class note. */
        static final float OPEN_BACK0 = 0.10f, OPEN_BACK1 = 0.40f, OPEN_PANEL0 = 0.15f, OPEN_PANEL1 = 0.45f, OPEN_ITEM0 = 0.25f, OPEN_ITEM_STEP = 0.05f, OPEN_ITEM_DUR = 0.25f;
        static final float CLOSE_ITEM0 = 0.05f, CLOSE_ITEM_STEP = 0.04f, CLOSE_ITEM_DUR = 0.2f, CLOSE_PANEL0 = 0.30f, CLOSE_PANEL1 = 0.70f, CLOSE_BACK0 = 0.40f, CLOSE_BACK1 = 0.90f;
        private float lastMouseX = Float.NaN, lastMouseY = Float.NaN;
        /** The menu on screen (kept while it closes, the dialog itself gone), when it opened or closed, and the focus bar's place. */
        private Dialog shown; private boolean open; private double openAt = -9, closeAt = -9; private float barY = -1, barV;
        PauseCard(Hud h) { super("pause"); fadeIn = 0.001f; fadeOut = 0.95f; }
        @Override protected boolean active() { return hud.dialog != null && hud.dialog.pauseMenu; }
        @Override public float width() { return PW; }
        @Override public float height() { return hud == null ? 600 : hud.h; }
        static float smooth(float a, float b, float t) { float k = Math.max(0, Math.min(1, (t - a) / (b - a))); return k * k * (3 - 2 * k); }
        static float outCubic(float a, float b, float t) { float k = Math.max(0, Math.min(1, (t - a) / (b - a))); return 1 - (1 - k) * (1 - k) * (1 - k); }
        static float inCubic(float a, float b, float t) { float k = Math.max(0, Math.min(1, (t - a) / (b - a))); return k * k * k; }
        @Override public void draw(Ui2D ui, float x0, float y0) {
            boolean now = active();
            if (now && (!open || shown != hud.dialog)) { if (!open) openAt = hud.now; open = true; shown = hud.dialog; barY = -1; barV = 0; lastMouseX = Float.NaN; }
            if (!now && open) {
                open = false; closeAt = hud.now; hud.pauseShutAt = hud.now;
                // back to the game (not on into the settings, nor out to the title): the close is heard
                if (!hud.settings.open && hud.scene == Hud.Scene.WORLD && hud.g.player.alive) hud.sound("pausemenu_close", 0.6f);
            }
            Dialog d = shown;
            if (d == null) return;
            float t = (float) (hud.now - (open ? openAt : closeAt));
            float back, panel; java.util.function.IntFunction<Float> item;
            if (open) {
                back = smooth(OPEN_BACK0, OPEN_BACK1, t);
                panel = outCubic(OPEN_PANEL0, OPEN_PANEL1, t);
                item = i -> outCubic(OPEN_ITEM0 + i * OPEN_ITEM_STEP, OPEN_ITEM0 + i * OPEN_ITEM_STEP + OPEN_ITEM_DUR, t);
            } else {
                int n = d.choices.size();
                back = 1 - smooth(CLOSE_BACK0, CLOSE_BACK1, t);
                panel = 1 - inCubic(CLOSE_PANEL0, CLOSE_PANEL1, t);
                item = i -> 1 - inCubic(CLOSE_ITEM0 + (n - 1 - i) * CLOSE_ITEM_STEP, CLOSE_ITEM0 + (n - 1 - i) * CLOSE_ITEM_STEP + CLOSE_ITEM_DUR, t);
            }
            ui.alpha = 1;
            float W = hud.w, H = hud.h;
            // the world behind, dimmed and closed in at the edges
            int dim = (int) (back * 0x9A);
            ui.rect(0, 0, W, H, dim << 24 | 0x080A0D);
            for (int k = 0; k < 10; k++) {
                float e = (k + 1) * Math.min(W, H) * 0.018f; int a = (int) (back * 14);
                ui.rect(0, 0, W, e, a << 24); ui.rect(0, H - e, W, e, a << 24); ui.rect(W - e, 0, e, H, a << 24);
            }
            // the panel, in from the left, its edge dissolving into the dimmed world
            float px = -PW * (1 - panel) - 40 * (1 - panel);
            ui.alpha = Math.min(1, panel * 1.4f);
            ui.rect(px, 0, PW, H, 0xEE0B0D10);
            for (int k = 0; k < 16; k++) ui.rect(px + PW + k * 6, 0, 6, H, ((int) (0xC8 * (1 - (k + 1) / 17f) * (1 - (k + 1) / 17f))) << 24 | 0x0B0D10);
            ui.rect(px + PW - 1, 0, 1, H, 0x14FFFFFF);
            float lx = px + 64;
            // the title, its rule drawn out under it
            ui.text(ui.mission, "PAUSED", lx, TOP - 112, 58, 0xFFFFFFFF);
            float rule = outCubic(OPEN_PANEL0 + 0.1f, OPEN_PANEL1 + 0.15f, open ? t : 99);
            ui.rect(lx, TOP - 40, 56 + 220 * rule, 3, Style.ACCENT);
            ui.rect(lx, TOP - 40, 56, 3, 0xFFFFFFFF);
            // the choices
            boolean moved = !Float.isNaN(lastMouseX) && (ui.mx != lastMouseX || ui.my != lastMouseY);
            lastMouseX = ui.mx; lastMouseY = ui.my;
            int n = d.choices.size();
            float want = TOP + d.focusedChoice * ROW;
            if (barY < 0) barY = want;
            float dt = Math.min(0.05f, hud.dt);
            for (int k = 0; k < 4; k++) { float h4 = dt / 4, acc = 520 * (want - barY) - 2 * 0.86f * 22.8f * barV; barV += acc * h4; barY += barV * h4; }
            ui.alpha = Math.min(1, panel * 1.4f) * item.apply(Math.max(0, Math.min(n - 1, d.focusedChoice)));
            ui.rect(lx - 24, barY + 6, 4, ROW - 14, Style.ACCENT);
            ui.rect(lx - 20, barY + 6, PW - 108, ROW - 14, 0x187DB9E8);
            for (int i = 0; i < n; i++) {
                float k = item.apply(i), by = TOP + i * ROW;
                if (k <= 0.001f) continue;
                ui.alpha = Math.min(1, panel * 1.4f) * k;
                float slide = (1 - k) * -36;
                boolean hover = live && open && ui.hover(lx - 20, by, PW - 108, ROW);
                if (hover && moved && d.focusedChoice!=i) {
                    d.focusedChoice=i;
                    hud.sound("UI_hover",.45f);
                }
                boolean sel = d.focusedChoice == i;
                ui.text(sel ? ui.menuHover : ui.menu, d.choices.get(i).label().toUpperCase(), lx + slide + (sel ? 10 : 0), by + 12, 24, sel ? 0xFFFFFFFF : 0xB8E6E8EA);
                ui.text(Integer.toString(i + 1), lx + PW - 160 + slide, by + 18, 13, sel ? Style.ACCENT : 0x66B4B8BC);
                if (live && open && ui.clicked(lx - 20, by, PW - 108, ROW)) { ui.alpha = 1; hud.choose(i); return; }
            }
            // who, when and where; the keys
            ui.alpha = Math.min(1, panel * 1.4f) * item.apply(n - 1);
            var p = hud.g.player;
            float fy = H - 150;
            ui.rect(lx, fy - 16, PW - 128, 1, 0x26FFFFFF);
            ui.text(ui.location, d.text, lx, fy, 20, 0xFFF4F4F2);
            ui.text(hud.g.state.clockText() + "   " + Places.jurisdiction(p.x, p.z), lx, fy + 30, 13, Style.DIM);
            ui.text("ESC  Resume      ARROWS  Select      ENTER  Confirm", lx, H - 56, 12, 0x80B4B8BC);
            ui.alpha = 1;
        }
    }

    // ------------------------------------------------------------------ the context menu
    static final class MenuFrag extends Fragment {
        MenuFrag(Hud h) { super("menu"); fadeIn = 0.05f; fadeOut = 0.08f; }
        @Override protected boolean active() { return hud.menu != null; }
        @Override public float width() { return 0; }
        @Override public float height() { return 0; }
        @Override public void draw(Ui2D ui, float x0, float y0) {
            Hud.Menu m = hud.menu;
            if (m == null) return;
            float mw = Math.max(170, ui.width(ui.menu, m.title, 14) + 30), row = 26, top = 28;
            for (Hud.MenuItem it : m.items) mw = Math.max(mw, ui.width(ui.menu, it.label(), 14) + (it.enabled() || it.reason() == null ? 0 : 36 + ui.width(ui.body, it.reason(), 12)) + 30);
            mw = Math.min(mw, Math.min(420, hud.w - 16));
            float mh = top + m.items.size() * row + 5, x = Math.max(4, Math.min(m.x, hud.w - mw - 8)), y = Math.max(4, Math.min(m.y, hud.h - mh - 8));
            Cue.slab(ui, x, y, mw, mh, Cue.BLUE); Cue.head(ui, x, y, mw, top - 2);
            Cue.line(ui, ui.menu, m.title, x + 14, y + 5, 14, mw - 26, Cue.TEXT);
            for (int i = 0; i < m.items.size(); i++) {
                Hud.MenuItem it = m.items.get(i);
                float iy = y + top + i * row;
                boolean hv = ui.hover(x + 4, iy, mw - 4, row);
                if (hv && it.enabled()) { ui.rect(x + 4, iy, mw - 4, row, 0xFF2C3E52); ui.rect(x + 4, iy, 3, row, Cue.BLUE); }
                float lw = Cue.line(ui, ui.menu, it.label(), x + 14, iy + 5, 14, mw - 26, it.enabled() ? Cue.TEXT : Cue.OFF);
                if (!it.enabled() && it.reason() != null) {
                    float room = mw - lw - 54, rw = Math.min(room, ui.width(ui.body, it.reason(), Cue.size(ui, ui.body, it.reason(), 12, room)));
                    Cue.no(ui, x + mw - rw - 22, iy + 13, 5, Cue.AMBER);
                    Cue.line(ui, ui.body, it.reason(), x + mw - rw - 12, iy + 6, 12, room, Cue.AMBER);
                }
                if (ui.clicked(x + 4, iy, mw - 4, row)) { hud.choose(i); return; }
            }
        }
    }

    // ------------------------------------------------------------------ the developer inspectors
    interface Lines { List<String> of(Hud hud); }
    static final class Inspector extends Fragment {
        private final float iw;
        private final java.util.function.BooleanSupplier on;
        private final String title;
        private final Lines lines;
        private List<String> cache = List.of();
        Inspector(Hud h, String id, float iw, java.util.function.BooleanSupplier on, String title, Lines lines) { super(id); this.iw = iw; this.on = on; this.title = title; this.lines = lines; fadeOut = 0.15f; }
        @Override protected boolean active() { if (!on.getAsBoolean()) return false; cache = lines.of(hud); return true; }
        @Override public float width() { return Math.min(iw, hud.w - 280); }
        @Override public float height() { return 24 + cache.size() * 15; }
        @Override public void draw(Ui2D ui, float x, float y) {
            float ow = width(), oh = height();
            ui.rect(x, y, ow, oh, 0xD0101012);
            ui.border(x, y, ow, oh, 1, Style.EDGE);
            ui.text(title, x + 6, y + 4, 13, Style.INFO);
            for (int i = 0; i < cache.size(); i++) {
                String t = cache.get(i);
                while (ui.width(t, 12) > ow - 12 && t.length() > 8) t = t.substring(0, t.length() - 4) + "...";
                ui.text(t, x + 6, y + 22 + i * 15, 12, t.startsWith("[FAIL]") ? Style.BAD : t.startsWith("[ ok ]") ? Style.GOOD : 0xFFD8D8D8);
            }
        }
    }

    static List<String> aiLines(Hud hud) { return aiLines(hud, hud.inspected()); }
    static List<String> aiLines(Hud hud, Npc n) {
        List<String> lines = new ArrayList<>();
        if (n == null) return lines;
        lines.add(n.name + " #" + n.id + " - " + n.title + "  [PgUp/PgDn to cycle]");
        lines.add(String.format("%s  hp %.0f/%.0f  stamina %.0f  at (%.1f, %.1f) %s", n.alive ? (n.loaded ? "loaded" : "UNLOADED (abstract)") : "DEAD", n.hp, n.maxHp(), n.stamina, n.x, n.z, Places.jurisdiction(n.x, n.z)));
        lines.add(String.format("needs: hunger %.0f%%  fatigue %.0f%%  social %.0f%%", n.hunger * 100, n.fatigue * 100, n.social * 100));
        lines.add("GOAL: " + n.goal + " - " + n.goalReason);
        lines.add("scores:");
        for (String s : n.scores) lines.add("   " + s);
        lines.add("perceives: " + n.perceived);
        lines.add("engine action: " + n.nativeAction + (n.seesTarget ? " (sees its target)" : "") + "  route " + n.routeCells + " cells" + (n.stuck ? "  STUCK" : ""));
        lines.add(String.format("nav target: %s", n.hasGoalPos ? String.format("(%.1f, %.1f)", n.gx, n.gz) : "-"));
        lines.add("last outcome: " + n.lastOutcome);
        lines.add(String.format("next reconsider in %.1f s", Math.max(0, n.nextThink - hud.g.time)));
        lines.add("memory (" + n.memories.size() + "):");
        for (int i = Math.max(0, n.memories.size() - 6); i < n.memories.size(); i++) lines.add("   " + n.memories.get(i).line(hud.g::nameOf));
        List<String> inv = new ArrayList<>();
        for (var grid : n.grids()) for (var s : grid.stacks()) inv.add(s.toString());
        lines.add("inventory: " + inv);
        return lines;
    }

    static List<String> stateLines(Hud hud) {
        Rpg g = hud.g;
        List<String> lines = new ArrayList<>();
        lines.add(String.format("tick %d  revision %d  events %d  %s", g.state.tick, g.state.revision, g.state.eventsTotal, g.state.clockText()));
        Interactable f = g.interact.focus;
        if (f != null) {
            lines.add("focus: " + f.inspect(g).replace("\n", " |"));
            for (Option o : f.options(g, g.player)) lines.add("   option " + o.id() + " \"" + o.label() + "\" " + (o.enabled() ? "enabled" : "DISABLED: " + o.reason()));
        }
        lines.add("requests " + g.interact.requests + "  committed " + g.interact.committed + "  rejected " + g.interact.rejected + "  interrupted " + g.interact.interrupted + "  duplicates " + g.interact.duplicates);
        lines.add("last: " + g.interact.lastOutcome);
        for (var j : g.law.all().entrySet()) for (var b : j.getValue().entrySet()) if (b.getValue() > 0) lines.add("bounty: " + g.nameOf(b.getKey()) + " @" + j.getKey() + " = " + b.getValue());
        {
            var c = g.city;
            lines.add("city: pocket $" + c.money.pocketOf(c.me) + "  checking $" + c.money.checkingOf(c.me) + "  wanted " + c.enforcement.hudLabel() + "  custody " + c.law.state + " @" + c.law.facility);
        }
        lines.addAll(g.invariants.lastReport);
        lines.add("event trace (newest last):");
        for (DomainEvent e : g.state.recent(12)) lines.add("  " + e.line());
        return lines;
    }

    static List<String> telemetryLines(Hud hud) {
        var c = hud.g.combat;
        List<String> lines = new ArrayList<>(c.telemetry);
        lines.add(0, String.format("contacts %d  blocked %d  parried %d  dodged %d  staggers %d  kills %d  deflected %d", c.contacts, c.blocked, c.parried, c.dodged, c.staggers, c.kills, c.deflections));
        return lines;
    }

}
