package dark.ui;

import dark.item.CityItems;
import dark.item.Guns;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.render.GunModels;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * The gun counter: Bundles, Sidearms, Longarms, Ammo and Equipment, in that order, then Modify for a gun you own and the
 * Range out back. Every gun shows as a card - its name, whose it'd be, the gun itself, the quote and what's in stock, and
 * four bars out of ten (Damage, Accuracy, Handling, Range) - and the card flips to the technical side: magazine, what's
 * loaded and what you hold for it, fire style, brand and calibre. Modify splits into Attachments (the gun's own slots
 * only, a ghost of the part on the gun and the card's predicted bars before you buy, anything it needs bundled in) and
 * Cosmetics. Looking is free; nothing changes until a purchase or a fit is confirmed.
 */
public final class GunstoreScreen extends ShopFrame {
    static final String[] TABS = {"Bundles", "Sidearms", "Longarms", "Ammo & Equipment", "Modify", "Range"};
    static final int T_BUNDLES = 0, T_SIDE = 1, T_LONG = 2, T_AMMO = 3, T_MODIFY = 4, T_RANGE = 5;
    static final int BLUE = 0xFF4FA3FF;
    /** The owned gun being modified, and which half of Modify is open. */
    public ItemStack gun;
    public boolean cosmetics;
    /** Whether the card shows its technical side. */
    public boolean flipped;
    public GunstoreScreen(Rpg g) { super(g, "Gunstore"); }

    @Override protected String[] tabs() { return TABS; }
    @Override protected int accent() { return 0xFFE8A43C; }
    @Override public boolean closed() {
        var p = dark.world.DevCity.placeOrNull("gunstore");
        return p != null && !p.inside(g.player.x, g.player.z) && Math.hypot(g.player.x - p.cx(), g.player.z - p.cz()) > 14;
    }
    @Override public boolean escape() { if (tab == T_MODIFY && gun != null) { gun = null; flipped = false; message = ""; selected = null; return true; } return false; }
    @Override public void selectTab(int next) { super.selectTab(next); flipped = false; }

    dark.econ.Stores.Store store() { return city.stores.get("gunstore"); }

    // ------------------------------------------------------------------ bundles: a gun, its parts and its ammo as one offer
    public record Bundle(String id, String name, String blurb, String gun, List<String> parts, Map<String, Integer> extras) {}
    public static final List<Bundle> BUNDLES = List.of(
            new Bundle("home_defence", "Home Defence", "A pump gun set up for close quarters: a saddle of spare shells, a light, three boxes of shells.",
                    "pump_shotgun", List.of("shell_saddle", "flashlight"), Map.of("shotgun_shells", 3)),
            new Bundle("concealed_carry", "Concealed Carry", "A small pistol with a laser and a rubber grip, and two boxes of rounds.",
                    "compact_pistol", List.of("laser", "rubber_grip"), Map.of("pistol_ammo", 2)),
            new Bundle("patrol_carbine", "Patrol Carbine", "A carbine on a railed handguard with a light and a red-dot, and three boxes of rounds.",
                    "carbine_rifle", List.of("tac_handguard", "flashlight", "reddot"), Map.of("rifle_ammo", 3)),
            new Bundle("hunter", "Hunter's Rifle", "A bolt rifle with a match bolt and a padded stock, and two boxes of rounds.",
                    "rifle", List.of("match_bolt", "padded_stock"), Map.of("sniper_rifle_ammo", 2)));
    /** The bundle's quote: the gun, each part and each extra, at today's prices (before tax). Null when something's missing. */
    Long bundleQuote(Bundle b) {
        var s = store();
        long t = 0;
        var gl = s.line(b.gun()); if (gl == null || gl.qty <= 0) return null; t += gl.price;
        for (String p : b.parts()) { var l = s.line("att_" + p); if (l == null || l.qty <= 0) return null; t += l.price + 40; }
        for (var e : b.extras().entrySet()) { var l = s.line(e.getKey()); if (l == null || l.qty < e.getValue()) return null; t += l.price * e.getValue(); }
        return t;
    }
    /** Buys a bundle as one purchase: all of it, paid once, or none of it. */
    String buyBundle(Bundle b) {
        var s = store();
        Long subtotal = bundleQuote(b);
        if (subtotal == null) return "Part of this bundle is out of stock.";
        if (!city.staffed(s)) return "Nobody is at the counter.";
        ItemDef gd = rpg.item.Items.find(b.gun());
        String room = city.loadout.room(gd);
        if (room != null) return room;
        var out = city.money.retail(city.me, s.account, subtotal, b.name() + " bundle", city.ledger.newEvent());
        if (!out.ok()) return out.message();
        if (out.account().equals(dark.econ.Money.pocket(city.me))) s.depositCash(subtotal);
        city.stores.take(s, b.gun(), 1);
        ItemStack gun = city.loadout.bought(gd);
        for (String p : b.parts()) { city.stores.take(s, "att_" + p, 1); Guns.setMod(gun, Guns.PARTS.get(p).slot(), p); }
        for (var e : b.extras().entrySet()) { city.stores.take(s, e.getKey(), e.getValue()); ItemDef x = rpg.item.Items.find(e.getKey()); g.give(g.player, x, e.getValue() * x.box); }
        g.state.commit("Purchase", city.me, gun.origin, dark.world.DevCity.CITY, 0, b.name() + " bundle at " + s.name + " $" + subtotal);
        return null;
    }

    // ------------------------------------------------------------------ the rows
    @Override protected List<Row> rows() {
        List<Row> l = new ArrayList<>();
        var s = store();
        switch (tab) {
            case T_BUNDLES -> {
                l.add(Row.header("Ready-made kits"));
                for (Bundle b : BUNDLES) { Long q = bundleQuote(b); l.add(new Row("bundle:" + b.id(), b.name(), q == null ? "Sold out" : "$" + String.format("%,d", q), false, q != null, q == null ? Style.BAD : Style.DIM, Guns.model(b.gun()).icon())); }
            }
            case T_SIDE, T_LONG -> {
                CityItems.Gun want = tab == T_SIDE ? CityItems.Gun.HANDGUN : CityItems.Gun.LONG_GUN;
                for (Guns.GunClass c : Guns.GunClass.values()) {
                    if (c.carry != want) continue;
                    l.add(Row.header(c.label));
                    for (Guns.Model m : Guns.MODELS.values()) if (m.cls() == c) {
                        var line = s.line(m.id());
                        int qty = line == null ? 0 : line.qty;
                        String right = owned(m) != null ? "Owned" : qty > 0 ? "$" + String.format("%,d", city.stores.quote(s, city.me, line, 1)) : "Sold out";
                        l.add(new Row(m.id(), m.name(), right, false, true, owned(m) != null ? BLUE : qty > 0 ? Style.DIM : Style.BAD, m.icon()));
                    }
                }
            }
            case T_AMMO -> {
                l.add(Row.header("Ammunition"));
                for (String sku : dark.item.CityItems.AMMO) line(l, s, sku);
                l.add(Row.header("Parts (fitted under Modify)"));
                for (Guns.Part p : Guns.PARTS.values()) line(l, s, "att_" + p.id());
                l.add(Row.header("Melee and explosives"));
                for (String sku : new String[]{"knife", "bat", "pool_cue", "axe", "grenade", "sticky_bomb"}) line(l, s, sku);
                l.add(Row.header("Equipment"));
                line(l, s, "stash_bag"); line(l, s, "basic_backpack");
            }
            case T_RANGE -> {
                l.add(Row.header("The range behind the shop"));
                l.add(new Row("range", "Range training", "$" + dark.combat.RangeTraining.PRICE, false, true, Style.DIM, "weapon_pistol"));
            }
            default -> {
                if (gun == null) {
                    l.add(Row.header("Your guns (carried and in your locker)"));
                    List<ItemStack> mine = city.gunsmith.accessible();
                    for (int i = 0; i < mine.size(); i++) { ItemStack st = mine.get(i); Guns.Model m = Guns.model(st.def); l.add(new Row("gun" + i, st.def.name, m.cls().label, false, true, Style.DIM, m.icon())); }
                    if (mine.isEmpty()) l.add(new Row("none", "You don't own a gun you can reach here", "", false, false, Style.DIM, null));
                } else if (!cosmetics) {
                    Guns.Model m = Guns.model(gun.def);
                    var mods = Guns.mods(gun);
                    for (String slot : Guns.slots(m)) {
                        l.add(Row.header(Guns.slotName(slot)));
                        String fitted = mods.get(slot);
                        if (fitted != null) l.add(new Row(slot + ":none", "Take it off", "Free", false, true, Style.DIM, null));
                        for (Guns.Part p : Guns.parts(m, slot)) {
                            boolean on = p.id().equals(fitted), own = g.player.has(Guns.partItem(p.id()), 1);
                            var need = Guns.missing(m, mods, p);
                            var line = s.line("att_" + p.id());
                            boolean stock = own || line != null && line.qty > 0;
                            String right = on ? "Fitted" : !stock ? "Sold out" : !need.isEmpty() ? "Needs " + need.get(0).name().toLowerCase()
                                    : own ? "Owned, $" + city.gunsmith.fitPrice(p, true) : "$" + city.gunsmith.fitPrice(p, false);
                            l.add(new Row(slot + ":" + p.id(), p.name(), right, false, true, on ? Style.GOOD : !stock ? Style.BAD : !need.isEmpty() ? Style.WARN : own ? BLUE : Style.DIM, null));
                        }
                    }
                } else {
                    String now = Guns.mod(gun, "finish");
                    l.add(Row.header("Colours and camouflage"));
                    for (Guns.Finish f : Guns.FINISHES) {
                        boolean on = f.id().equals(now == null ? "factory" : now);
                        l.add(new Row("finish:" + f.id(), f.name(), on ? "Current" : f.price() == 0 ? "Free" : "$" + f.price(), false, true, on ? Style.GOOD : Style.DIM, null));
                    }
                }
            }
        }
        return l;
    }
    private void line(List<Row> l, dark.econ.Stores.Store s, String sku) {
        var line = s.line(sku);
        ItemDef d = rpg.item.Items.find(sku);
        if (d == null) return;
        int qty = line == null ? 0 : line.qty;
        int have = g.player.count(d);
        l.add(new Row(sku, d.name + (have > 0 ? "  (" + have + " carried)" : ""), line == null ? "Not stocked" : qty > 0 ? dollars(city.stores.quote(s, city.me, line, 1)) : "Sold out", false, qty > 0, qty > 0 ? Style.DIM : Style.BAD, null));
    }
    /** The player's own gun of this model, if they have one they can reach (carried first). */
    ItemStack owned(Guns.Model m) {
        for (ItemStack st : city.gunsmith.accessible()) if (Guns.model(st.def) == m) return st;
        return null;
    }
    private static final int MUTED = 0xFFB2BFCA, PAPER = 0xFFE9E6DA, INK = 0xFF10161B;
    private String shown;
    private static String dollars(long n) { return "$" + String.format("%,d", n); }

    private static void label(Ui2D ui, Ui2D.Face face, String value, float x, float y, float width, float size, int color) {
        float measured = ui.width(face, value, size);
        ui.text(face, value, x, y, measured > width ? size * width / measured : size, color);
    }

    private Bundle kit(String key) {
        for (Bundle b : BUNDLES) if (key.equals("bundle:" + b.id())) return b;
        return null;
    }

    private Map<String, String> fitted(Bundle b) {
        Map<String, String> parts = new TreeMap<>();
        for (String id : b.parts()) parts.put(Guns.PARTS.get(id).slot(), id);
        return parts;
    }

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        now += dt;
        float pad = Math.max(12, w * .025f), width = w - 2 * pad;
        float top = h < 680 ? 96 : 120, bottom = h - 110;
        ui.rect(0, 0, w, h, 0xFF0A0E12);
        float cy = (top - 44) / 2;
        ui.ring(pad + 17, cy, 13, 3, accent());
        ui.disc(pad + 17, cy, 3, accent());
        ui.line(pad, cy, pad + 34, cy, 1, accent());
        ui.line(pad + 17, cy - 17, pad + 17, cy + 17, 1, accent());
        label(ui, ui.splash, "GUNSTORE", pad + 46, cy - 20, width * .35f, 34, PAPER);
        if (w >= 1040) ui.text(ui.menu, "WEAPONS & MODS", pad + 68 + ui.width(ui.splash, "GUNSTORE", 34), cy - 8, 14, accent());
        for (int i = 0; i < 2; i++) {
            float bx = w - pad - (2 - i) * width * .21f;
            ui.rect(bx, cy - 16, 2, 32, 0x38FFFFFF);
            ui.text(ui.body, i == 0 ? "CASH" : "CHECKING", bx + 13, cy - 20, 12, MUTED);
            label(ui, ui.money, dollars(i == 0 ? city.money.pocketOf(city.me) : city.money.checkingOf(city.me)),
                    bx + 13, cy - 5, width * .21f - 18, 22, i == 0 ? Style.CASH : Style.CHECKING);
        }
        float tx = pad;
        for (int i = 0; i < TABS.length; i++) {
            float tw = width * (i == T_AMMO ? .25f : .15f);
            boolean hover = ui.hover(tx, top - 44, tw, 36);
            ui.rect(tx, top - 44, tw - 2, 36, tab == i ? accent() : hover ? 0xFF37444E : 0xFF1B232A);
            String name = TABS[i].toUpperCase();
            float size = Math.min(15, (tw - 12) / ui.width(ui.menuHover, name, 1));
            ui.flatCentered(ui.menuHover, name, tx + tw / 2, top - 26 - .6f * size, size, tab == i ? INK : PAPER);
            if (ui.clicked(tx, top - 44, tw, 36) && tab != i) selectTab(i);
            tx += tw;
        }
        float rail = Math.min(490, width * .33f), ph = bottom - top;
        List<Row> list = rows();
        Row row = selectedRow(list);
        float content = 0, start = 0;
        for (Row r : list) {
            if (r == row) start = content;
            content += r.header() ? 30 : 58;
        }
        String view = tab + "/" + selected;
        if (!view.equals(shown)) {
            shown = view;
            scroll = Math.max(0, Math.min(start, Math.max(scroll, start + 58 - ph)));
        }
        if (ui.hover(pad, top, rail, ph)) { scroll -= ui.scroll * 58; ui.scroll = 0; }
        scroll = Math.max(0, Math.min(content - ph, scroll));
        float ry = top - scroll;
        ui.rect(pad, top, rail, ph, INK);
        for (Row r : list) {
            float rh = r.header() ? 30 : 58;
            if (ry >= top && ry + rh <= bottom + .1f) {
                if (r.header()) label(ui, ui.menu, r.label().toUpperCase(), pad + 12, ry + 8, rail - 24, 12, accent());
                else {
                    boolean on = row == r;
                    ui.rect(pad, ry, rail - 6, rh - 2, on ? PAPER : ui.hover(pad, ry, rail, rh) ? 0xFF34424E : 0xFF1A222A);
                    if (on) ui.rect(pad, ry, 5, rh - 2, accent());
                    float left = pad + 14, thumb = Math.min(108, rail * .29f);
                    Bundle b = kit(r.key());
                    ItemStack st = tab == T_MODIFY && gun == null ? gunAt(r.key()) : null;
                    Guns.Model model = b != null ? Guns.model(b.gun()) : st != null ? Guns.model(st.def) : Guns.model(r.key());
                    if (model != null) {
                        ui.rect(left, ry + 6, thumb, 44, 0xFF8897A0);
                        gunSide(ui, model, b != null ? fitted(b) : st != null ? Guns.mods(st) : Map.of(), left, ry + 12, thumb, 44, .92f, .80f, 1);
                        left += thumb + 11;
                    } else if (r.key().startsWith("finish:")) {
                        var f = Guns.finish(r.key().substring(7));
                        ui.rect(left, ry + 13, 30, 30, f.color() == -1 ? 0xFF3F464C : 0xFF000000 | f.color());
                        if (f.camo()) for (int j = 0; j < 6; j++) ui.rect(left + j * 4, ry + 14 + j % 3 * 8, 9, 11, j % 2 == 0 ? 0xFF766346 : 0xFF65764C);
                        left += 42;
                    }
                    float space = pad + rail - left - 15;
                    label(ui, ui.menuHover, r.label(), left, ry + 8, space, 17, on ? INK : PAPER);
                    label(ui, ui.body, r.right(), left, ry + 31, space, 14, on ? INK : r.rightColor() == Style.DIM ? MUTED : r.rightColor());
                    if (!on && ui.clicked(pad, ry, rail, rh)) {
                        row = r; selected = r.key(); message = ""; flipped = false;
                        if (g.ui != null) g.ui.sound("click_list", .4f);
                    }
                }
            }
            ry += rh;
        }
        if (content > ph) {
            float thumb = Math.max(24, ph * ph / content);
            ui.rect(pad + rail - 4, top + (ph - thumb) * scroll / (content - ph), 4, thumb, accent());
        }
        float x = pad + rail + 12, pw = width - rail - 12;
        ui.rect(x, top, pw, ph, 0xFF151D24);
        if (row != null) preview(ui, x + 18, top + 12, pw - 36, ph - 22, row);
        checkout(ui, row, pad, bottom + 6, width);
    }

    private Long price(Row row, int count) {
        String key = row.key();
        if (tab == T_BUNDLES) return bundleQuote(kit(key));
        if (tab == T_RANGE) return (long) dark.combat.RangeTraining.PRICE;
        if (tab == T_MODIFY) {
            if (gun == null) return null;
            if (row.right().equals("Fitted") || row.right().equals("Current")) return 0L;
            String[] option = key.split(":");
            if (cosmetics) return (long) Guns.finish(option[1]).price();
            if (option[1].equals("none")) return 0L;
            return city.gunsmith.bundlePrice(gun, Guns.PARTS.get(option[1]));
        }
        var line = store().line(key);
        return line == null || line.qty < count ? null : city.stores.quote(store(), city.me, line, count);
    }

    private void checkout(Ui2D ui, Row r, float x, float y, float w) {
        List<Action> buttons = r == null ? List.of() : actions(r).stream().filter(a -> !a.label().equals("Back to your guns")).toList();
        float bw = Math.min(233, (w - 118) / Math.max(1, buttons.size()) - 8);
        float bx = x + w - buttons.size() * (bw + 8) + 8;
        boolean firearm = tab == T_SIDE || tab == T_LONG;
        int count = tab == T_AMMO && r != null && ammo(r.key()) && ui.hover(bx + bw + 8, y + 46, bw, 46)
                ? Math.max(1, buyMax(r.key())) : 1;
        Long quote = r == null ? null : price(r, count);
        String hint = "Select an item";
        int color = MUTED;
        if (r != null && tab == T_MODIFY && gun == null) hint = "Select a registered gun to change its attachments or finish.";
        else if (quote == null) { hint = "Unavailable at this counter"; color = Style.BAD; }
        else {
            long total = city.money.tax.total(quote);
            boolean bank = city.money.routeFor(total) == dark.econ.Money.Route.CHECKING;
            long funds = bank ? city.money.checkingOf(city.me) : city.money.pocketOf(city.me);
            hint = total == 0 ? "No charge" : (count > 1 ? count + " boxes    /    " : "") + dollars(quote) + " + " + dollars(total - quote)
                    + " tax    /    " + (bank ? "Checking" : "Cash") + (funds >= total ? " after purchase   " + dollars(funds - total) : " short   " + dollars(total - funds));
            if (funds < total) color = Style.BAD;
            ui.right(ui.money, total == 0 ? "FREE" : "TOTAL   " + dollars(total), x + w, y + 6, 24, accent());
        }
        if (message != null && !message.isEmpty() && now - messageAt < 4) {
            hint = message; color = messageOk ? Style.GOOD : Style.BAD;
        }
        label(ui, ui.menu, hint, x, y + 11, w - 220, 16, color);
        if (Style.button(ui, tab == T_MODIFY && gun != null ? "Back" : "Close", x, y + 46, 100, 46, true)) { g.ui.escape(); return; }
        for (int i = 0; i < buttons.size(); i++, bx += bw + 8) {
            Action a = buttons.get(i);

            String caption = a.label();
            if (caption.startsWith("Buy bundle and fit")) caption = "Fit required parts";
            if (caption.startsWith("Start training")) caption = "Start training";

            if (caption.equals("Buy")) caption = "Buy holstered";
            boolean primary = i == buttons.size() - 1 && !caption.startsWith("Buy Max");
            boolean hot = ui.hover(bx, y + 46, bw, 46);
            ui.rect(bx, y + 46, bw, 46, !a.enabled() ? 0xFF1E242A : hot ? PAPER : primary ? accent() : 0xFF303B45);
            float size = Math.min(17, (bw - 16) / ui.width(ui.menuHover, caption, 1));
            ui.flatCentered(ui.menuHover, caption, bx + bw / 2, y + 69 - .6f * size, size, !a.enabled() ? Style.FAINT : hot || primary ? INK : PAPER);
            if (a.enabled() && ui.clicked(bx, y + 46, bw, 46)) {
                String why = a.run().get();
                String done = firearm ? r.label() + (a.label().equals("Buy") ? " purchased and holstered" : " selected for your next draw")
                        : caption + "   /   " + r.label();
                if (why != null || a.label().startsWith("Buy") || caption.startsWith("Fit") || caption.startsWith("Apply") || caption.startsWith("Take"))
                    result(why, done + (quote == null ? "" : "    " + dollars(city.money.tax.total(quote))));
                else message = "";
                return;
            }
        }
    }

    @Override protected void preview(Ui2D ui, float x, float y, float w, float h, Row r) {
        if (tab == T_RANGE || tab == T_AMMO) {
            boolean range = tab == T_RANGE;
            ItemDef item = range ? null : rpg.item.Items.find(r.key());
            label(ui, ui.splash, range ? "Range training" : item.name, x, y, w, 32, PAPER);
            float height = Math.max(70, h - 188);
            stage(ui, x, y + 48, w, height);
            if (range) {
                for (int i = 6; i > 0; i--) ui.disc(x + w / 2, y + 48 + height / 2, i * height * .066f,
                        i <= 2 ? i == 2 ? 0xFFB6402E : accent() : i % 2 == 0 ? INK : PAPER);
            } else if (r.key().startsWith("att_")) {
                var part = Guns.PARTS.get(r.key().substring(4));
                if (part != null) for (var base : Guns.MODELS.values()) {
                    if (!Guns.compatible(base, part)) continue;
                    Map<String, String> example = new TreeMap<>();
                    for (var need : Guns.missing(base, example, part)) example.put(need.slot(), need.id());
                    example.put(part.slot(), part.id());
                    gunSide(ui, base, example, x, y + 72, w, height - 28, .82f, .74f, 1.1f);
                    label(ui, ui.menu, "Shown on " + base.name() + "   /   Part only", x + 12, y + 56, w - 24, 15, INK);
                    break;
                }
            } else if (ammo(r.key())) {
                boolean shell = r.key().equals("shotgun_shells"), rifle = r.key().endsWith("rifle_ammo") || r.key().equals("machine_gun_ammo");
                float unit = Math.min(height / 17, w / 34);
                float length = r.key().equals("sniper_rifle_ammo") ? 16 : r.key().equals("small_rifle_ammo") ? 11 : rifle ? 13 : shell ? 10 : r.key().equals("magnum_ammo") ? 9 : 7;
                for (int i = -2; i <= 2; i++) {
                    float cx = x + w / 2 + i * unit * 4.8f, base = y + 48 + (height + length * unit) / 2;
                    float radius = unit * (shell ? 1.75f : 1.22f);
                    ui.rect(cx - radius, base - length * unit + 3, 2 * radius + 5, unit * length, 0x40000000);
                    for (int k = 0; k < 12; k++) {
                        float t = k / 12f, shine = (float) Math.pow(Math.sin(Math.PI * t), 2);
                        float left = cx - radius + 2 * t * radius, strip = radius / 6 + .5f;
                        int brass = mix(0xFF694627, 0xFFF4D18B, shine);
                        float tall = length * unit;
                        if (!shell) {
                            float tip = (rifle ? 3.8f : 1.6f) * unit;
                            ui.rect(left, base - tall + tip * Math.abs(t * 2 - 1), strip, tip + unit, mix(0xFF72391F, 0xFFE99862, shine));
                            tall -= tip;
                        }
                        ui.rect(left, base - tall, strip, tall, shell ? mix(0xFF651B15, 0xFFE94A32, shine) : brass);
                        ui.rect(left, base - 2 * unit, strip, 2 * unit, brass);
                    }
                    ui.rect(cx - radius, base - unit * .55f, radius * 2, unit * .22f, 0xFF593F26);
                    ui.rect(cx - radius - 1, base - unit * .26f, radius * 2 + 2, unit * .26f, 0xFFDCAC60);
                }
            } else {
                float size = Math.min(w * .7f, height * .84f);
                g.ui.itemIcon(ui, new ItemStack(item, 1), x + (w - size) / 2, y + 48 + (height - size) / 2, size, size, 1);
            }
            float yy = y + height + 62;
            if (range) {
                label(ui, ui.mission, dark.combat.RangeTraining.HITS + " hits   /   " + (int) dark.combat.RangeTraining.TIME + " seconds", x, yy, w, 20, accent());
                ui.wrap("Bring your own gun. Aim for the centre to score more. Pass once to learn Focus.", x, yy + 30, w, 15, PAPER);
                label(ui, ui.menu, "Best   " + city.range.best + "      Passed   " + city.range.passes + "      Focus   " + (city.focus.unlocked ? "Learned" : "Locked"), x, yy + 77, w, 16, MUTED);
                label(ui, ui.body, city.range.lastResult, x, yy + 103, w, 14, MUTED);
            } else {
                var line = store().line(r.key());
                label(ui, ui.mission, (line == null ? 0 : line.qty) + (ammo(r.key()) ? " boxes of " + item.box : "") + " in stock     /     " + g.player.count(item) + " carried", x, yy, w, 20, accent());
                ui.wrap(item.examine == null ? "" : item.examine, x, yy + 32, w, 15, PAPER);
                if (ammo(r.key())) {
                    int n = buyMax(r.key());
                    label(ui, ui.menu, n == 0 ? "Buy Max unavailable. Check funds, pack space and stock." :
                            "Buy Max    /    " + n + " boxes    /    " + dollars(city.money.tax.total(price(r, n))) + " including tax", x, yy + 96, w, 16, MUTED);
                }
            }
            return;
        }
        Bundle b = kit(r.key());
        ItemStack inst = tab == T_MODIFY ? gun == null ? gunAt(r.key()) : gun : null;
        Guns.Model m = inst != null ? Guns.model(inst.def) : b != null ? Guns.model(b.gun()) : Guns.model(r.key());
        if (m == null) { ui.wrap("Buy a firearm first. Registered guns in your holster and locker can be modified here.", x, y + 16, w, 18, PAPER); return; }
        Map<String, String> current = inst != null ? Guns.mods(inst) : b == null ? Map.of() : fitted(b);
        Map<String, String> build = new TreeMap<>(current);
        List<String> notes = new ArrayList<>();
        String title = b != null ? b.name() : m.name();
        var stock = store().line(m.id());
        String status = stock == null || stock.qty <= 0 ? "Sold out" : stock.qty + " in stock";
        if (b != null) {
            status = bundleQuote(b) == null ? "Sold out" : "Complete kit";
            notes.add(m.name() + "   /   " + dollars(stock == null ? 0 : stock.price));
            for (String id : b.parts()) {
                var part = store().line("att_" + id);
                notes.add(Guns.PARTS.get(id).name() + " fitted   /   " + (part == null || part.qty == 0 ? "Sold out" : dollars(part.price + 40)));
            }
            for (var e : b.extras().entrySet()) {
                var line = store().line(e.getKey());
                notes.add(e.getValue() + " x " + rpg.item.Items.find(e.getKey()).name + "   /   " +
                        (line == null || line.qty < e.getValue() ? "Sold out" : dollars(line.price * e.getValue())));
            }
        } else if (inst == null) {
            if (owned(m) != null) status = "Owned   /   " + status;
            notes.add("Factory model   /   " + Guns.fireStyle(m));
            notes.add(Guns.calibre(m) + "   /   " + m.magazine() + " rounds");
            notes.add("Buy & Equip selects your next draw.");
            notes.add("Both options keep your gun holstered.");
        } else if (gun == null) {
            status = city.loadout.owns(city.me, inst) ? "Registered" : "View only";
            notes.add("Current build");
            notes.addAll(List.of(fittedLine(inst).split("  /  ")));
        } else {
            String[] key = r.key().split(":");
            title = m.name() + "   /   " + r.label();
            status = "Preview";
            if (cosmetics) {
                if (key[1].equals("factory")) build.remove("finish"); else build.put("finish", key[1]);
                notes.add("Cosmetics");
                notes.add("Finish only. Performance stays the same.");
            } else if (key[1].equals("none")) {
                notes.add("Return to pack");
                notes.add(Guns.PARTS.get(build.remove(key[0])).name());
                for (var dep : Guns.dependents(m, current, key[0])) { build.remove(dep.slot()); notes.add(dep.name()); }
            } else {
                var part = Guns.PARTS.get(key[1]);
                var parts = city.gunsmith.bundle(gun, part);
                notes.add(parts.size() > 1 ? "Required parts and fitting" : Guns.slotName(key[0]));
                for (var p : parts) {
                    build.put(p.slot(), p.id());
                    boolean own = g.player.has(Guns.partItem(p.id()), 1);
                    notes.add(p.name() + (own ? " (owned)" : " (not owned)") + "   /   " + dollars(city.gunsmith.fitPrice(p, own)));
                }
                notes.add(part.effect());
            }
            if (build.equals(current)) { status = "Current"; notes.clear(); notes.add("Already fitted"); }
        }
        String room = inst == null ? city.loadout.room(rpg.item.Items.find(m.id())) : null;
        label(ui, ui.splash, title, x, y, w * .69f, 32, PAPER);
        ui.right(ui.menu, status, x + w, y + 9, Math.min(16, .29f * w / ui.width(ui.menu, status, 1)), status.contains("Sold out") ? Style.BAD : status.contains("Owned") || status.equals("Registered") ? BLUE : accent());
        label(ui, ui.menu, Guns.maker(m).toUpperCase() + "   /   " + m.cls().label.toUpperCase() + "   /   TIER " + Guns.tier(m), x, y + 39, w, 13, MUTED);
        float detail = Math.min(194, Math.max(125, h * .30f)), height = Math.max(60, h - detail - 72);
        stage(ui, x, y + 62, w, height);
        gunSide(ui, m, build, x, y + 68, w, height - 8, .87f, .79f, 1.1f);
        float yy = y + 72 + height;
        if (room != null) {
            ui.rect(x, y + 62, w, 24, 0xFFFCD49A);
            label(ui, ui.menu, room, x + 8, y + 65, w - 16, 15, INK);
        }
        if (b == null && ui.clicked(x, y + 62, w, height)) flipped = !flipped;
        if (flipped && b == null) {
            var profile = Guns.profileOf(m, build);
            String[] specs = {"Magazine   " + profile.magazine(), "Fire style   " + Guns.fireStyle(m),
                    "Loaded   " + (inst == null ? "-" : inst.charges) + "    /    Reserve   " + g.player.count(m.ammo()) + " rounds",
                    "Calibre   " + Guns.calibre(m), "Ammo   " + m.ammo().name, "Reload   " + reloadName(m)};
            for (int i = 0; i < specs.length; i++) label(ui, ui.menu, specs[i], x + (i % 2) * w * .5f, yy + (i / 2) * detail / 4, w * .48f, 16, PAPER);
            label(ui, ui.body, "Slots   /   " + Guns.compatibility(m.cls()), x, yy + detail * .75f, w, 15, MUTED);
            return;
        }
        float half = w * .48f;
        float[] before = Guns.card(m, current), after = Guns.card(m, build);
        String[] names = {"Damage", "Accuracy", "Handling", "Range"};
        for (int i = 0; i < 4; i++) bar(ui, names[i], x, yy + i * detail / 4 + 3, half, before[i], after[i]);
        ui.rect(x + w * .5f, yy, 1, detail - 6, 0x35FFFFFF);
        float step = Math.min(32, detail / Math.max(1, notes.size()));
        for (int i = 0; i < notes.size(); i++) label(ui, ui.menu, notes.get(i), x + w * .53f, yy + 4 + i * step, w * .47f, Math.min(16, step - 2), i == 0 ? accent() : PAPER);
    }

    private void stage(Ui2D ui, float x, float y, float w, float h) {
        for (int i = 0; i < 32; i++) ui.rect(x, y + i * h / 32, w, h / 32 + 1, mix(0xFFD3D9D5, 0xFF81939E, i / 31f));
        for (int i = 1; i < w / 32; i++) ui.rect(x + i * 32, y, 1, h, 0x14FFFFFF);
        for (int i = 1; i < h / 32; i++) ui.rect(x, y + i * 32, w, 1, 0x14FFFFFF);
        for (int i = 0; i < (w - 20) / 8; i++) ui.rect(x + 10 + 8 * i, y + h - 12, 1, i % 5 == 0 ? 9 : 4, 0x70232B32);
        ui.border(x, y, w, h, 1, 0x55FFFFFF);
    }


    /** One of the card's bars: out of ten, the proposed value shown as a lighter gain or a red loss, the figure beside it. */
    void bar(Ui2D ui, String label, float x, float y, float w, float now, float next) {
        ui.text(ui.body, label.toUpperCase(), x, y + 2, Math.min(14, w / 18), MUTED);
        float bx = x + Math.min(96, w * .43f), bw = w - (bx - x) - 41;
        ui.roundRect(bx, y + 4, bw, 12, 3, 0x26FFFFFF);
        float a = now / 10f, b = next / 10f;
        if (Math.min(a, b) > 0) ui.roundRect(bx, y + 4, Math.max(6, bw * Math.min(a, b)), 12, 3, Style.TEXT);
        if (b > a) ui.rect(bx + bw * a, y + 4, bw * (b - a), 12, Style.GOOD);
        else if (a > b) ui.rect(bx + bw * b, y + 4, bw * (a - b), 12, Style.BAD);
        for (int i = 1; i < 10; i++) ui.rect(bx + bw * i / 10f, y + 4, 1, 12, 0x5014171C);
        ui.right(ui.money, String.format("%.1f", next), x + w, y - 1, 18, b > a + 0.001f ? Style.GOOD : a > b + 0.001f ? Style.BAD : Style.TEXT);
    }
    /** Kept for the locker: the card's four bars for one gun as it is. */
    float stats(Ui2D ui, Guns.Model m, ItemStack now, ItemStack after, float x, float y, float w) {
        float[] c = Guns.card(m, now == null ? Map.of() : Guns.mods(now)), n = after == null ? c : Guns.card(m, Guns.mods(after));
        String[] names = {"Damage", "Accuracy", "Handling", "Range"};
        for (int i = 0; i < 4; i++) { bar(ui, names[i], x, y, w, c[i], n[i]); y += 30; }
        return y;
    }
    static String reloadName(Guns.Model m) {
        if (m.look().feed() == GunModels.FEED_DRUM) return "drum";
        if (m.look().feed() == GunModels.FEED_BOX && m.cls() == Guns.GunClass.SHOTGUN) return "box magazine";
        if (m.cls() == Guns.GunClass.MACHINE_GUN) return "belt";
        return switch (m.cls().reload) { case CYLINDER -> "cylinder emptied and refilled"; case SHELLS -> m.magazine() <= 2 ? "broken open, both barrels at once" : "shell by shell"; default -> m.cls() == Guns.GunClass.SMALL_RIFLE && m.mode() == Guns.Mode.PUMP ? "loading gate" : "magazine"; }; }
    static String fittedLine(ItemStack s) {
        List<String> l = new ArrayList<>();
        for (var e : Guns.mods(s).entrySet()) { var p = Guns.PARTS.get(e.getValue()); if (p != null) l.add(p.name()); }
        String f = Guns.mod(s, "finish"); if (f != null) l.add(Guns.finish(f).name());
        return l.isEmpty() ? "Factory condition, nothing fitted." : String.join("  /  ", l);
    }

    // ------------------------------------------------------------------ ammo: Buy Max
    static boolean ammo(String sku) { return sku.endsWith("_ammo") || sku.equals("shotgun_shells"); }
    /** The most of this the player can take right now: shelf stock, room in the pack and money, all at once. */
    public int buyMax(String sku) {
        var line = store().line(sku);
        ItemDef d = rpg.item.Items.find(sku);
        if (line == null || d == null || line.qty <= 0) return 0;
        int best = 0;
        for (int n = 1; n <= line.qty; n++) {
            long total = city.money.tax.total(city.stores.quote(store(), city.me, line, n));
            long have = city.money.routeFor(total) == dark.econ.Money.Route.CHECKING ? city.money.checkingOf(city.me) : city.money.pocketOf(city.me);
            if (total > have) { if (total >= city.money.threshold) break; else continue; }
            var trial = new rpg.item.Inventory(g.player.inv.w, g.player.inv.h);
            for (var st : g.player.inv.stacks()) trial.add(st.copy(st.amount));
            if (!trial.add(new ItemStack(d, n * d.box))) break;
            best = n;
        }
        return best;
    }

    // ------------------------------------------------------------------ the gun drawn side on
    /** The gun's own model seen from the side (each column's nearest voxel), scaled to fit: the preview shows exactly what will be drawn in the hand. */
    public void gunPreview(Ui2D ui, Guns.Model m, Map<String, String> mods, float x, float y, float w, float h) {
        stage(ui, x, y, w, h);
        gunSide(ui, m, mods, x, y + 4, w, h - 8, .89f, .8f, 1.1f);
    }
    /**
     * Just the gun, side on, scaled into a box at the given share of its width and height, with its shadow; dim (0..1)
     * darkens it for a gun that's out of reach. No case behind it: a rack tile or a slot card brings its own.
     */
    private final java.util.Map<String, int[][][]> sideViews = new java.util.HashMap<>();
    public void gunSide(Ui2D ui, Guns.Model m, Map<String, String> mods, float x, float y, float w, float h, float fillW, float fillH, float dim) {
        gunSide(ui, m, mods, x, y, w, h, fillW, fillH, dim, 0);
    }
    /**
     * The gun side on, voxel by voxel: what's nearest the eye drawn, lit from above, and shaded by how far back it sits
     * (a receiver behind its rail, a mag well behind the trigger guard) so dark metal doesn't run together into one
     * blot. Every face that meets open air gets a dark edge, and the top edges a glint, so the outline reads on a dark
     * board. phase: the action worked (1-3: a slide back, a pump drawn, a bolt open), 0 at rest.
     */
    public void gunSide(Ui2D ui, Guns.Model m, Map<String, String> mods, float x, float y, float w, float h, float fillW, float fillH, float dim, int phase) {
        GunModels.Spec spec = Guns.spec(m, mods);
        String key = m.id() + mods.toString() + "#" + phase;
        int[][][] cached = sideViews.computeIfAbsent(key, kk -> {
            var vox = GunModels.build(spec, phase / 3f).vox();
            int[][] c = new int[vox.sy][vox.sz], depth = new int[vox.sy][vox.sz];
            for (int yy = 0; yy < vox.sy; yy++) for (int zz = 0; zz < vox.sz; zz++) for (int xx = vox.sx - 1; xx >= 0; xx--) { int v = vox.get(xx, yy, zz); if (v != 0) { c[yy][zz] = 0xFF000000 | (v & 0xFFFFFF); depth[yy][zz] = vox.sx - 1 - xx; break; } }
            return new int[][][]{c, depth};
        });
        int[][] side = cached[0], depth = cached[1];
        int len = side.length, tall = side[0].length;
        int y0 = len, y1 = 0, z0 = tall, z1 = 0, dMax = 1;
        for (int a = 0; a < len; a++) for (int b = 0; b < tall; b++) if (side[a][b] != 0) { y0 = Math.min(y0, a); y1 = Math.max(y1, a); z0 = Math.min(z0, b); z1 = Math.max(z1, b); dMax = Math.max(dMax, depth[a][b]); }
        if (y1 < y0) return;
        // shown at about two thirds of the case's width, room round it so it sits on the board rather than filling it
        float px = Math.min(w * fillW / (y1 - y0 + 1), h * fillH / (z1 - z0 + 1));
        px = px >= 5 ? (float) Math.floor(px) : px;
        float ox = x + (w - (y1 - y0 + 1) * px) / 2, oy = y + (h - (z1 - z0 + 1) * px) / 2 - 6;
        // the shadow it casts on the shelf under it, and its silhouette dropped behind it
        float gw = (y1 - y0 + 1) * px, base = oy + (z1 - z0 + 1) * px + 10;
        for (int i = 0; i < 6; i++) { float k = 1 - i / 6f; ui.roundRect(ox + gw * (0.5f - 0.48f * k), base - 3 * k, gw * 0.96f * k, 6 * k + 2, 3, 0x18000000); }
        for (int a = y0; a <= y1; a++) for (int b = z0; b <= z1; b++) if (side[a][b] != 0) ui.rect(ox + (a - y0) * px + Math.max(2, px * 0.5f), oy + (b - z0) * px + Math.max(2, px * 0.7f), px, px, 0x50000000);
        float edge = Math.max(1, (float) Math.floor(px * 0.18f));
        for (int a = y0; a <= y1; a++) for (int b = z0; b <= z1; b++) {
            int c = side[a][b];
            if (c == 0) continue;
            // a little light from above: upper voxels lit, lower ones shaded; further back, darker still
            float lit = (1.15f - 0.35f * (b - z0) / Math.max(1, z1 - z0)) * (1f - 0.32f * Math.min(1f, depth[a][b] / (float) Math.max(3, dMax))) * dim;
            int r = Math.min(255, (int) (((c >> 16) & 255) * lit)), gg = Math.min(255, (int) (((c >> 8) & 255) * lit)), bb = Math.min(255, (int) ((c & 255) * lit));
            float vx = ox + (a - y0) * px, vy = oy + (b - z0) * px;
            ui.rect(vx, vy, px, px, 0xFF000000 | r << 16 | gg << 8 | bb);
            if (px < 3) continue;
            // a step in depth between neighbours is an edge too (a rail on a receiver, a grip on a frame)
            boolean upOpen = b == 0 || side[a][b - 1] == 0, downOpen = b == tall - 1 || side[a][b + 1] == 0;
            boolean backOpen = a == 0 || side[a - 1][b] == 0, foreOpen = a == len - 1 || side[a + 1][b] == 0;
            int line = 0xC0050608;
            if (upOpen) { ui.rect(vx, vy, px, edge, line); ui.rect(vx, vy + edge, px, edge, 0x50FFFFFF); }
            else if (depth[a][b - 1] > depth[a][b] + 1) ui.rect(vx, vy, px, edge, 0x38FFFFFF);
            if (downOpen) ui.rect(vx, vy + px - edge, px, edge, line);
            if (backOpen) ui.rect(vx, vy, edge, px, line);
            if (foreOpen) ui.rect(vx + px - edge, vy, edge, px, line);
            if (!backOpen && depth[a - 1][b] + 1 < depth[a][b]) ui.rect(vx, vy, edge, px, 0x70050608);
        }
    }


    ItemStack gunAt(String key) {
        if (key == null || !key.startsWith("gun")) return null;
        List<ItemStack> mine = city.gunsmith.accessible();
        try { int i = Integer.parseInt(key.substring(3)); return i < mine.size() ? mine.get(i) : null; } catch (NumberFormatException e) { return null; }
    }

    private String buyAndEquip(String id) {
        String why = city.services.buy(store(), id, 1);
        if (why != null) return why;
        ItemStack newest = null;
        for (ItemStack st : city.loadout.carried())
            if (st.def.id.equals(id) && (newest == null || st.origin > newest.origin)) newest = st;
        if (newest != null) city.loadout.selectHolstered(newest);
        return null;
    }

    @Override protected List<Action> actions(Row r) {
        List<Action> a = new ArrayList<>();
        switch (tab) {
            case T_BUNDLES -> { Bundle b = null; for (Bundle q : BUNDLES) if (r.key().equals("bundle:" + q.id())) b = q; Bundle fb = b;
                if (b != null) a.add(new Action("Buy bundle", () -> buyBundle(fb), bundleQuote(b) != null)); }
            case T_SIDE, T_LONG -> {
                Guns.Model m = Guns.model(r.key());
                if (m == null) break;
                ItemStack own = owned(m);
                var line = store().line(m.id());
                a.add(new Action(flipped ? "Front of card" : "Flip card", () -> { flipped = !flipped; return null; }, true));
                if (own != null) a.add(new Action("Modify", () -> { selectTab(T_MODIFY); scroll = 0; gun = own; cosmetics = false; selected = null; flipped = false; return null; }, city.loadout.owns(city.me, own)));
                boolean available = line != null && line.qty > 0 && city.loadout.room(rpg.item.Items.find(m.id())) == null;
                a.add(new Action("Buy & Equip", () -> buyAndEquip(m.id()), available));
                a.add(new Action("Buy", () -> city.services.buy(store(), m.id(), 1), available));
            }
            case T_AMMO -> {
                a.add(new Action("Buy one", () -> city.services.buy(store(), r.key(), 1), r.enabled()));
                if (ammo(r.key())) { int max = buyMax(r.key()); a.add(new Action(max > 0 ? "Buy Max (" + max + ")" : "Buy Max", () -> { int n = buyMax(r.key()); return n <= 0 ? "No room, stock or money for any." : city.services.buy(store(), r.key(), n); }, r.enabled() && max > 0)); }
            }
            case T_RANGE -> a.add(new Action("Start training ($" + dark.combat.RangeTraining.PRICE + ")", () -> { String why = city.range.start(); if (why == null && g.ui != null) g.ui.escape(); return why; }, !city.range.active));
            default -> {
                if (gun == null) {
                    ItemStack st = gunAt(r.key());
                    boolean mine = st != null && city.loadout.owns(city.me, st);
                    a.add(new Action("Modify", () -> { if (st == null) return "Choose one of your guns."; gun = st; scroll = 0; cosmetics = false; selected = null; return null; }, mine));
                } else {
                    String[] k = r.key().split(":");
                    a.add(new Action("Back to your guns", () -> { gun = null; selected = null; return null; }, true));
                    a.add(new Action(cosmetics ? "Attachments" : "Cosmetics", () -> { scroll = 0; cosmetics = !cosmetics; selected = null; return null; }, true));
                    if (k[0].equals("finish")) a.add(new Action("Apply finish", () -> city.gunsmith.finish(gun, k[1]), !r.right().equals("Current")));
                    else if (k[1].equals("none")) a.add(new Action("Take it off", () -> city.gunsmith.remove(gun, k[0]), Guns.mod(gun, k[0]) != null));
                    else {
                        Guns.Part p = Guns.PARTS.get(k[1]);
                        boolean bundle = city.gunsmith.bundle(gun, p).size() > 1;
                        a.add(new Action(bundle ? "Buy bundle and fit ($" + city.gunsmith.bundlePrice(gun, p) + ")" : "Buy and fit", () -> city.gunsmith.fit(gun, k[1]), !k[1].equals(Guns.mod(gun, k[0]))));
                    }
                }
            }
        }
        return a;
    }
}
