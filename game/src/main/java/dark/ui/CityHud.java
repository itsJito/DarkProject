package dark.ui;

import dark.City;
import dark.item.CityItems;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.ui.Cue;
import rpg.ui.Fragment;
import rpg.ui.Hud;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * DevCity's restrained HUD: small corner elements shown when useful. Upper right: Pocket Cash and Checking on a
 * money event (with the signed change and the account it went to), the gun in hand with its loaded and reserve rounds,
 * and the police alert the player can know about (never a hidden investigation). Upper left, under health and stamina:
 * needs only when they turn critical. Lower right: the tracked assignment and its step. Top: a short queue of
 * notifications. In custody: the time left and what can be done. Every alert carries an icon shape and a word, never
 * colour alone. Text follows the player's text-size setting.
 */
public final class CityHud {
    private final Rpg g;
    private final City city;
    private final Hud hud;
    public CityHud(Rpg g, City city, Hud hud) { this.g = g; this.city = city; this.hud = hud; }

    public static void register(Hud hud, Rpg g) {
        if (g.city == null) return;
        CityHud h = new CityHud(g, g.city, hud);
        g.city.hud = h;
        // the wanted stars and the case's identifiers at the very top right; the status stack under them (pushed down while
        // they show); the equipped weapon and its rounds in the bottom-right corner, the task and prompts stacked above it
        Status status = h.new Status();
        h.status = status;
        h.stars = h.new Stars();
        hud.addFragment(h.stars, "hud", Fragment.Placement.at(Fragment.Anchor.TOP_RIGHT, 24, 12));
        hud.addFragment(status, "hud", Fragment.Placement.at(Fragment.Anchor.TOP_RIGHT, 24, 20));
        hud.addFragment(h.new Weapon(), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM_RIGHT, 16, 20));
        CityRadar radar = new CityRadar(g, g.city, hud);
        hud.addFragment(radar.new Minimap(), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM_LEFT, 24, 24));
        hud.add(radar.new MapView());
        hud.addFragment(h.new Location(), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM_LEFT, 24, 232));
        Task task = h.new Task();
        h.task = task;
        hud.addFragment(task, "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM_RIGHT, 16, 16));
        hud.addFragment(h.new CoverStatus(), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM, 0, 108));
        hud.addFragment(h.new QtePrompt(), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM, 0, 170));
        hud.addFragment(h.new FightBars(), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM, 0, 120));
        hud.addFragment(h.prompts = h.new Prompts(), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM_RIGHT, 16, 84));
        hud.addFragment(new TalkCard(g, h), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM_RIGHT, 16, 84));
        hud.addFragment(h.new Glyphs(), "world", Fragment.Placement.at(Fragment.Anchor.SCREEN, 0, 0));
        hud.addFragment(h.new Queue(), "hud", Fragment.Placement.at(Fragment.Anchor.TOP, 0, 100));
        hud.addFragment(h.radio = new DispatchCard(g), "hud", Fragment.Placement.at(Fragment.Anchor.TOP_LEFT, 24, 20));
        hud.addFragment(h.new Needs(), "vitals", Fragment.Placement.at(Fragment.Anchor.TOP_LEFT, 24, 20));
        hud.addFragment(h.new Custody(), "vitals", Fragment.Placement.at(Fragment.Anchor.TOP, 0, 18));
        hud.addFragment(h.new Signs(), "world", Fragment.Placement.at(Fragment.Anchor.SCREEN, 0, 0));
        hud.addFragment(h.new Laser(), "world", Fragment.Placement.at(Fragment.Anchor.SCREEN, 0, 0));
        hud.addFragment(h.new Range(), "hud", Fragment.Placement.at(Fragment.Anchor.TOP, 0, 16));
        hud.addFragment(h.new HotbarBar(), "vitals", Fragment.Placement.at(Fragment.Anchor.BOTTOM, 0, 22));
        // the inherited action bar and party frame have no place in DevCity: the five-slot hotbar and the held firearm
        // selector (Q, seven sectors) stand in for them
        hud.radial.selector = h.new Selector();
        for (String id : new String[]{"actionbar", "party"}) hud.hide(id);
    }

    float ts(float size) { return size * g.ui.settings.values.textScale; }
    Status status;
    Stars stars;
    Task task;

    /** Clock, health and money, 0 gone to 1 there. For the checks. */
    public float statusShown() { return status == null ? 0 : status.shown; }
    /**
     * The bottom-right column, from the corner up: the equipped weapon and its rounds, the task panel, the KLASP prompts.
     * Each layer is lifted by what is visible beneath it (eased with the fades), so the weapon's count never sits under a
     * prompt and a prompt never covers the rounds, whatever shows or hides.
     */
    public float weaponShown() {
        if (!g.player.alive || hud.scene != Hud.Scene.WORLD) return 0;
        return Math.max(status == null ? 1 : status.shown, city.loadout.drawn() != null ? 1 : 0);
    }
    /** How far the task panel rises: the weapon block's height (with a gap) as far as it shows. */
    public float liftOverWeapon() { return weaponShown() > .01f ? Weapon.ICON_H + weaponText() + 14 : 0; }
    float weaponText() { return Math.max(58, 4 + ts(22) + 8 + ts(16) + 4); }
    /** How far the KLASP prompts rise: over the weapon, and the task panel's space when no task is showing is given back. */
    public float liftForPrompts() { return liftOverWeapon() - 68 + (task == null ? 0 : task.alpha * (task.height() + 12)); }
    /** Panels down the right side grow with the text, but never past the middle of a small window. */
    float side(float w) { return Math.min(ts(w), Math.max(200, hud.w * .36f)); }

    /** Where the top middle column goes: its centre, its top and how wide it may be. */
    float[] top;
    /** Between the radio and the stars if it fits, under the radio if it doesn't. */
    public float[] topColumn(float want) {
        boolean talking = radio != null && (radio.alpha > 0 || radio.active());
        float left = talking ? 24 + radio.width() + 14 : 16, right = hud.w - 24 - corner() - 14, y = 16;
        if (right - left < want && talking) { left = 16; y = 20 + radio.height() + 14; }
        want = Math.min(want, right - left);
        return top = new float[]{Math.max(left + want / 2, Math.min(right - want / 2, hud.w / 2f)), y, want};
    }
    /** How far the top right corner reaches in. */
    private float corner() {
        float w = status == null ? 0 : status.reach;
        if (stars != null && (stars.alpha > 0 || stars.active())) w = Math.max(w, stars.width());
        return w;
    }
    /** The bottom middle column: its centre, clear of the map and the prompts. */
    public float bottomColumn(float want) {
        float left = 24 + 192 + 12, right = hud.w - 16 - (prompts != null && prompts.alpha > 0 || task != null && task.alpha > 0 ? side(320) + 12 : 0);
        return right - left < want ? (left + right) / 2 : Math.max(left + want / 2, Math.min(right - want / 2, hud.w / 2f));
    }
    Prompts prompts;
    public boolean moneyShown() { return g.time - city.notices.lastMoneyAt < 6 || moneyRequested; }
    public boolean moneyRequested;

    static String money(long v) { return "$" + String.format("%,d", v); }

    /**
     * The status stack, top right: the time and the day on the first row (always shown); under it the red health
     * bar with its heart, the armor bar while armor is worn, the green Pocket Cash and the blue Checking, each with its $;
     * to the right of the stack the equipped weapon's icon (a fist when no gun is in hand) with the loaded and reserve
     * rounds beside it. Everything but the clock fades after five quiet seconds and comes back with combat, damage, aiming,
     * a weapon change, a transaction, critical health or the Show HUD key; critical health stays until it is resolved.
     */
    final class Status extends Fragment {
        Status() { super("city.status"); }
        double activeUntil = -99;
        Object lastGun; long lastCash = Long.MIN_VALUE, lastChecking = Long.MIN_VALUE; float lastHp = -1;
        /** The weapon icon's box: every weapon icon (the fist included) is fitted into it. */
        final Balance cashLine = new Balance(), checkingLine = new Balance();
        static final class Balance {
            long target = Long.MIN_VALUE, start, delta;
            double at = -99, duration = 1;
            long value(long amount, double now) {
                if (target == Long.MIN_VALUE) start = target = amount;
                double t = Math.clamp((now - at) / duration, 0, 1);
                long shown = t >= 1 ? target : start + Math.round((target - start) * t * (2 - t));
                if (amount != target) {
                    start = shown;
                    delta = amount - target;
                    target = amount;
                    at = now;
                    duration = 0.18 + Math.min(0.52, Math.log10(1 + Math.abs(delta)) * 0.13);
                }
                return shown;
            }
        }
        /** One account line: "$" and the balance in its colour, right-aligned; the signed change to its left while fresh. */
        float moneyLine(Ui2D ui, float sx, float yy, long value, int col, String label, Balance line) {
            value = line.value(value, g.time);
            double age = g.time - line.at;
            long delta = line.delta;
            String v = String.format("%,d", value);
            float w1 = ui.right(ui.money, v, sx, yy, ts(30), col);
            float w2 = ui.right(ui.money, "$", sx - w1 - 4, yy, ts(30), col);
            float lx = sx - w1 - w2 - 14;
            if (age < 3 && delta != 0) {
                float alpha = ui.alpha;
                ui.alpha *= (float)Math.clamp((3 - age) / 0.55, 0, 1);
                lx -= ui.right(ui.money, (delta > 0 ? "+" : "-") + "$" + String.format("%,d", Math.abs(delta)), lx, yy + 8 + 5 * (float)Math.exp(-10 * age), ts(18), delta > 0 ? 0xFFB8F0B0 : 0xFFFF9A8A) + 12;
                ui.alpha = alpha;
            }
            if (label != null) lx -= ui.right(ui.body, label, lx, yy + 9, ts(14), Style.DIM);
            edge = Math.max(edge, sx - lx);
            return yy + 36;
        }
        float shown;
        /** How far in from the right it's drawn, this frame and settled. */
        float edge, reach;
        @Override public float width() { return 330; }
        @Override public float height() { return 210; }
        boolean critical() { return g.player.alive && g.player.hp < g.player.maxHp() * 0.25f; }
        void wake() {
            var p = g.player;
            Object gun = city.loadout.drawn();
            long cash = city.money.pocketOf(city.me), chk = city.money.checkingOf(city.me);
            boolean changed = gun != lastGun || cash != lastCash || chk != lastChecking || Math.abs(p.hp - lastHp) > 0.01f;
            lastGun = gun; lastCash = cash; lastChecking = chk; lastHp = p.hp;
            boolean combat = g.time - p.cs.lastHurt < 5 || p.cs.aim > 0.05f || city.firearms.firedWithin(5) || p.cs.busy();
            if (changed || combat || moneyRequested || city.focus.active || g.ui.showHud) activeUntil = g.time + 5;
        }
        @Override public void draw(Ui2D ui, float x, float y) {
            wake();
            var p = g.player;
            float target = critical() || g.time < activeUntil || g.ui.settings.values.hudAlways ? 1 : 0;
            shown += (target - shown) * Math.min(1, 0.15f);
            // under the wanted block while it shows (the stars and their identifier row)
            // Reserve the entire footprint from the first visible star through the last fade frame.
            if (stars != null && stars.alpha > 0) y += stars.height();
            float sx = x + width();
            // the clock and the day
            int m = (int) Math.floor(g.state.hourOfDay() * 60) % 1440;
            String clock = String.format("%02d:%02d", m / 60, m % 60), day = g.state.weekdayName().toUpperCase();
            float cw = ui.right(ui.money, clock, sx, y, ts(30), Style.TEXT);
            edge = cw + 12 + ui.right(ui.body, day, sx - cw - 12, y + 10, ts(16), Style.DIM);
            float a = ui.alpha * shown;
            if (a > .01f) edge = Math.max(edge, 236);
            if (a <= .01f) settle();
            if (a <= 0.01f) return;
            float was = ui.alpha; ui.alpha = a;
            float yy = y + 44, bw = 200;
            // health: the bar and the heart beside it
            float frac = Math.max(0, Math.min(1, p.hp / Math.max(1, p.maxHp())));
            boolean pulse = critical() && (hud.now * 2.5 % 1) < 0.5;
            heart(ui, sx - bw - 24, yy + 7, 9, pulse ? 0xFFFF7A6A : 0xFFE0483C);
            ui.rect(sx - bw, yy + 2, bw, 10, 0xB0000000);
            ui.rect(sx - bw, yy + 2, bw * frac, 10, 0xFFD23C34);
            if (g.ui.settings.values.textScale > 1.15f || g.ui.showHud) ui.right(ui.body, String.format("%.0f", p.hp), sx - bw - 40, yy - 2, ts(14), Style.TEXT);
            yy += 18;
            // armor while it is worn (or damaged)
            float armor = city.loadout.armor();
            if (armor > 0) {
                ui.rect(sx - bw, yy, bw, 6, 0xB0000000);
                ui.rect(sx - bw, yy, bw * Math.min(1, armor / 100f), 6, Style.ARMOR);
                yy += 12;
            }
            // stamina and Focus only in their action states
            if (p.sprinting || p.stamina < p.maxStamina() * 0.98f) { ui.rect(sx - bw, yy, bw, 4, 0x90000000); ui.rect(sx - bw, yy, bw * p.stamina / Math.max(1, p.maxStamina()), 4, 0xFFE8C850); yy += 10; }
            if (city.focus.unlocked && (city.focus.active || city.focus.meter < dark.combat.Focus.MAX)) { ui.rect(sx - bw, yy, bw, 4, 0x90000000); ui.rect(sx - bw, yy, bw * city.focus.meter / dark.combat.Focus.MAX, 4, 0xFFB98AE8); yy += 10; }
            yy += 4;
            // the money: green Pocket Cash; blue Checking beneath it in the same style whenever Checking is relevant (it
            // changed, a purchase is being made, the HUD is revealed); each with the signed change beside it for a moment
            boolean expanded = g.ui.showHud;
            long cashNow = city.money.pocketOf(city.me), chkNow = city.money.checkingOf(city.me);
            yy = moneyLine(ui, sx, yy, cashNow, Style.CASH, expanded ? "Cash" : null, cashLine);
            if (expanded || checkingLine.target != chkNow || g.time - checkingLine.at < 6 || moneyRequested || hud.screen != null)
                moneyLine(ui, sx, yy, chkNow, Style.CHECKING, expanded ? "Checking" : null, checkingLine);
            ui.alpha = was;
            settle();
        }
        private void settle() { reach = edge > reach ? edge : reach + (edge - reach) * .1f; }
        void heart(Ui2D ui, float cx, float cy, float r, int col) {
            ui.disc(cx - r * 0.5f, cy - r * 0.25f, r * 0.58f, col);
            ui.disc(cx + r * 0.5f, cy - r * 0.25f, r * 0.58f, col);
            ui.tri(cx - r * 1.05f, cy - r * 0.05f, cx + r * 1.05f, cy - r * 0.05f, cx, cy + r * 1.05f, col);
        }
    }

    /**
     * The equipped weapon, bottom right: its class icon (a fist when no gun is in hand) with the loaded and reserve rounds
     * under it, and RELOAD / EMPTY / RELOADING when it matters. It shows and fades with the status stack (combat, aiming,
     * a weapon change, the Show HUD key), and stays while a gun is out.
     */
    final class Weapon extends Fragment {
        Weapon() { super("city.weapon"); }
        static final float ICON_W = 132, ICON_H = 56;
        @Override public float width() { return ICON_W + 8; }
        @Override public float height() { return ICON_H + weaponText(); }
        @Override public void draw(Ui2D ui, float x, float y) {
            var gun = city.loadout.drawn();
            float a = ui.alpha * Math.max(status == null ? 1 : status.shown, gun != null ? 1 : 0);
            if (a <= 0.01f) return;
            float was = ui.alpha; ui.alpha = a;
            String melee = gun == null && !g.player.sheathed ? CityItems.meleeIcon(g.player.main()) : null;
            String icon = gun != null ? CityItems.icon(gun.def) : melee != null ? melee : "weapon_unarmed";
            // every icon, fist included, is fitted into the same box at the same place, so none reads larger than another
            float ix = x + width() - ICON_W, iy = y;
            ui.imgFit(icon, ix + 1.5f, iy + 2, ICON_W, ICON_H, 0x90000000);   // a soft drop shadow, no box behind it
            ui.imgFit(icon, ix, iy, ICON_W, ICON_H, 0xFFFFFFFF);
            if (gun != null) {
                var st = CityItems.GUNS.get(gun.def.id);
                int reserve = st.ammo() == null ? 0 : g.player.count(st.ammo());
                float right = ix + ICON_W, ry = iy + ICON_H + 4;
                // loaded / reserve in the heavy face (the thin italic vanished over bright skies and foliage)
                float rw = ui.right(ui.money, String.valueOf(reserve), right, ry, ts(22), 0xFFC8CCD0);
                ui.right(ui.money, gun.charges + " /", right - rw - 6, ry, ts(22), gun.charges == 0 ? 0xFFFF7A6A : 0xFFFFFFFF);
                if (gun.charges == 0) ui.right(ui.prompt, reserve > 0 ? "RELOAD" : "EMPTY", right, ry + ts(22) + 8, ts(16), 0xFFFF7A6A);
                else if (city.firearms.reloading()) ui.right(ui.prompt, "RELOADING", right, ry + ts(22) + 8, ts(16), Style.DIM);
            }
            ui.alpha = was;
        }
    }

    /**
     * The wanted level, at the very top right: six star positions while a known response exists. The tier is
     * the count; the phase is how they look - outlined for an unknown-suspect (local) incident, gray for a developed
     * description before contact, filled white during direct enforcement, flashing white and blue for a lost-contact
     * search (steady with reduced motion), and a single red star once active response ends. Under the stars, the case's
     * identifiers: what the police have on you for the case the stars show - your identity, an accomplice, each garment
     * slot, the cameras. Each is a small icon with its word under it: dim with "?" while unknown, lit with a red bar when it
     * is known and still on you, struck through once you have shed it. A newly known identifier plays its cue.
     */
    final class Stars extends Fragment {
        Stars() { super("city.stars"); fadeOut = 0.4f; }
        static final float R = 17, GAP = 44, CELL = 34, ROW = 46, STEP = 46;   // STEP: one heat icon to the next, wide enough for its label
        final java.util.Set<String> known = new java.util.HashSet<>();
        long knownCase;
        /** When residual heat last settled on the player (its label shows for five seconds), and whether it was on last frame. */
        double heatAt = -99; boolean wasResidual; static final float HEAT_TEXT = 5;
        @Override protected boolean active() { int[] h = city.enforcement.hud(); return g.player.alive && (h[0] > 0 || h[1] == dark.law.Enforcement.Phase.RESIDUAL.ordinal()); }
        @Override public float width() { return GAP * (dark.law.Enforcement.MAX_STARS - 1) + R * 2 + 8; }
        @Override public float height() { return R * 2 + 12 + (rows().isEmpty() ? 0 : ROW + 6); }
        java.util.List<dark.law.Enforcement.IdRow> rows() { return city.enforcement.hud()[0] > 0 ? city.enforcement.identifiers().stream().filter(r -> HEAT.containsKey(r.key())).toList() : java.util.List.of(); }
        @Override public void draw(Ui2D ui, float x, float y) {
            int[] h = city.enforcement.hud();
            var ph = dark.law.Enforcement.Phase.values()[h[1]];
            float cy = y + R + 4, size = R * 2 + 6;
            boolean residual = ph == dark.law.Enforcement.Phase.RESIDUAL;
            if (residual && !wasResidual) heatAt = hud.now;
            wasResidual = residual;
            if (residual) {
                // heat: nobody's responding, but they remember. "HEAT" slides in for a few seconds
                // red stars at the kept tier
                float sx = x + width() - R - 4;
                String heatIcon = city.enforcement.heatDescribed() ? "wanted_heat" : "wanted_heatandsuspectunknown";
                for (int i = 0; i < Math.max(1, h[0]); i++) star(ui, heatIcon, sx - i * GAP, cy, size);
                sx -= (Math.max(1, h[0]) - 1) * GAP;
                float since = (float) (hud.now - heatAt);
                if (since < HEAT_TEXT) {
                    float in = Math.min(1, since / 0.25f), out = Math.min(1, (HEAT_TEXT - since) / 0.6f), a = Math.min(in, out);
                    float ease = 1 - (1 - in) * (1 - in) * (1 - in);
                    int alpha = (int) (a * 255) << 24;
                    ui.centeredFade("HEAT", sx - R - 30 + 14 * (1 - ease), cy - 8, 15, alpha | 0x00FF5A4A);
                }
                identifiers(ui, x, y);
                return;
            }
            if (h[0] == 0) return;
            boolean reduced = g.ui != null && g.ui.settings != null && g.ui.settings.values.reducedMotion;
            boolean lit = hud.now * 2 % 1 < 0.5;
            // the star by what the police are doing (Asset Queue icons): pursued; responding to a description; searching
            // since the visual was lost (flashing between pursued and lost); a local incident, suspect unknown
            String icon = switch (ph) {
                case FILLED -> "wanted_inpursuit";
                case FLASHING -> lit || reduced ? "wanted_inpursuit" : "wanted_visuallost";
                case DEVELOPED -> "wanted_copsresponding";
                case OUTLINED -> "wanted_suspectunknown";
                default -> "wanted_inpursuit";
            };
            for (int i = 0; i < h[0]; i++) star(ui, icon, x + width() - R - 4 - i * GAP, cy, size);
            identifiers(ui, x, y);
        }
        /** What they've got on you, right-aligned under the stars: identity, accomplice, outfit, weapon, CCTV. */
        private void identifiers(Ui2D ui, float x, float y) {
            var rows = rows();
            long shown = city.enforcement.shownCase();
            if (shown != knownCase) { knownCase = shown; known.clear(); }   // new case, new file: the cue plays again
            boolean fresh = false;
            float ix = x + width() - rows.size() * STEP + (STEP - CELL), iy = y + R * 2 + 14;
            for (var r : rows) {
                boolean unknown = r.state().equals("UNKNOWN"), match = r.state().equals("MATCH") || r.state().equals("RECORDED") || r.state().equals("ACQUIRED");
                if (!unknown && known.add(r.key())) fresh = true;
                String badge = HEAT.get(r.key());
                int tint = unknown ? 0x48FFFFFF : match ? 0xFFFFFFFF : 0x80FFFFFF;
                ui.img(badge, ix + 1, iy - 2, CELL - 2, Style.fade(tint, ui.alpha));
                if (unknown) ui.centeredFade("?", ix + CELL / 2, iy + (CELL - 2) / 2 - 8, 12, 0xD0FFFFFF);
                if (!unknown && !match) ui.line(ix + 6, iy + CELL - 8, ix + CELL - 6, iy + 4, 2.5f, 0xE0FFFFFF);
                ui.centeredFade(r.label(), ix + CELL / 2, iy + CELL + 1, 9, unknown ? 0x90FFFFFF : 0xFFE8E4DC);
                ix += STEP;
            }
            if (fresh) city.wantedCue();
        }
        /** The heat identifiers' icons (Asset Queue); an identifier with no icon is not shown. */
        static final java.util.Map<String, String> HEAT = java.util.Map.of("id", "heat_identity", "associate", "heat_accomplice", "outfit", "heat_outfit", "weapon", "heat_weapon", "cctv", "heat_cctvcloud");
        void star(Ui2D ui, String icon, float cx, float cy, float size) { ui.img(icon, cx - size / 2, cy - size / 2, size, Style.fade(0xFFFFFFFF, ui.alpha)); }
    }

    final class Selector implements rpg.ui.RadialWheel.Selector {
        static final int MELEE = 4, THROW = 5, FISTS = 6;
        static final String[] KIND = {"Handgun 1", "Handgun 2", "Long gun 1", "Long gun 2", "Melee", "Throwables", "Unarmed"};
        private final rpg.item.ItemStack[] choice = new rpg.item.ItemStack[2];
        @Override public int slices() { return KIND.length; }

        private int category(rpg.item.ItemStack s) {
            if (s == null || CityItems.meleeIcon(s.def) == null) return -1;
            return s.def.family == rpg.item.ItemDef.Family.THROWN ? THROW : MELEE;
        }

        private rpg.item.ItemStack select(int slice, int step) {
            var items = new java.util.ArrayList<rpg.item.ItemStack>();
            var hand = g.player.eq.get(rpg.item.ItemDef.Slot.MAIN);
            if (category(hand) == slice) items.add(hand);
            for (var grid : g.player.grids()) for (var it : grid.stacks())
                if (category(it) == slice) items.add(it);
            int k = slice - MELEE;
            int current = Math.max(0, items.indexOf(choice[k]));
            return choice[k] = items.isEmpty() ? null : items.get(Math.floorMod(current + step, items.size()));
        }

        @Override public void cycle(int slice, int step) {
            if (slice == MELEE || slice == THROW) select(slice, step);
        }

        private java.util.List<rpg.item.ItemStack> wheelItems() {
            var list = city.loadout.slots();
            list.add(select(MELEE, 0));
            list.add(select(THROW, 0));
            list.add(null);
            return list;
        }

        /** Why nothing can be drawn now (null: free to switch). */
        String blocked() {
            if (!g.player.alive) return "Down";
            if (g.law.inCustody(g.player)) return "Restrained";
            if (g.player.reacting) return "Not now";
            return null;
        }
        String owner(rpg.item.ItemStack s) {
            return city.loadout.owns(city.me, s) ? "Owned" : city.loadout.issued.containsKey(s.origin) ? "Issued (department)" : "Not yours";
        }
        @Override public void draw(Ui2D ui, float cx, float cy, float r, int hovered, float grow) {
            var slots = wheelItems();
            var drawn = g.player.eq.get(rpg.item.ItemDef.Slot.MAIN);
            String block = blocked();
            final int pink = 0xFFFF719D, mint = 0xFF75E7C5, white = 0xFFFFFAF2;
            float inner = 63, scale = Math.min(1, r / 212);
            float type = Math.min(ts(1), 1.12f) * scale;
            ui.disc(cx, cy, r + 9, 0x8603080F);
            ui.disc(cx, cy, r + 4, 0xFA0A0D15);
            double arc = 2 * Math.PI / slices();
            for (int i = 0; i < slices(); i++) {
                double mid = -Math.PI / 2 + i * arc, lo = mid - arc/2 + .012, hi = mid + arc/2 - .012;
                var s = slots.get(i);
                boolean lit = i == hovered, here = i == FISTS ? drawn == null : s != null && s == drawn;
                int accent = lit ? pink : here ? mint : 0xFF414956;
                ui.sector(cx, cy, inner, r, lo, hi, lit ? 0xFF562A41 : here ? 0xFF193336 : s == null ? 0xFF161B25 : 0xFF242B37);
                ui.sector(cx, cy, r - (lit ? 6 : 3), r, lo, hi, accent);
                if (lit || here) ui.sector(cx, cy, inner, inner + 3, lo, hi, here ? mint : pink);
                float dist = inner + (r - inner) * .55f;
                float ix = cx + (float)Math.cos(mid)*dist, iy = cy + (float)Math.sin(mid)*dist;
                ui.flatCentered(KIND[i].toUpperCase(java.util.Locale.ROOT), ix, iy-42*scale, 11*type, lit ? white : here ? mint : 0xFFB4BCCA);
                if (s == null && i != FISTS) {
                    ui.ring(ix,iy,12*scale,1.5f,accent);
                    ui.line(ix-5*scale,iy,ix+5*scale,iy,2,Style.DIM);
                    ui.flatCentered("Empty",ix,iy+21*scale,12*type,Style.DIM);
                    continue;
                }
                String icon = i == FISTS ? "weapon_unarmed" : i >= MELEE ? CityItems.meleeIcon(s.def) : CityItems.icon(s.def);
                float w = (lit ? 91 : 80)*scale, h = (lit ? 49 : 43)*scale;
                ui.imgFit(icon,ix-w/2,iy-h/2-3,w,h,block == null ? white : Style.FAINT);
                String line = here ? "IN HAND" : i == FISTS ? "" : "x" + s.amount;
                int color = here ? mint : white;
                if (i < MELEE) {
                    var st = CityItems.GUNS.get(s.def.id);
                    int reserve = st.ammo() == null ? 0 : g.player.count(st.ammo());
                    line = s.charges + " / " + reserve;
                    if (s.charges == 0) color = 0xFFFF9278;
                    float fill = Math.min(1, (float)s.charges / Math.max(1,dark.item.Guns.magazine(s)));
                    ui.rect(ix-25*scale,iy+39*scale,50*scale,2,0xFF49515D);
                    if (fill > 0) ui.rect(ix-25*scale,iy+39*scale,50*scale*fill,2,lit ? pink : color);
                }
                ui.flatCentered(line,ix,iy+21*scale,13*type,color);
            }
            var pick = hovered >= 0 ? slots.get(hovered) : null;
            boolean gun = pick != null && hovered < MELEE;
            String key = g.ui.settings.values.label(rpg.Preferences.Action.WEAPON_WHEEL);
            String drop = g.ui.settings.values.label(rpg.Preferences.Action.DROP);
            ui.disc(cx, cy, inner-5, 0xFF111520);
            ui.ring(cx, cy, inner-6, 1.5f, 0xFF444957);
            ui.flatCentered(block != null ? "LOCKED" : hovered < 0 ? "CANCEL" : pick == null ? "FISTS" : "EQUIP",cx,cy-17,15*type,white);
            ui.flatCentered("Release " + key,cx,cy+5,12*type,pink);
            float by = cy + r + 17, width = Math.min(520,hud.w-20);
            ui.rect(cx-width/2,by,width,66,0xF30D111B);
            ui.rect(cx-34,by,68,3,pink);
            String name = hovered < 0 ? "Weapons" : pick == null ? "Unarmed" : pick.def.name;
            String detail = block != null ? block : hovered < 0 ? "Move to select" : gun ? owner(pick) + "    /    " + drop + "  Drop" + kit(pick)
                    : pick == null ? "Bare hands" : "Scroll to cycle";
            ui.flatCentered(name,cx,by+9,20*type,white);
            ui.flatCentered(detail,cx,by+37,14*type,block == null ? Style.DIM : pink);
        }
        @Override public void fit(int slice, String part) {
            if (slice < 0 || slice >= MELEE) return;
            var s = city.loadout.slots().get(slice); if (s == null) return;
            String why = blocked() != null ? blocked() : city.loadout.field(s, part);
            if (why != null) city.notices.refuse(why); else hud.deviceSound("UI_select", 0.3f);
        }
        /** What can go on or come off here and now, with its key. */
        private String kit(rpg.item.ItemStack s) {
            var b = new StringBuilder(); var keys = g.ui.settings.values;
            for (String part : new String[]{"suppressor", "flashlight"}) {
                var on = city.loadout.fitted(s, part); if (!on && city.loadout.why(s, part) != null) continue;
                b.append("    /    ").append(keys.label(part.equals("suppressor") ? rpg.Preferences.Action.RELOAD : rpg.Preferences.Action.WEAPON_LIGHT)).append(on ? "  Remove " : "  Fit ").append(part.equals("suppressor") ? "suppressor" : "light");
            }
            return b.toString();
        }
        @Override public void drop(int slice) {
            if (slice < 0 || slice >= MELEE) return;
            var s = city.loadout.slots().get(slice);
            if (s == null) return;
            String why = city.loadout.dropFromWheel(s);
            if (why != null) city.notices.refuse(why); else hud.deviceSound("UI_select", 0.3f);
        }
        @Override public void pick(int slice) {
            if (slice < 0 || slice >= slices()) return;
            var s = wheelItems().get(slice);
            String block = blocked();
            if (block != null) { city.notices.refuse(block); return; }
            if (s == null || slice >= MELEE) {
                city.loadout.holsterHand();
                if (s != null) {
                    city.hotbar.useCarried(s);
                    if (g.player.main() == s.def && g.player.sheathed) {
                        g.player.sheatheAt = g.time - g.player.sheatheTime();
                        g.combat.sheathe(g.player, false);
                    }
                }
                else if (g.player.main() != null) {
                    var result = g.items.unequip(g.player, rpg.item.ItemDef.Slot.MAIN);
                    if (result.rejected()) city.notices.refuse(result.reason());
                }
                return;
            }
            if (s == city.loadout.drawn()) return;
            String why = city.loadout.draw(s);
            if (why != null) city.notices.refuse(why);
            else hud.deviceSound("UI_select", 0.4f);
        }
    }

    /** The job you're on: what it is, how far along, what's next and how far off it is. */
    final class Task extends Fragment {
        Task() { super("city.task"); fadeIn = .18f; fadeOut = .2f; }
        @Override protected boolean active() { return g.player.alive && city.tasks.active != null; }
        @Override public float width() { return side(280); }
        @Override public float height() { return ts(54); }
        String title = "", step = "", label = "", far = ""; float done = -1;
        @Override public void draw(Ui2D ui, float x, float y) {
            var a = city.tasks.active;
            if (a != null) {
                title = a.def.title(); step = Math.min(a.step + 1, a.def.steps().size()) + "/" + a.def.steps().size();
                label = city.tasks.label() == null ? "" : city.tasks.label();
                float[] wp = city.tasks.waypoint(); far = wp == null ? "" : String.format("%.0f m", Math.hypot(wp[0] - g.player.x, wp[2] - g.player.z));
                var s = a.current(); done = s != null && s.seconds() > 0 ? a.timer / s.seconds() : -1;
            }
            y -= liftOverWeapon();   // above the weapon block
            float w = width(), h = height(), head = ts(25), pad = 14;
            Cue.slab(ui, x, y, w, h, Cue.BLUE); Cue.head(ui, x, y, w, head);
            float sw = ui.right(ui.menu, step, x + w - 10, y + ts(6), ts(12), Cue.MUTED);
            Cue.line(ui, ui.menu, title, x + pad, y + ts(5), ts(14), w - pad - sw - 20, Cue.TEXT);
            float fw = far.isEmpty() ? 0 : ui.right(ui.body, far, x + w - 10, y + head + ts(7), ts(13), Cue.BLUE) + 10;
            Cue.line(ui, ui.body, label, x + pad, y + head + ts(7), ts(13), w - pad - 10 - fw, Cue.TEXT);
            if (done >= 0) Cue.bar(ui, x + 4, y + h - 3, w - 4, 3, done, Cue.GREEN);
        }
    }

    /** What the game's telling you, top middle, worst first. Bold is what, plain is the rest. */
    final class Queue extends Fragment {
        Queue() { super("city.queue"); fadeIn = .01f; fadeOut = .01f; }
        double drawn = -1;
        @Override protected boolean active() { return !city.notices.showing().isEmpty(); }
        @Override public float width() { return Math.min(ts(400), hud.w - 32); }
        @Override public float height() { return ts(28); }
        @Override public void draw(Ui2D ui, float x, float y) {
            boolean calm = hud.settings != null && hud.settings.values.reducedMotion;
            float dt = (float) Math.clamp(hud.now - drawn, 0, .1), a = ui.alpha, at = 0, size = ts(14), step = ts(18), room = top == null ? width() : Math.min(width(), top[2]);
            drawn = hud.now;
            for (var n : city.notices.showing()) {
                int hue = switch (n.kind()) { case CRITICAL -> Cue.RED; case NO -> Cue.AMBER; case MONEY -> n.text().startsWith("-") ? Cue.AMBER : Cue.GREEN; case INFO -> Cue.BLUE; };
                int split = n.kind() == Notices.Kind.MONEY ? n.text().indexOf(' ') : n.text().indexOf(": ");
                String count = n.times() > 1 ? "x" + n.times() : ""; float side = count.isEmpty() ? 0 : ui.width(ui.menu, count, size) + 12, icon = ts(30);
                // set word by word, bold up to the colon
                var words = n.text().split(" "); var px = new float[words.length]; var row = new int[words.length]; var bold = new boolean[words.length];
                float cx = 0, wide = 0, max = room - icon - 14 - side, gap = ui.width(ui.body, " ", size); int rows = 0, seen = 0;
                for (int i = 0; i < words.length; i++) {
                    bold[i] = split >= 0 && seen <= split; seen += words[i].length() + 1;
                    if (bold[i] && words[i].endsWith(":")) words[i] = words[i].substring(0, words[i].length() - 1);
                    float ww = ui.width(bold[i] ? ui.menu : ui.body, words[i], size);
                    if (cx > 0 && cx + ww > max) { rows++; cx = 0; }
                    px[i] = cx; row[i] = rows; wide = Math.max(wide, cx + ww); cx += ww + gap + (bold[i] && i + 1 < words.length && seen > split ? 3 : 0);
                }
                float w = icon + wide + side + 14, h = (rows + 1) * step + ts(10), tx = x + (width() - w) / 2;
                n.show = Math.min(1, n.show + dt / .16f);
                float in = calm ? 1 : 1 - (1 - n.show) * (1 - n.show), out = Math.min(1, n.left() / .22f);
                // the pile closes up by itself when one goes
                n.y = Float.isNaN(n.y) || calm ? at : n.y + (at - n.y) * Math.min(1, dt * 16);
                float ty = y + n.y - (1 - in) * 10;
                ui.alpha = a * in * out;
                Cue.slab(ui, tx, ty, w, h, hue);
                float my = ty + h / 2, mx = tx + 4 + (icon - 4) / 2, r = ts(6.5f);
                switch (n.kind()) { case CRITICAL -> Cue.alert(ui, mx, my, r, hue); case NO -> Cue.no(ui, mx, my, r, hue); case INFO -> Cue.info(ui, mx, my, r, hue); case MONEY -> ui.text(ui.money, "$", mx - ui.width(ui.money, "$", ts(16)) / 2, my - ts(9.5f), ts(16), hue); }
                for (int i = 0; i < words.length; i++) ui.text(bold[i] ? ui.menu : ui.body, words[i], tx + icon + px[i], ty + ts(5.5f) + row[i] * step, size, bold[i] && n.kind() == Notices.Kind.MONEY ? hue : bold[i] || split < 0 ? Cue.TEXT : 0xFFC9D3DE);
                if (!count.isEmpty()) ui.right(ui.menu, count, tx + w - 10, ty + (h - size * 1.2f) / 2, size, Cue.MUTED);
                at += h + 6;
            }
            ui.alpha = a;
        }
    }

    private DispatchCard radio;
    /** Only what's gone critical, top left: a word each. */
    final class Needs extends Fragment {
        Needs() { super("city.needs"); }
        @Override protected boolean active() { var n = city.needs; return g.player.alive && (!city.habits.showing(g.player).isEmpty() || n.hunger >= n.critical || n.rest >= n.critical || n.fatigue >= n.critical); }
        @Override public float width() { return 300; }
        @Override public float height() { return ts(24); }
        float under;
        @Override public void draw(Ui2D ui, float x, float y) {
            float to = radio != null && radio.alpha > 0 ? radio.height() + 14 : 0;   // the radio has this corner first
            under = to > under ? to : under + (to - under) * .2f; y += under;
            var n = city.needs;
            String[] words = {"Hungry", "Sleepy", "Worn out"};
            float[] v = {n.hunger, n.rest, n.fatigue};
            for (int i = 0; i < 3; i++) {
                if (v[i] < n.critical) continue;
                float w = ui.width(ui.menu, words[i], ts(13)) + 26;
                Cue.slab(ui, x, y, w, ts(24), Cue.AMBER);
                ui.text(ui.menu, words[i], x + 15, y + ts(4.5f), ts(13), Cue.TEXT);
                x += w + 8;
            }
            // Chris, yours: the word, and how long he's stuck with it
            for (var on : city.habits.showing(g.player)) {
                int s = (int) Math.ceil(on.minutes() * 60); String t = s > 0 ? String.format("%d:%02d", s / 60, s % 60) : "";
                float nw = ui.width(ui.menu, on.name(), ts(13)), w = nw + 26 + (t.isEmpty() ? 0 : ui.width(ui.menu, "00:00", ts(13)) + 10);
                Cue.slab(ui, x, y, w, ts(24), on.crash() ? Cue.RED : Cue.BLUE); ui.text(ui.menu, on.name(), x + 15, y + ts(4.5f), ts(13), Cue.TEXT);
                if (!t.isEmpty()) ui.right(ui.menu, t, x + w - 10, y + ts(4.5f), ts(13), on.crash() ? Cue.RED : Cue.MUTED);
                x += w + 8;
            }
        }
    }

    /** Doing time: where, how long, and whether the door's open. */
    final class Custody extends Fragment {
        Custody() { super("city.custody"); fadeIn = .2f; fadeOut = .25f; }
        @Override protected boolean active() { return city.law.state == dark.law.CityLaw.State.INCARCERATED; }
        @Override public float width() { return ts(230); }
        @Override public float height() { return ts(50); }
        @Override public void draw(Ui2D ui, float x, float y) {
            int s = (int) Math.ceil(city.law.sentenceLeft);
            boolean shut = city.law.block.lightsOut();
            float w = width(), head = ts(26);
            Cue.slab(ui, x, y, w, height(), Cue.AMBER); Cue.head(ui, x, y, w, head);
            float tw = ui.right(ui.menu, String.format("%d:%02d", s / 60, s % 60), x + w - 12, y + ts(4.5f), ts(16), Cue.AMBER);
            Cue.line(ui, ui.menu, city.law.facility.equals("prison") ? "State Prison" : "County Jail", x + 14, y + ts(5), ts(14), w - tw - 36, Cue.TEXT);
            ui.text(ui.body, shut ? "Lights out" : "Cells open", x + 14, y + head + ts(4), ts(13), shut ? Cue.MUTED : Cue.GREEN);
        }
    }

    /**
     * The location name (set in the location face): the district, and the building when inside one, shown at
     * the lower left above the minimap for a few seconds whenever it changes.
     */
    final class Location extends Fragment {
        Location() { super("city.location"); fadeIn = 0.4f; fadeOut = 0.8f; }
        String shown = ""; double at = -99;
        @Override protected boolean active() {
            var p = DevCity.placeAt(g.player.x, g.player.z);
            String now = p != null && p.use != DevCity.Use.UNIT ? p.name : dark.law.Enforcement.districtName(dark.law.Enforcement.district(g.player.x, g.player.z));
            if (!now.equals(shown)) { shown = now; at = g.time; }
            return g.player.alive && g.time - at < 5 && hud.scene == Hud.Scene.WORLD;
        }
        @Override public float width() { return 420; }
        @Override public float height() { return 40; }
        @Override public void draw(Ui2D ui, float x, float y) {
            if (hud.dialog != null) return;
            String t = shown.isEmpty() ? "" : Character.toUpperCase(shown.charAt(0)) + shown.substring(1);
            float z = Math.min(ts(28), ts(28) * (Math.min(width(), hud.w - 48)) / Math.max(1, ui.width(ui.location, t, ts(28))));
            ui.shadow(ui.location, t, x, y + ts(28) - z, z, Style.TEXT);
        }
    }

    /** The buildings' names over their doors, in view and near enough to read (a street sign's worth of help). */
    final class Signs extends Fragment {
        Signs() { super("city.signs"); }
        @Override public float width() { return 0; }
        @Override public float height() { return 0; }
        @Override public void draw(Ui2D ui, float x0, float y0) {
            var gfx = hud.gfx();
            for (var p : DevCity.PLACES) {
                if (p.use == DevCity.Use.SHOP || p.use == DevCity.Use.OFFICE || p.use == DevCity.Use.UNIT || p.use == DevCity.Use.HOME || p.doors.isEmpty() && p.use != DevCity.Use.PLAZA && p.use != DevCity.Use.PARK) continue;
                float sx, sz;
                if (!p.doors.isEmpty()) { int[] c0 = p.doors.get(0).cells()[0]; sx = c0[0] + 0.5f; sz = c0[1] + 0.5f; } else { sx = p.cx(); sz = p.cz(); }
                float d = (float) Math.hypot(sx - g.player.x, sz - g.player.z);
                if (d > 34 || d < 2.5f) continue;
                if (!p.doors.isEmpty() && d < 22 && !g.ui.showHud) {
                    var entrance = dark.world.CityFixtures.DOORS.get(p.id + "/" + p.doors.get(0).name());
                    if (entrance != null && entrance.fascia != null) continue;
                }
                float[] s = new float[2];
                if (!gfx.project(sx, DevCity.FLOOR + 3.1f, sz, s)) continue;
                float a = Math.min(1, (34 - d) / 8f);
                String name = p.name;
                float size = ts(d < 12 ? 15 : 12), w = ui.width(name, size);
                ui.rect(s[0] - w / 2 - 8, s[1] - 4, w + 16, size + 8, Style.fade(0xC0101418, a));
                ui.rect(s[0] - w / 2 - 8, s[1] + size + 3, w + 16, 2, Style.fade(0xFF7DB9E8, a));
                ui.text(name, s[0] - w / 2, s[1], size, Style.fade(0xFFF2E8D0, a));
            }
        }
    }

    /**
     * The five-slot hotbar, bottom centre: the number key, the stack's icon and count in each slot. It shows
     * with the inventory open (where a right click clears a slot) and for a moment after a slot is pressed or changed.
     */
    final class HotbarBar extends Fragment {
        static final float S = 54, GAP = 6;
        HotbarBar() { super("city.hotbar"); }
        @Override public float width() { return dark.Hotbar.SLOTS * S + (dark.Hotbar.SLOTS - 1) * GAP + 16; }
        @Override public float height() { return S + 16; }
        double lastUse() { double t = city.hotbar.changedAt; for (double u : city.hotbar.usedAt) t = Math.max(t, u); return t; }
        @Override protected boolean active() {
            if (!g.player.alive) return false;
            return hud.scene == Hud.Scene.INVENTORY || hud.scene == Hud.Scene.WORLD && g.time - lastUse() < 3.5;
        }
        @Override public void draw(Ui2D ui, float x, float y) {
            var bar = city.hotbar;
            boolean inv = hud.scene == Hud.Scene.INVENTORY;
            ui.rect(x + 3, y + 4, width(), height(), 0x50000000); ui.rect(x, y, width(), height(), Cue.INK);
            for (int k = 0; k < dark.Hotbar.SLOTS; k++) {
                float sx = x + 8 + k * (S + GAP), sy = y + 8;
                var s = bar.get(k);
                float flash = (float) Math.max(0, 1 - (g.time - bar.usedAt[k]) / 0.35);
                boolean hov = inv && live && ui.hover(sx, sy, S, S);
                ui.rect(sx, sy, S, S, hov ? 0xF0263140 : 0xE0141D28);
                if (flash > 0) ui.rect(sx, sy, S, S, Style.fade(Cue.BLUE, 0.4f * flash));
                ui.border(sx, sy, S, S, 1, s != null ? 0xFF3A4A5C : 0xFF222D3A);
                if (s != null) {
                    hud.itemIcon(ui, s, sx + 6, sy + 6, S - 12, S - 12, 1);
                    if (s.amount > 1) { String n = String.valueOf(s.amount); ui.shadow(ui.menu, n, sx + S - 5 - ui.width(ui.menu, n, 12), sy + S - 18, 12, Cue.TEXT); }
                }
                ui.text(ui.menu, String.valueOf(k + 1), sx + 5, sy + 3, 11, s != null ? Cue.TEXT : Cue.OFF);
                if (hov) {
                    hud.tooltip(s != null ? s.def.name + "\nRight-click: clear" : "Empty slot");
                    if (s != null && ui.rclicked(sx, sy, S, S)) { bar.clear(k); hud.sound("UIbutton2", 0.3f); }
                }
            }
        }
    }

    // ------------------------------------------------------------------ KLASP: the prompts and the pickup glyphs
    /** A key's glyph: the bound key drawn as a keycap, symbol keys with their symbol (resolved from the current bindings, never hardcoded). */
    float keyCap(Ui2D ui, rpg.Preferences.Action action, float x, float y, float size, float a, boolean live) {
        return KeyGlyphs.draw(ui, g.ui.settings.values.label(action), x, y, size, a, live);
    }
    static rpg.Preferences.Action keyOf(dark.klasp.Klasp.Slot s) {
        return switch (s) { case POSITIVE -> rpg.Preferences.Action.INTERACT; case NEGATIVE -> rpg.Preferences.Action.NEGATIVE; case SPECIAL -> rpg.Preferences.Action.SPECIAL; case ATTACK -> rpg.Preferences.Action.ATTACK; };
    }

    /**
     * A quick-time event: what it is, the key (the KLASP positive key, F unless rebound) pulsing with each press, the meter
     * against its threshold and the time left in the window.
     */
    /** Fistfight: wind and balance, and how close you are to getting loose when somebody's got you. */
    final class FightBars extends Fragment {
        FightBars() { super("city.fight"); fadeIn = 0.1f; fadeOut = 0.35f; }
        @Override protected boolean active() { return g.player.alive && city.klasp.qte.current == null && city.melee.inFight(g.player); }
        private boolean held() { var grip = city.melee.grapple.of(g.player); return grip != null && grip.held == g.player; }
        @Override public float width() { return ts(230); }
        @Override public float height() { return ts(held() ? 56 : 40); }
        @Override public void draw(Ui2D ui, float x, float y) {
            var p = g.player;
            float st = p.stamina / Math.max(1, p.maxStamina()), bal = city.melee.balance(p) / dark.melee.Rules.BALANCE_MAX;
            Cue.slab(ui, x, y, width(), height(), held() ? Cue.RED : Cue.BLUE);
            bar(ui, x, y + ts(5), "Stamina", st, st < 0.2f ? Cue.RED : Cue.GREEN);
            bar(ui, x, y + ts(21), "Balance", bal, bal < 0.3f ? Cue.AMBER : Cue.BLUE);
            if (held()) bar(ui, x, y + ts(37), "Escape", Math.min(1, city.melee.grapple.of(p).loose), Cue.RED);
        }
        private void bar(Ui2D ui, float x, float y, String label, float v, int hue) {
            ui.text(ui.menu, label, x + 13, y, ts(12), Cue.TEXT);
            Cue.bar(ui, x + 13 + ts(62), y + ts(4), width() - ts(62) - 25, ts(7), v, hue);
        }
    }

    /** Mash it: the key jumps with every press, the meter's how you're doing, the thin line's how long you've got. */
    final class QtePrompt extends Fragment {
        QtePrompt() { super("city.qte"); fadeIn = 0.06f; fadeOut = 0.2f; }
        @Override protected boolean active() { return g.player.alive && city.klasp.qte.current != null; }
        @Override public float width() { return ts(290); }
        @Override public float height() { return ts(60); }
        private dark.klasp.Qte.Event e;
        @Override public void draw(Ui2D ui, float x, float y) {
            if (city.klasp.qte.current != null) e = city.klasp.qte.current;
            if (e == null) return;
            float w = width(), h = height();
            int hue = !e.done ? Cue.RED : e.succeeded ? Cue.GREEN : Cue.MUTED;
            Cue.slab(ui, x, y, w, h, hue);
            double since = 9; for (double t : e.recent) since = Math.min(since, g.time - t);
            float box = ts(38), ks = box * (e.done || since >= 0.12 ? 1 : 1.14f - (float) since * 1.15f);
            keyCap(ui, keyOf(dark.klasp.Klasp.Slot.POSITIVE), x + ts(16) + (box - ks) / 2, y + (h - ks) / 2, ks, 1, !e.done);
            float tx = x + ts(16) + box + ts(14), bw = x + w - ts(14) - tx;
            ui.text(ui.menu, e.done ? e.succeeded ? "Broke free" : "Held down" : e.prompt, tx, y + ts(10), ts(16), Cue.TEXT);
            if (!e.done) ui.right(ui.body, "Mash", x + w - ts(14), y + ts(12), ts(13), Cue.MUTED);
            Cue.bar(ui, tx, y + ts(35), bw, ts(9), e.progress(), hue);
            if (!e.done) ui.rect(tx, y + ts(49), bw * (float) Math.clamp((e.closes - g.time) / (e.closes - e.opened), 0, 1), 2, 0xB0EFF3F8);
        }
    }

    /** Standing at a wall and being attached to it otherwise look alike. */
    final class CoverStatus extends Fragment {
        CoverStatus() { super("city.cover"); fadeIn = 0.09f; fadeOut = 0.1f; }
        @Override protected boolean active() {
            return g.player.alive && !hud.modal() && (city.cover.active() || city.cover.approach != null);
        }
        @Override public float width() { return ts(240); }
        @Override public float height() { return ts(32); }
        @Override public void draw(Ui2D ui, float x, float y) {
            if (!active()) return;
            var spot = city.cover.spot;
            String label = spot == null ? "Taking cover" : spot.low() ? "Low cover" : "In cover", exit = spot == null ? "Cancel" : "Leave";
            String key = hud.settings.values.label(rpg.Preferences.Action.COVER);
            float size = ts(14), cap = ts(21), lw = ui.width(ui.menu, label, size), kw = KeyGlyphs.width(key, cap), w = 14 + lw + 20 + kw + 8 + ui.width(ui.body, exit, size) + 14, ty = y + ts(7);
            x += (width() - w) * 0.5f;
            Cue.slab(ui, x, y, w, height(), Cue.BLUE);
            ui.text(ui.menu, label, x + 14, ty, size, Cue.TEXT);
            KeyGlyphs.draw(ui, key, x + 34 + lw, y + (height() - cap) / 2, cap, 1, true);
            ui.text(ui.body, exit, x + 42 + lw + kw, ty, size, Cue.MUTED);
        }
    }

    /** What you can do to whatever's in front of you: who or what it is, then a key and a word each. What you can't do is dimmed, with why. */
    final class Prompts extends Fragment {
        private rpg.objects.Corpse loot;
        Prompts() { super("city.klasp"); fadeIn = 0.1f; fadeOut = 0.14f; }
        String title = "", sub = ""; int accent = Cue.BLUE;
        /** Where the panel starts, for whatever stacks on it. */
        float top;
        final java.util.List<dark.klasp.Klasp.Action> rows = new java.util.ArrayList<>();
        @Override protected boolean active() {
            var k = city.klasp;
            return hud.scene == Hud.Scene.WORLD && g.player.alive && !hud.modal() && (k.targeting || k.social.talkingTo() != null || !k.directActions.isEmpty() || !k.armedActions.isEmpty() || !k.eventActions.isEmpty());
        }
        @Override public float width() { return side(320); }
        @Override public float height() { return 130; }
        /** What to show now (kept as it was while fading out). */
        void refresh() {
            var k = city.klasp;
            rows.clear(); loot = null; title = sub = "";
            if (g.player.smoking != null) {
                var s = g.player.smoking;
                title = s.pack.name; sub = s.left + " left"; accent = 0xff000000 | s.pack.color;
                rows.addAll(k.directActions);
            }
            else if (!k.armedActions.isEmpty() && k.aimedAt != null) { title = k.nameOf(k.aimedAt); sub = wanted(k.aimedAt, "At gunpoint"); accent = Cue.RED; rows.addAll(k.armedActions); }
            else if (!k.eventActions.isEmpty() && k.confronted != null && (!k.targeting || k.locked == null || k.locked == k.confronted)) {
                title = k.nameOf(k.confronted); sub = city.events.subtitle(k.confronted); accent = Cue.RED; rows.addAll(k.eventActions);
            }
            else if (k.social.talkingTo() != null) {   // David: let go of aim and the replies used to vanish with the keys still live
                title = "Reply"; sub = k.social.page(); accent = Cue.BLUE; rows.addAll(k.socialActions);
            }
            else if (k.targeting) {
                if (k.locked == null && !k.socialActions.isEmpty() && city.crew.first() != null) { title = k.nameOf(city.crew.first()); sub = "Over there"; accent = Cue.BLUE; rows.addAll(k.socialActions); }
                else if (k.locked == null) { title = "Nobody there"; accent = Cue.MUTED; }
                else {
                    boolean cross = k.social.heated(k.locked); var kind = city.relations.kind(k.locked.id);
                    title = k.nameOf(k.locked); accent = cross ? Cue.AMBER : Cue.BLUE;
                    sub = wanted(k.locked, cross ? "Annoyed" : k.locked.companionOf == city.me ? k.locked.order == rpg.ai.Companions.Order.FOLLOW ? "With you" : "Waiting" : kind == dark.social.Relations.Kind.STRANGER ? (k.locked.knowsPlayer ? "Acquaintance" : "Stranger") : kind.name().charAt(0) + kind.name().substring(1).toLowerCase().replace('_', ' '));
                    rows.addAll(k.socialActions);
                    // the opener the attack button will throw, shown before it's pressed
                    String op = k.openerPreview();
                    rows.add(new dark.klasp.Klasp.Action(dark.klasp.Klasp.Slot.ATTACK, "opener", op == null ? "Attack" : op, op != null, op == null ? city.melee.openerWhy(g.player, k.locked) : null));
                }
            } else if (!k.directActions.isEmpty() && k.direct != null) {
                title = k.nameOf(k.direct); accent = Cue.GREEN; rows.addAll(k.directActions);
                boolean theft = false; for (var r : rows) theft |= r.label().endsWith(THEFT);
                if (k.direct instanceof rpg.objects.Corpse body) { loot = body; theft = body.isTheft(g.player); if (body.empty(g) && city.money.pocketOf(body.body) <= 0) { sub = "Empty"; theft = false; } }
                if (theft) { sub = "Theft"; accent = Cue.AMBER; }
            }
        }
        private static final String THEFT = " (theft)";
        /** (dark.law.Records) a police employee sees a resident's wanted level and warrant in the prompt. */
        private String wanted(rpg.ai.Npc n, String otherwise) {
            int s = city.records.starsShown(n);
            return s <= 0 ? otherwise : (city.records.hasWarrant(n.id) ? "Warrant " : "Wanted ") + s;
        }
        private String word(dark.klasp.Klasp.Action r) { return r.label().endsWith(THEFT) ? r.label().substring(0, r.label().length() - THEFT.length()) : r.label(); }
        /** A body: tap for the cash, hold for the rest. */
        private void lootRow(Ui2D ui, float x, float y, float w, float h) {
            String[] verbs = {"Tap", "Hold"}, acts = {"Cash", "Loot"}; float each = (w - 6) / 2, size = ts(13);
            for (int i = 0; i < 2; i++) {
                float left = x + i * (each + 6), k = Math.min(1, (each - 20) / (ui.width(ui.body, verbs[i], size) + 6 + ui.width(ui.menu, acts[i], size))) * size;
                ui.rect(left, y, each, h, 0xB0223040);
                if (i == 1) ui.rect(left, y, each * city.klasp.searchProgress(loot), h, 0xFF3F6E96);
                ui.text(ui.body, verbs[i], left + 7, y + (h - k * 1.2f) / 2, k, Cue.MUTED);
                ui.right(ui.menu, acts[i], left + each - 7, y + (h - k * 1.2f) / 2, k, Cue.TEXT);
            }
        }
        @Override public void draw(Ui2D ui, float x, float y) {
            if (hud.modal() || city.klasp.restricted()) { rows.clear(); title = ""; return; }
            if (active()) refresh();
            if (title.isEmpty()) return;
            y -= liftForPrompts();   // above the weapon block and the task panel, never over the rounds
            float big = ts(15), text = ts(14), small = ts(12), row = ts(27), cap = ts(22), pad = 14, head = ts(28);
            float keys = cap; for (var r : rows) keys = Math.max(keys, KeyGlyphs.width(g.ui.settings.values.label(keyOf(r.slot())), cap));
            float tx = pad + keys + 9, w = ui.width(ui.menu, title, big) + (sub.isEmpty() ? 0 : 18 + ui.width(ui.body, sub, small)) + pad + 12;
            for (var r : rows) w = Math.max(w, tx + ui.width(ui.menu, word(r), text) + (r.enabled() || r.reason() == null ? 0 : 30 + small + ui.width(ui.body, r.reason(), small)) + 12);
            // locked on, it holds one width while the actions come and go
            w = Math.min(width(), Math.max(ts(loot != null || city.klasp.targeting && city.klasp.locked != null || city.klasp.social.talkingTo() != null ? 250 : 150), w));
            // a why that won't fit beside its action goes under it
            float h = head + (rows.isEmpty() ? 0 : rows.size() * row + 8); var under = new boolean[rows.size()];
            for (int i = 0; i < rows.size(); i++) { var r = rows.get(i); under[i] = !r.enabled() && r.reason() != null && tx + ui.width(ui.menu, word(r), text) + 30 + small + ui.width(ui.body, r.reason(), small) * .8f + 12 > w; if (under[i]) h += ts(17); }
            x += width() - w; float up = top = y + height() - h;   // hangs off the right edge, grows upward
            Cue.slab(ui, x, up, w, h, accent); Cue.head(ui, x, up, w, head);
            float sw = sub.isEmpty() ? 0 : Cue.right(ui, ui.body, sub, x + w - 10, up + ts(8), small, w * .5f, sub.equals("Stranger") || accent == Cue.GREEN ? Cue.MUTED : accent) + 12;
            Cue.line(ui, ui.menu, title, x + pad, up + ts(5.5f), big, w - pad - 10 - sw, rows.isEmpty() ? Cue.MUTED : Cue.TEXT);
            float ry = up + head + 4;
            for (int i = 0; i < rows.size(); i++) {
                var r = rows.get(i); float cy = ry + (row - cap) / 2, ty = ry + (row - text * 1.2f) / 2;
                keyCap(ui, keyOf(r.slot()), x + pad, cy, cap, 1, r.enabled());
                if (loot != null && r.id().equals("open") && r.enabled()) { lootRow(ui, x + tx, cy, w - tx - 10, cap); ry += row; continue; }
                float lw = Cue.line(ui, ui.menu, word(r), x + tx, ty, text, w - tx - 12, r.enabled() ? Cue.TEXT : Cue.OFF);
                if (!r.enabled() && r.reason() != null) {
                    float room = under[i] ? w - tx - 16 - small : w - tx - lw - 28 - small, rw = Math.min(room, ui.width(ui.body, r.reason(), Cue.size(ui, ui.body, r.reason(), small, room)));
                    float wy = under[i] ? ry + row - ts(2) : ry + (row - small * 1.2f) / 2, wx = under[i] ? x + tx + small + 4 : x + w - 12 - rw;
                    Cue.no(ui, wx - small * .5f - 4, wy + small * .6f, small * .42f, Cue.AMBER);
                    Cue.line(ui, ui.body, r.reason(), wx, wy, small, room, Cue.AMBER);
                    if (under[i]) ry += ts(17);
                }
                ry += row;
            }
        }
    }

    /**
     * Pickup glyphs (gamefixes): a small mark beside every loose item in reach and in sight; the one F would take carries
     * the key and the item's name. Drawn in the world, at the item.
     */
    final class Glyphs extends Fragment {
        Glyphs() { super("city.glyphs"); fadeIn = 0.1f; fadeOut = 0.15f; }
        // hidden while a gun is up (gamefixes: glyphs crowded the sights) and under any modal view
        @Override protected boolean active() { return hud.scene == Hud.Scene.WORLD && g.player.alive && !city.klasp.targeting && !hud.modal() && (city.loadout.drawn() == null || g.player.cs.aim < 0.2f); }
        @Override public float width() { return 0; }
        @Override public float height() { return 0; }
        @Override public void draw(Ui2D ui, float x0, float y0) {
            var gfx = hud.gfx();
            var k = city.klasp;
            float[] s = new float[2];
            var was = ui.use(ui.prompt);
            try {
                for (var gi : k.glyphItems()) {
                    if (!gfx.project(gi.x, gi.y + 0.32f, gi.z, s)) continue;
                    float d = (float) Math.hypot(gi.x - g.player.x, gi.z - g.player.z);
                    float a = Math.clamp((5.5f - d) / 1.5f, 0, 1);
                    if (gi == k.direct && !k.directActions.isEmpty()) {
                        var act = k.directActions.get(0);
                        float cap = ts(20), size = ts(13), h = ts(28), cw = KeyGlyphs.width(g.ui.settings.values.label(rpg.Preferences.Action.INTERACT), cap), room = ts(200), z = Cue.size(ui, ui.menu, gi.label(), size, room);
                        String label = Cue.cut(ui, ui.menu, gi.label(), z, room);
                        float bw = 10 + cw + 8 + ui.width(ui.menu, label, z) + 12, bx = Math.max(8, Math.min(hud.w - bw - 8, s[0] - bw / 2)), by = s[1] - 16 - h;
                        ui.alpha *= a;
                        Cue.slab(ui, bx, by, bw, h, act.enabled() ? Cue.GREEN : Cue.MUTED);
                        keyCap(ui, rpg.Preferences.Action.INTERACT, bx + 10, by + (h - cap) / 2, cap, 1, act.enabled());
                        ui.text(ui.menu, label, bx + 18 + cw, by + (h - z * 1.2f) / 2, z, act.enabled() ? Cue.TEXT : Cue.OFF);
                        ui.alpha /= Math.max(.001f, a);
                        ui.line(s[0], by + h, s[0], s[1] - 6, 1.2f, Style.fade(0x90F2EEE4, a));
                        ui.disc(s[0], s[1], 4.5f, Style.fade(0xFFF2EEE4, a));
                    } else {
                        ui.ring(s[0], s[1], 6, 1.6f, Style.fade(0xC8F2EEE4, a * 0.85f));
                        ui.disc(s[0], s[1], 2.2f, Style.fade(0xE0F2EEE4, a * 0.85f));
                    }
                }
            } finally { ui.use(was); }
        }
    }

    /** A laser sight's dot: where the drawn gun's beam meets the first surface or body along the aim, a small red glow. */
    final class Laser extends Fragment {
        Laser() { super("city.laser"); }
        @Override protected boolean active() {
            var gun = city.loadout.drawn();
            return gun != null && "laser".equals(dark.item.Guns.mod(gun, "laser")) && g.player.alive && hud.scene == Hud.Scene.WORLD && hud.win == Hud.Win.NONE;
        }
        @Override public float width() { return 0; }
        @Override public float height() { return 0; }
        @Override public void draw(Ui2D ui, float x0, float y0) {
            var pc = g.controller;
            float l = (float) Math.sqrt(pc.fx * pc.fx + pc.fy * pc.fy + pc.fz * pc.fz);
            if (l < 1e-4f) return;
            float dx = pc.fx / l, dy = pc.fy / l, dz = pc.fz / l;
            var hit = g.vox.ray(pc.cx, pc.cy, pc.cz, dx, dy, dz, 60, false);
            if (!hit.hit) return;
            float[] s = new float[2];
            if (!hud.gfx().project(hit.x - dx * 0.03f, hit.y - dy * 0.03f, hit.z - dz * 0.03f, s)) return;
            float r = Math.max(2.5f, 7f - hit.dist * 0.12f);
            ui.disc(s[0], s[1], r * 2.2f, 0x40FF2020);
            ui.disc(s[0], s[1], r, 0xF0FF3030);
            ui.disc(s[0], s[1], r * 0.45f, 0xFFFFD0D0);
        }
    }

    /** The range: hits, the clock, the score. */
    final class Range extends Fragment {
        Range() { super("city.range"); }
        @Override protected boolean active() { return city.range.active && hud.scene == Hud.Scene.WORLD; }
        @Override public float width() { return ts(230); }
        @Override public float height() { return ts(62); }
        @Override public void draw(Ui2D ui, float x, float y) {
            var r = city.range;
            int left = (int) Math.ceil(r.timeLeft()), hue = left <= 10 ? Cue.RED : Cue.BLUE;
            float w = width(), head = ts(24);
            Cue.slab(ui, x, y, w, height(), hue); Cue.head(ui, x, y, w, head);
            ui.text(ui.menu, "Range", x + 14, y + ts(4.5f), ts(13), Cue.TEXT);
            ui.right(ui.body, r.score + " pts", x + w - 12, y + ts(4.5f), ts(13), Cue.MUTED);
            ui.text(ui.menu, r.hits + "/" + dark.combat.RangeTraining.HITS, x + 14, y + head + ts(6), ts(20), Cue.TEXT);
            ui.right(ui.menu, left / 60 + ":" + String.format("%02d", left % 60), x + w - 12, y + head + ts(6), ts(20), hue);
        }
    }
}
