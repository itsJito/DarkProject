package dark.ui;

import dark.City;
import dark.item.CityItems;
import dark.world.DevCity;
import rpg.Rpg;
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
        hud.addFragment(h.new Prompts(), "hud", Fragment.Placement.at(Fragment.Anchor.BOTTOM_RIGHT, 16, 84));
        hud.addFragment(h.new Glyphs(), "world", Fragment.Placement.at(Fragment.Anchor.SCREEN, 0, 0));
        hud.addFragment(h.new Queue(), "hud", Fragment.Placement.at(Fragment.Anchor.TOP, 0, 100));
        hud.addFragment(h.new Needs(), "vitals", Fragment.Placement.at(Fragment.Anchor.TOP_LEFT, 16, 80));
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
    public float liftOverWeapon() { return weaponShown() * (Weapon.ICON_H + 58 + 14); }
    /** How far the KLASP prompts rise: over the weapon, and the task panel's space when no task is showing is given back. */
    public float liftForPrompts() { return liftOverWeapon() - (task == null ? 0 : (1 - task.alpha) * 68); }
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
            if (label != null) ui.right(ui.body, label, lx, yy + 9, ts(14), Style.DIM);
            return yy + 36;
        }
        float shown;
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
            float target = critical() || g.time < activeUntil ? 1 : 0;
            shown += (target - shown) * Math.min(1, 0.15f);
            // under the wanted block while it shows (the stars and their identifier row)
            // Reserve the entire footprint from the first visible star through the last fade frame.
            if (stars != null && stars.alpha > 0) y += stars.height();
            float sx = x + width();
            // the clock and the day
            int m = (int) Math.floor(g.state.hourOfDay() * 60) % 1440;
            String clock = String.format("%02d:%02d", m / 60, m % 60), day = g.state.weekdayName().toUpperCase();
            float cw = ui.right(ui.money, clock, sx, y, ts(30), Style.TEXT);
            ui.right(ui.body, day, sx - cw - 12, y + 10, ts(16), Style.DIM);
            float a = ui.alpha * shown;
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
        }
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
        @Override public float height() { return ICON_H + 58; }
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
                if (gun.charges == 0) ui.right(ui.prompt, reserve > 0 ? "RELOAD" : "EMPTY", right, ry + 30, ts(16), 0xFFFF7A6A);
                else if (city.firearms.reloading()) ui.right(ui.prompt, "RELOADING", right, ry + 30, ts(16), Style.DIM);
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
            if (!g.player.alive) return "You're down";
            if (g.law.inCustody(g.player)) return "Restrained";
            if (g.player.reacting) return "Can't switch now";
            return null;
        }
        String owner(rpg.item.ItemStack s) {
            return city.loadout.owns(city.me, s) ? "Owned" : city.loadout.issued.containsKey(s.origin) ? "Issued (department)" : "Not yours";
        }
        @Override public void draw(Ui2D ui, float cx, float cy, float r, int hovered, float grow) {
            var slots = wheelItems();
            var drawn = g.player.eq.get(rpg.item.ItemDef.Slot.MAIN);
            String block = blocked();
            float inner = 46;
            ui.disc(cx, cy, r + 6, 0xE0101215);
            for (int i = 0; i < slices(); i++) {
                double arc = 2 * Math.PI / slices(), a0 = -Math.PI / 2 + (i - 0.5) * arc, a1 = a0 + arc;
                var s = slots.get(i);
                boolean lit = i == hovered, here = i == FISTS ? drawn == null : s != null && s == drawn;
                ui.sector(cx, cy, inner, r, a0 + 0.02, a1 - 0.02, lit ? 0xF8343A42 : 0xF41A1D21);
                ui.sector(cx, cy, r - 3, r, a0 + 0.02, a1 - 0.02, lit ? 0xFF7DB9E8 : here ? 0xFF6FBF73 : 0xFF3A3F46);
                double am = (a0 + a1) / 2;
                float ix = cx + (float) Math.cos(am) * (inner + r) / 2, iy = cy + (float) Math.sin(am) * (inner + r) / 2;
                ui.flatCentered(KIND[i], ix, iy - 30, ts(10), Style.DIM);
                if (i == FISTS) { ui.imgFit("weapon_unarmed", ix - 21, iy - 16, 42, 36, Style.TEXT); continue; }
                if (s == null) { ui.flatCentered("Empty", ix, iy - 8, ts(12), Style.FAINT); continue; }
                float sz = lit ? 38 : 32;
                String icon = i >= MELEE ? CityItems.meleeIcon(s.def) : CityItems.icon(s.def);
                ui.imgFit(icon, ix - 29, iy - sz / 2 - 2, 58, sz, block == null ? Style.TEXT : Style.FAINT);
                if (i >= MELEE) { ui.flatCentered("x" + s.amount, ix, iy + 19, ts(11), Style.TEXT); continue; }
                var st = CityItems.GUNS.get(s.def.id);
                int reserve = st.ammo() == null ? 0 : g.player.count(st.ammo());
                ui.flatCentered(s.charges + " / " + reserve, ix, iy + 20, ts(11), s.charges == 0 ? 0xFFFF7A6A : 0xFFE8E0C8);
                if (here) ui.flatCentered("In hand", ix, iy + 34, ts(9), 0xFF6FBF73);
            }
            // the hub: the slot under the pointer in words, or what letting go now would do
            ui.disc(cx, cy, inner - 4, 0xF0101215);
            ui.ring(cx, cy, inner - 4, 2, 0xFF3A3F46);
            var pick = hovered >= 0 ? slots.get(hovered) : null;
            ui.flatCentered(hovered < 0 ? "Cancel" : pick == null ? "Fists" : "Draw", cx, cy - 7, ts(12), pick != null ? Style.TEXT : Style.DIM);
            String key = g.ui.settings.values.label(rpg.Preferences.Action.WEAPON_WHEEL);
            float by = cy + r + 14;
            if (pick != null) {
                ui.centered(pick.def.name + (hovered < MELEE ? "  -  " + owner(pick) : "  /  Scroll to cycle"), cx, by, ts(13), Style.TEXT);
                by += 18;
            }
            String drop = g.ui.settings.values.label(rpg.Preferences.Action.DROP);
            String hint = block != null ? block : hovered < 0 ? "Release to cancel"
                    : pick == null ? "Release " + key + " for bare hands"
                    : "Release " + key + " to equip" + (hovered < MELEE ? "    " + drop + " to drop" : "");
            ui.centered(hint, cx, by, ts(12), block != null ? 0xFFFF7A6A : Style.DIM);
            // what else is carried: a short read-only list beside the wheel (the full pack is the inventory)
            java.util.Map<String, Integer> pack = new java.util.LinkedHashMap<>();
            for (var grid : g.player.grids()) for (var it : grid.stacks()) if (!CityItems.firearm(it.def)) pack.merge(it.def.name, it.amount, Integer::sum);
            float px = cx + r + 30, py = cy - r + 10, pw = 190;
            int rows = Math.min(8, pack.size());
            ui.rect(px, py, pw, 30 + Math.max(1, rows) * 18, 0xD01A1D21);
            ui.text("Carried", px + 10, py + 6, ts(12), Style.ACCENT);
            int n = 0;
            for (var e : pack.entrySet()) {
                if (n == rows) break;
                String line = e.getKey() + (e.getValue() > 1 ? "  x" + e.getValue() : "");
                if (line.length() > 26) line = line.substring(0, 25) + "...";
                ui.text(line, px + 10, py + 28 + n * 18, ts(11), Style.TEXT);
                n++;
            }
            if (pack.isEmpty()) ui.text("Nothing else", px + 10, py + 28, ts(11), Style.FAINT);
            else if (pack.size() > rows) ui.text("+" + (pack.size() - rows) + " more (inventory)", px + 10, py + 28 + (rows - 1) * 18 + 18, ts(10), Style.DIM);
        }
        @Override public void drop(int slice) {
            if (slice < 0 || slice >= MELEE) return;
            var s = city.loadout.slots().get(slice);
            if (s == null) return;
            String why = city.loadout.dropFromWheel(s);
            if (why != null) city.notices.critical(why); else hud.sound("UI_select", 0.3f);
        }
        @Override public void pick(int slice) {
            if (slice < 0 || slice >= slices()) return;
            var s = wheelItems().get(slice);
            String block = blocked();
            if (block != null) { city.notices.critical(block + ": you can't switch weapons."); return; }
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
                    if (result.rejected()) city.notices.critical(result.reason());
                }
                return;
            }
            if (s == city.loadout.drawn()) return;
            String why = city.loadout.draw(s);
            if (why != null) city.notices.critical(why);
            else hud.sound("UI_select", 0.4f);
        }
    }

    final class Task extends Fragment {
        Task() { super("city.task"); }
        @Override protected boolean active() { return g.player.alive && city.tasks.active != null; }
        @Override public float width() { return 300; }
        @Override public float height() { return 56; }
        @Override public void draw(Ui2D ui, float x, float y) {
            var a = city.tasks.active;
            if (a == null) return;   // fading out after the task ended
            y -= liftOverWeapon();   // above the weapon block
            ui.rect(x, y, width(), height(), 0xD01A1D21);
            ui.rect(x, y, width(), 3, 0xFF7DB9E8);
            ui.text(a.def.title() + "  (" + Math.min(a.step + 1, a.def.steps().size()) + "/" + a.def.steps().size() + ")", x + 10, y + 7, ts(13), Style.ACCENT);
            String label = city.tasks.label() == null ? "" : city.tasks.label();
            float[] wp = city.tasks.waypoint();
            if (wp != null) label += String.format("  -  %.0f m", Math.hypot(wp[0] - g.player.x, wp[2] - g.player.z));
            if (label.length() > 46) label = label.substring(0, 46) + "...";
            ui.text(label, x + 10, y + 29, ts(11), Style.TEXT);
            var s = a.current();
            if (s != null && s.seconds() > 0) ui.rect(x + 10, y + 47, (width() - 20) * Math.min(1, a.timer / s.seconds()), 3, 0xFF6FBF73);
        }
    }

    /** The notification queue, top centre: up to three, newest last, each wrapped to at most two lines (never cut off). */
    final class Queue extends Fragment {
        Queue() { super("city.queue"); }
        static final float MAX_W = 600;
        @Override protected boolean active() { return !city.notices.queue.isEmpty(); }
        @Override public float width() { return MAX_W; }
        @Override public float height() { return 120; }
        @Override public void draw(Ui2D ui, float x, float y) {
            int i = 0; float ty = y, size = ts(13);
            for (var n : city.notices.queue) {
                if (i++ >= 3) break;
                java.util.List<String> lines = lines(ui, n.text(), MAX_W - 48, size);
                float tw = 0; for (String l : lines) tw = Math.max(tw, ui.width(l, size));
                float bw = tw + 40, bh = 10 + lines.size() * size * 1.3f, tx = x + (MAX_W - bw) / 2;
                ui.rect(tx, ty, bw, bh, 0xD81A1D21);
                int col = n.kind() == Notices.Kind.CRITICAL ? 0xFFFF7A5A : n.kind() == Notices.Kind.MONEY ? 0xFF8FD890 : 0xFF7DB9E8;
                ui.rect(tx, ty, 3, bh, col);
                // the kind's mark: a bar for money, a triangle for critical, a dot for information
                float my = ty + 5 + size * 0.65f;
                if (n.kind() == Notices.Kind.CRITICAL) { ui.tri(tx + 11, my + 6, tx + 17, my - 6, tx + 23, my + 6, col); }
                else if (n.kind() == Notices.Kind.MONEY) ui.rect(tx + 12, my - 6, 9, 12, col);
                else ui.disc(tx + 17, my, 4, col);
                for (int k = 0; k < lines.size(); k++) ui.text(lines.get(k), tx + 30, ty + 5 + k * size * 1.3f, size, Style.TEXT);
                ty += bh + 5;
            }
        }
        java.util.List<String> lines(Ui2D ui, String s, float maxW, float size) {
            java.util.List<String> out = new java.util.ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String w : s.split(" ")) {
                String t = line.length() == 0 ? w : line + " " + w;
                if (ui.width(t, size) > maxW && line.length() > 0) { out.add(line.toString()); line = new StringBuilder(w); }
                else line = new StringBuilder(t);
            }
            out.add(line.toString());
            if (out.size() > 2) { String rest = String.join(" ", out.subList(1, out.size())); out = new java.util.ArrayList<>(java.util.List.of(out.get(0), rest)); }
            return out;
        }
    }

    /** Needs, upper left under the vitals, only once critical: a small chip per need, a word and a dot. */
    final class Needs extends Fragment {
        Needs() { super("city.needs"); }
        @Override protected boolean active() { var n = city.needs; return g.player.alive && (n.hunger >= n.critical || n.rest >= n.critical || n.fatigue >= n.critical); }
        @Override public float width() { return 300; }
        @Override public float height() { return 24; }
        @Override public void draw(Ui2D ui, float x, float y) {
            var n = city.needs;
            String[] words = {"Hungry", "Tired", "Worn out"};
            float[] v = {n.hunger, n.rest, n.fatigue};
            float xx = x;
            for (int i = 0; i < 3; i++) {
                if (v[i] < n.critical) continue;
                float w = ui.width(words[i], ts(12)) + 26;
                ui.rect(xx, y, w, 22, 0xC01A1D21);
                ui.disc(xx + 10, y + 11, 4, 0xFFFF9A5A);
                ui.text(words[i], xx + 18, y + 3, ts(12), 0xFFFFC08A);
                xx += w + 6;
            }
        }
    }

    /** In custody: where, the time left, and one short line on what the routine allows right now. */
    final class Custody extends Fragment {
        Custody() { super("city.custody"); }
        @Override protected boolean active() { return city.law.state == dark.law.CityLaw.State.INCARCERATED; }
        @Override public float width() { return 380; }
        @Override public float height() { return 52; }
        @Override public void draw(Ui2D ui, float x, float y) {
            int s = (int) Math.ceil(city.law.sentenceLeft);
            boolean prison = city.law.facility.equals("prison");
            String title = (prison ? "STATE PRISON" : "COUNTY JAIL"), time = String.format("%d:%02d", s / 60, s % 60);
            String hint = city.law.block.lightsOut() ? "Lights out - cells locked" : "Cells open - mess, yard, bunk";
            float tw = ui.width(ui.money, title + "   " + time, ts(18)), hw = ui.width(hint, ts(13));
            float w = Math.max(tw, hw) + 32, bx = x + (width() - w) / 2;
            ui.rect(bx, y, w, height(), 0xF0141619);   // near-opaque: it sits over lit ceilings
            ui.rect(bx, y, w, 3, 0xFFE0B040);
            float cx = x + width() / 2;
            ui.centered(ui.money, title + "   " + time, cx, y + 7, ts(18), Style.TEXT);
            ui.flatCentered(hint, cx, y + 31, ts(13), 0xFFC8CCD0);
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
            ui.shadow(ui.location, t, x, y, ts(28), Style.TEXT);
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
            ui.roundRect(x, y, width(), height(), 10, Style.fade(0xC80C0E11, alpha));
            for (int k = 0; k < dark.Hotbar.SLOTS; k++) {
                float sx = x + 8 + k * (S + GAP), sy = y + 8;
                var s = bar.get(k);
                float flash = (float) Math.max(0, 1 - (g.time - bar.usedAt[k]) / 0.35);
                boolean hov = inv && live && ui.hover(sx, sy, S, S);
                ui.roundRect(sx, sy, S, S, 6, Style.fade(hov ? 0xF0262B32 : 0xE0181B20, alpha));
                if (flash > 0) ui.roundRect(sx, sy, S, S, 6, Style.fade(0xFFFFFFFF, alpha * 0.35f * flash));
                ui.border(sx, sy, S, S, 1, Style.fade(s != null ? 0xFF3E4650 : 0xFF2A2F36, alpha));
                if (s != null) {
                    hud.itemIcon(ui, s, sx + 6, sy + 6, S - 12, S - 12, alpha);
                    if (s.amount > 1) { String n = String.valueOf(s.amount); ui.shadow(n, sx + S - 5 - ui.width(n, ts(11)), sy + S - 17, ts(11), Style.fade(Style.TEXT, alpha)); }
                }
                ui.text(String.valueOf(k + 1), sx + 5, sy + 3, ts(10), Style.fade(s != null ? 0xFFE8E0C8 : 0xFF6A717A, alpha));
                if (hov) {
                    hud.tooltip(s != null ? s.def.name + "\nKey " + (k + 1) + "; right-click to clear" : "Empty: right-click an item in your pack and choose Assign to hotbar");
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
    /** Fistfight: stamina and balance, plus escape progress when held. */
    final class FightBars extends Fragment {
        FightBars() { super("city.fight"); fadeIn = 0.1f; fadeOut = 0.5f; }
        @Override protected boolean active() { return g.player.alive && city.klasp.qte.current == null && city.melee.inFight(g.player); }
        @Override public float width() { return 220; }
        @Override public float height() { return 40; }
        @Override public void draw(Ui2D ui, float x, float y) {
            var p = g.player;
            float st = Math.max(0, Math.min(1, p.stamina / Math.max(1, p.maxStamina())));
            float bal = city.melee.balance(p) / dark.melee.Rules.BALANCE_MAX;
            var grip = city.melee.grapple.of(p);
            var font = ui.use(ui.prompt);
            try {
                bar(ui, x, y, "Stamina", st, st < 0.2f ? 0xFFE0573C : 0xFF6FBF73);
                bar(ui, x, y + 14, "Balance", bal, bal < 0.3f ? 0xFFE0A23C : 0xFF7DB9E8);
                if (grip != null && grip.held == p) bar(ui, x, y + 28, "Escape", Math.min(1, grip.loose), 0xFFE0573C);
            } finally { ui.use(font); }
        }
        private void bar(Ui2D ui, float x, float y, String label, float v, int color) {
            ui.text(label, x, y - 1, ts(10), Style.fade(Style.DIM, alpha));
            float bx = x + 58, bw = width() - 58;
            ui.roundRect(bx, y + 2, bw, 7, 3, Style.fade(0xC02A2F36, alpha));
            ui.roundRect(bx, y + 2, Math.max(3, bw * v), 7, 3, Style.fade(color, alpha));
        }
    }

    final class QtePrompt extends Fragment {
        QtePrompt() { super("city.qte"); fadeIn = 0.06f; fadeOut = 0.2f; }
        @Override protected boolean active() { return g.player.alive && city.klasp.qte.current != null; }
        @Override public float width() { return 360; }
        @Override public float height() { return 70; }
        @Override public void draw(Ui2D ui, float x, float y) {
            var e = city.klasp.qte.current;
            if (e == null) return;
            var font = ui.use(ui.prompt);
            try {
                float w = width(), h = height();
                ui.roundRect(x, y, w, h, 8, Style.fade(Style.CARD, alpha));
                ui.rect(x + 8, y + 10, 3, h - 20, Style.fade(0xFFE0573C, alpha));
                // the key: bigger for a moment after each press
                double since = 9; for (double t : e.recent) since = Math.min(since, g.time - t);
                float pop = since < 0.12 ? 1.18f - (float) since * 1.5f : 1;
                float ks = 40 * pop;
                keyCap(ui, keyOf(dark.klasp.Klasp.Slot.POSITIVE), x + 22 + (40 - ks) / 2, y + (h - ks) / 2, ks, alpha, true);
                float tx = x + 76;
                ui.text(e.prompt, tx, y + 10, ts(14), Style.fade(Style.TEXT, alpha));
                ui.text(e.done ? (e.succeeded ? "Broke free" : "Subdued") : "Mash to struggle", tx + ui.width(e.prompt, ts(14)) + 10, y + 12, ts(11), Style.fade(Style.DIM, alpha));
                float bw = w - (tx - x) - 16, by = y + 38;
                ui.roundRect(tx, by, bw, 12, 4, Style.fade(0xFF2A2F36, alpha));
                ui.roundRect(tx, by, Math.max(4, bw * e.progress()), 12, 4, Style.fade(e.done && !e.succeeded ? 0xFF8A9099 : 0xFFE0573C, alpha));
                float left = (float) Math.max(0, Math.min(1, (e.closes - g.time) / (e.closes - e.opened)));
                ui.rect(tx, by + 16, bw * left, 3, Style.fade(Style.ACCENT, alpha));
            } finally { ui.use(font); }
        }
    }

    /** Standing at a wall and being attached to it otherwise look alike. */
    final class CoverStatus extends Fragment {
        CoverStatus() { super("city.cover"); fadeIn = 0.09f; fadeOut = 0.1f; }
        @Override protected boolean active() {
            return g.player.alive && !hud.modal() && (city.cover.active() || city.cover.approach != null);
        }
        @Override public float width() { return 320; }
        @Override public float height() { return 36; }
        @Override public void draw(Ui2D ui, float x, float y) {
            if (!active()) return;
            var spot = city.cover.spot;
            String label = spot == null ? "Moving to cover" : spot.low() ? "Low cover" : "In cover";
            String exit = spot == null ? "Cancel" : "Leave";
            String key = hud.settings.values.label(rpg.Preferences.Action.COVER);
            var font = ui.use(ui.prompt);
            try {
                float size = ts(13);
                float stateWidth = ui.width(label, size);
                float keyWidth = Math.max(24, ui.width(key, ts(11)) + 14);
                float w = 52 + stateWidth + keyWidth + ui.width(exit, size);
                x += (width() - w) * 0.5f;
                ui.roundRect(x, y, w, height(), 6, Style.fade(Style.CARD, alpha));
                ui.rect(x + 6, y + 8, 3, 20, Style.fade(Style.ACCENT, alpha));
                float baseline = y + (height() - size) * 0.5f;
                ui.text(label, x + 16, baseline, size, Style.fade(Style.TEXT, alpha));
                float kx = x + 30 + stateWidth;
                ui.roundRect(kx, y + 6, keyWidth, 24, 4, Style.fade(0xFFE7ECEF, alpha));
                ui.centered(key, kx + keyWidth / 2, y + (36 - ts(11)) / 2, ts(11), Style.fade(0xFF172331, alpha));
                ui.text(exit, kx + keyWidth + 8, baseline, size, Style.fade(Style.DIM, alpha));
            } finally { ui.use(font); }
        }
    }

    /**
     * KLASP's prompt panel, lower right above the task: the target's name or what can be seen of them, and
     * its actions by key. A direct candidate shows a compact prompt; a locked resident the larger group (positive,
     * negative, special); an action that cannot be taken stays listed, dimmed, with its reason.
     */
    final class Prompts extends Fragment {
        Prompts() { super("city.klasp"); fadeIn = 0.1f; fadeOut = 0.18f; }
        String title = ""; String sub = ""; int accent = 0xFF7DB9E8;
        final java.util.List<dark.klasp.Klasp.Action> rows = new java.util.ArrayList<>();
        @Override protected boolean active() {
            var k = city.klasp;
            return hud.scene == Hud.Scene.WORLD && g.player.alive && !hud.modal() && (k.targeting || !k.directActions.isEmpty() || !k.armedActions.isEmpty() || !k.eventActions.isEmpty());
        }
        @Override public float width() { return 300; }
        @Override public float height() { return 40 + 30 * 3; }
        /** What to show now (kept as it was while fading out). */
        void refresh() {
            var k = city.klasp;
            rows.clear();
            if(g.player.smoking!=null) {
                var s=g.player.smoking;
                title=s.pack.name;
                sub=(s.age<s.DRAW?"Opening pack":s.age<s.LIGHT?"Lighting":s.pulling?"Smoking":"Ready")
                        +"  /  "+s.left+" left  /  "+Math.round(100*s.inhaled/s.BURN)+"%";
                accent=0xff000000 | s.pack.color;
                rows.addAll(k.directActions);
            }
            else if (!k.armedActions.isEmpty() && k.aimedAt != null) { title = k.nameOf(k.aimedAt); sub = wanted(k.aimedAt, "At gunpoint"); accent = 0xFFE0573C; rows.addAll(k.armedActions); }
            else if (!k.eventActions.isEmpty() && k.confronted != null && (!k.targeting || k.locked == null || k.locked == k.confronted)) {
                title = k.nameOf(k.confronted); sub = city.events.subtitle(k.confronted); accent = 0xFFE0573C; rows.addAll(k.eventActions);
            }
            else if (k.targeting) {
                if (k.locked == null) { title = "Looking for someone"; sub = "Face a person to target them"; accent = 0xFF8A9099; }
                else {
                    title = k.nameOf(k.locked);
                    var kind = city.relations.kind(k.locked.id);
                    sub = k.social.heated(k.locked) ? "Annoyed with you" : kind == dark.social.Relations.Kind.STRANGER ? (k.locked.knowsPlayer ? "Acquaintance" : "Stranger") : kind.name().charAt(0) + kind.name().substring(1).toLowerCase().replace('_', ' ');
                    accent = k.social.heated(k.locked) ? 0xFFE0A23C : 0xFF7DB9E8;
                    sub = wanted(k.locked, sub);
                    rows.addAll(k.socialActions);
                    // the opener the attack button will throw, shown before it's pressed
                    String op = k.openerPreview();
                    rows.add(new dark.klasp.Klasp.Action(dark.klasp.Klasp.Slot.ATTACK, "opener", op == null ? "Attack" : op, op != null,
                            op == null ? city.melee.openerWhy(g.player, k.locked) : null));
                }
            } else if (!k.directActions.isEmpty() && k.direct != null) { title = k.nameOf(k.direct); sub = ""; accent = 0xFF6FBF73; rows.addAll(k.directActions); }
        }
        /** (dark.law.Records) a police employee sees a resident's wanted level and warrant in the prompt. */
        private String wanted(rpg.ai.Npc n, String otherwise) {
            int s = city.records.starsShown(n);
            if (s <= 0) return otherwise;
            return "Wanted: " + s + (s == 1 ? " star" : " stars") + (city.records.hasWarrant(n.id) ? ", warrant" : "");
        }
        private String fitPrompt(Ui2D ui, String text, float size, float available) {
            if (ui.width(text, size) <= available) return text;
            int end = text.length();
            while (end > 0 && ui.width(text.substring(0, end) + "...", size) > available)
                end = text.offsetByCodePoints(end, -1);
            return text.substring(0, end) + "...";
        }
        @Override public void draw(Ui2D ui, float x, float y) {
            if (hud.modal() || city.klasp.restricted()) {
                rows.clear();
                title = "";
                return;
            }
            if (active()) refresh();
            if (title.isEmpty()) return;
            y -= liftForPrompts();   // above the weapon block and the task panel, never over the rounds
            float a = alpha, rowH = 30, head = sub.isEmpty() ? 30 : 42;
            var face = ui.use(ui.prompt);
            float w = Math.max(ui.width(title, ts(14)), ui.width(sub, ts(10))) + 34;
            for (var r : rows) w = Math.max(w, 48 + ui.width(r.label(), ts(13)) + (r.enabled() || r.reason() == null ? 0 : 30 + ui.width(r.reason(), ts(10))));
            ui.use(face);
            // A locked conversation keeps the same width across cooldown and service changes.
            w = city.klasp.targeting ? width() : Math.min(width(), Math.max(170, w));
            x += width() - w;   // right-aligned with the task panel
            float h = head + rows.size() * rowH + (rows.isEmpty() ? 0 : 8);
            float detail = ts(10) + 5;
            for (var r : rows) if (!r.enabled() && r.reason() != null) h += detail;
            float top = y + height() - h;   // grows upward from the task panel
            var was = ui.use(ui.prompt);
            try {
                ui.roundRect(x, top, w, h, 8, Style.fade(0xE0101318, a));
                ui.roundRect(x, top, 4, h, 2, Style.fade(accent, a));
                String name = fitPrompt(ui, title, ts(14), w - 30);
                ui.text(name, x + 16, top + 8, ts(14), Style.fade(0xFFF2EEE4, a));
                if (!sub.isEmpty()) ui.text(fitPrompt(ui, sub, ts(10), w - 30), x + 16, top + 25, ts(10), Style.fade(0xFF9AA1AA, a));
                float ry = top + head;
                for (var r : rows) {
                    float kw = keyCap(ui, keyOf(r.slot()), x + 14, ry + 1, 24, a, r.enabled());
                    String label = fitPrompt(ui, r.label(), ts(13), w - kw - 34);
                    ui.text(label, x + 22 + kw, ry + 5, ts(13), Style.fade(r.enabled() ? 0xFFE8E2D4 : 0xFF6E747C, a));
                    if (!r.enabled() && r.reason() != null) {
                        // unavailable: a struck-through circle before what it needs (a tool's own mark when it is a tool)
                        float ix = x + 22 + kw + 6, iy = ry + 24 + ts(10) * 0.55f, ir = ts(10) * 0.45f;
                        ui.ring(ix, iy, ir, 1.6f, Style.fade(0xFFEFA88F, a));
                        ui.line(ix - ir * 0.7f, iy + ir * 0.7f, ix + ir * 0.7f, iy - ir * 0.7f, 1.6f, Style.fade(0xFFEFA88F, a));
                        String why = fitPrompt(ui, r.reason(), ts(10), w - kw - 34 - ir * 2 - 6);
                        ui.text(why, ix + ir + 6, ry + 24, ts(10), Style.fade(0xFFEFA88F, a));
                        ry += detail;
                    }
                    ry += rowH;
                }
            } finally { ui.use(was); }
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
                    float a = alpha * Math.min(1, (5.5f - d) / 1.5f);
                    if (gi == k.direct && !k.directActions.isEmpty()) {
                        var act = k.directActions.get(0);
                        String label = gi.label();
                        if (label.length() > 24) label = label.substring(0, 23) + "...";
                        float tw = ui.width(label, ts(11)), capW = KeyGlyphs.width(g.ui.settings.values.label(rpg.Preferences.Action.INTERACT), 20);
                        float bw = capW + tw + 16, bx = s[0] - bw / 2, by = s[1] - 40;
                        ui.roundRect(bx, by, bw, 26, 6, Style.fade(0xD8101318, a));
                        keyCap(ui, rpg.Preferences.Action.INTERACT, bx + 3, by + 3, 20, a, act.enabled());
                        ui.text(label, bx + capW + 9, by + 6, ts(11), Style.fade(act.enabled() ? 0xFFF2EEE4 : 0xFF8A9099, a));
                        ui.line(s[0], by + 26, s[0], s[1] - 6, 1.2f, Style.fade(0x90F2EEE4, a));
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

    /** Range training's clock and count, centred at the top while a session runs. */
    final class Range extends Fragment {
        Range() { super("city.range"); }
        @Override protected boolean active() { return city.range.active && hud.scene == Hud.Scene.WORLD; }
        @Override public float width() { return 360; }
        @Override public float height() { return 70; }
        @Override public void draw(Ui2D ui, float x, float y) {
            var r = city.range;
            int left = (int) Math.ceil(r.timeLeft());
            ui.shadow(ui.body, "RANGE TRAINING", x + width() / 2 - ui.width(ui.body, "RANGE TRAINING", ts(13)) / 2, y, ts(13), Style.DIM);
            String line = r.hits + " / " + dark.combat.RangeTraining.HITS + "     " + left / 60 + ":" + String.format("%02d", left % 60);
            ui.shadow(ui.money, line, x + width() / 2 - ui.width(ui.money, line, ts(30)) / 2, y + 20, ts(30), left <= 10 ? Style.BAD : Style.TEXT);
            ui.shadow(ui.body, "Score " + r.score, x + width() / 2 - ui.width(ui.body, "Score " + r.score, ts(13)) / 2, y + 56, ts(13), Style.FAINT);
        }
    }
}
