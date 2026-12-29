package rpg.ui;

import astratto.skaletech.Nameplate;
import dark.item.CityItems;
import java.util.ArrayList;
import java.util.List;
import rpg.Preferences;
import rpg.Rpg;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.item.Inventory;
import rpg.item.ItemDef;
import rpg.item.ItemDef.Slot;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.StorageBox;

/** Your case. You on the left, everything you carryin' on the right, and if you're in a box, the box next to it. */
public final class CaseScreen {
    /** John: true and the whole town freezes while you're in your pockets. This is the one place. */
    public static final boolean WORLD_STOPS = false;

    private final Hud hud; private final Rpg g;
    CaseScreen(Hud h) { hud = h; g = h.g; }

    // ------------------------------------------------------------------ what's on the screen this frame
    private record Skin(int shell, int rim, int felt, int line) {}
    private static final Skin POCKETS = new Skin(0xFF1B2028, 0xFF8E9AA8, 0xFF11161D, 0xFF27313D), PACK = new Skin(0xFF283026, 0xFF7F8F70, 0xFF151A14, 0xFF2F3A2B), DUFFEL = new Skin(0xFF20242A, 0xFF6C7683, 0xFF12151A, 0xFF2B323B),
            BLUE = new Skin(0xFF20384C, 0xFF9DB4C6, 0xFF2A171D, 0xFF452731), OLIVE = new Skin(0xFF343D29, 0xFFA59F86, 0xFF161A12, 0xFF323A28), OAK = new Skin(0xFF553A22, 0xFFC29A5B, 0xFF2C1418, 0xFF50272C), SAGE = new Skin(0xFF4C6152, 0xFFA9BBA9, 0xFF18211C, 0xFF35463B),
            STEEL = new Skin(0xFF2A3038, 0xFF97A3AF, 0xFF13181E, 0xFF2D3743);
    private record Pane(Inventory inv, boolean box, String name, Skin skin, float x, float y, float c) {}
    /** Somewhere the pointer can be: a thing, an empty cell, or a slot on you. */
    private record Spot(Pane pane, int cx, int cy, int slot, Wear wear, float x, float y, float w, float h) {
        ItemStack stack() { return wear != null ? wear.s : slot >= 0 ? pane.inv.get(slot) : null; }
        boolean same(Spot o) { return o != null && (wear != null ? o.wear != null && o.wear.id.equals(wear.id) : o.pane != null && o.pane.inv == pane.inv && (slot >= 0 ? o.slot == slot : o.cx == cx && o.cy == cy)); }
    }
    private record Wear(String id, String label, Slot slot, ItemStack s, boolean gun, String note) {}
    private static final class Held { Inventory from; int slot; Wear wear; ItemStack s; int n; boolean turned, box, drag; float x, y; }

    private final List<Pane> panes = new ArrayList<>(); private final List<Spot> spots = new ArrayList<>();
    private Spot on, pressed, picked; private double pickedAt = -9; private Held held; private boolean keyed; private float mx, my, px, py, k = 1; private double openedAt = -99, badAt = -99, landedAt = -99; private ItemStack landed; private String bad = "";
    private int dx, dy; private boolean ok, use, drop, split, sort, quick, turn, back; private int number = -1; private Ui2D ui; private float in;

    public boolean holding() { return held != null; }
    void letGo() { held = null; pressed = null; }
    void opened() { openedAt = hud.now; letGo(); on = null; keyed = false; if (hud.g.sfx != null) hud.sound("place_inventory", .35f); }
    void got(ItemDef d) { for (var grid : g.player.grids()) for (var s : grid.stacks()) if (s.def == d) { landed = s; landedAt = hud.now; } }

    // ------------------------------------------------------------------ keys
    public void keys(Preferences p, astratto.platform.Input in) {
        if (hud.menuOpen()) { for (int i = 0; i < 5; i++) if (p.pressed(in, Preferences.Action.values()[Preferences.Action.CHOICE_1.ordinal() + i])) hud.choose(i); return; }
        if (p.pressed(in, Preferences.Action.INVENTORY) || p.pressed(in, Preferences.Action.INTERACT)) { hud.closeAll(); return; }
        if (p.pressed(in, Preferences.Action.MAP)) { hud.toggle(Hud.Scene.MAP); return; }
        if (p.pressed(in, Preferences.Action.NAV_LEFT) || p.pressed(in, Preferences.Action.LEFT)) press("left"); if (p.pressed(in, Preferences.Action.NAV_RIGHT) || p.pressed(in, Preferences.Action.RIGHT)) press("right");
        if (p.pressed(in, Preferences.Action.NAV_UP) || p.pressed(in, Preferences.Action.FORWARD)) press("up"); if (p.pressed(in, Preferences.Action.NAV_DOWN) || p.pressed(in, Preferences.Action.BACK)) press("down");
        if (p.pressed(in, Preferences.Action.CONFIRM) || p.pressed(in, Preferences.Action.JUMP)) press(hud.shift ? "quick" : "ok"); if (p.pressed(in, Preferences.Action.NEGATIVE)) press("use"); if (p.pressed(in, Preferences.Action.SPECIAL)) press("drop");
        if (p.pressed(in, Preferences.Action.SHEATHE)) press("split"); if (p.pressed(in, Preferences.Action.FOCUS)) press("sort"); if (p.pressed(in, Preferences.Action.WEAPON_WHEEL)) press("quick"); if (p.pressed(in, Preferences.Action.BACKSPACE)) press("back");
        for (int i = 0; i < 5; i++) if (p.pressed(in, Preferences.Action.values()[Preferences.Action.HOTBAR_1.ordinal() + i])) number = i;
    }
    /** One key, by what it does. */
    public void press(String key) {
        switch (key) { case "left" -> dx = -1; case "right" -> dx = 1; case "up" -> dy = -1; case "down" -> dy = 1; case "ok" -> ok = true; case "use" -> use = true; case "drop" -> drop = true; case "split" -> split = true; case "sort" -> sort = true; case "quick" -> quick = true; case "turn" -> turn = true; case "back" -> back = true; default -> { } }
        if (dx != 0 || dy != 0 || ok) keyed = true;
    }
    /** For the checks: puts the pointer on it, and where it ended up. */
    public float[] find(ItemStack s) { for (Spot q : spots) if (q.stack() == s) return new float[]{q.x + q.w / 2, q.y + q.h / 2}; return null; }
    public float[] cell(Inventory inv, int x, int y) { for (Pane q : panes) if (q.inv == inv) return new float[]{q.x + (x + .5f) * q.c, q.y + (y + .5f) * q.c}; return null; }
    public float[] wear(String id) { for (Spot q : spots) if (q.wear != null && q.wear.id.equals(id)) return new float[]{q.x + q.w / 2, q.y + q.h / 2}; return null; }
    private final java.util.Map<String, float[]> at = new java.util.HashMap<>();
    public float[] big(String label) { return at.getOrDefault(label, new float[]{-50, -50}); }
    public float[] cursor() { return on == null ? null : new float[]{on.x + on.w / 2, on.y + on.h / 2}; }
    public ItemStack pointed() { return on == null ? null : on.stack(); }

    // ------------------------------------------------------------------ the frame
    private float z(float size) { return size * Math.max(k, .88f) * Math.min(1.25f, hud.settings.values.textScale); }
    void draw(Ui2D ui, int w, int h, float dt) {
        this.ui = ui; var p = g.player;
        if (!p.alive || p.reacting || p.restraint != 0 || openedAt > 0 && p.cs.lastHurt > hurtBefore) { hud.closeAll(); return; }
        k = Math.min(w / 1600f, h / 900f); boolean calm = hud.settings.values.reducedMotion; float t = (float) (hud.now - openedAt); in = Nameplate.open(t, calm);
        if (Math.hypot(ui.mx - mx, ui.my - my) > 2) keyed = false; mx = (float) ui.mx; my = (float) ui.my;
        float shade = w - 780 * k; int n = 160; for (int i = 0; i < n; i++) { int a = Math.round(shade + 420 * k * i / n), b = i == n - 1 ? w : Math.round(shade + 420 * k * (i + 1) / n); float e = (i + 1f) / n; ui.rect(a, 0, b - a, h, Style.fade(0xFF070A0E, in * .5f * e * e * (3 - 2 * e))); }
        for (int i = 0; i < n; i++) { int a = Math.round(300 * k * i / n), b = Math.round(300 * k * (i + 1) / n); float e = 1 - (i + 1f) / n; ui.rect(a, 0, b - a, h, Style.fade(0xFF070A0E, in * .55f * e * e * (3 - 2 * e))); }
        panes.clear(); spots.clear(); layout(w, h); hud.casing.mid = (226 * k + leftEdge() + 20 * k) / 2 / w; hud.casing.aspect = w / (float) h;
        Spot was = on; if (held == null || !keyed) on = null;
        me(w, h); if (p.eq.get(Slot.BACK) == null) ghost("Backpack", PACK, ownX, 5, 4); if (p.eq.get(Slot.DUFFEL) == null) ghost("Duffel", DUFFEL, ownX + 5 * cell + 34 * k, 6, 5); for (Pane q : panes) pane(q, t, calm);
        point(was);
        for (Pane q : panes) things(q); act(); info(w, h); hand();
        dx = dy = 0; ok = use = drop = split = sort = quick = turn = back = false; number = -1;
    }
    private double hurtBefore; void mark() { hurtBefore = g.player.cs.lastHurt; }
    private Container box() { return hud.win == Hud.Win.CONTAINER ? hud.container : null; }
    private static Skin skin(Container c) {
        if (c instanceof StorageBox b) return switch (b.size) { case LOCKBOX -> BLUE; case FOOTLOCKER -> OLIVE; case TRUNK -> OAK; case CABINET -> SAGE; };
        return switch (kind(c)) { case "BODY" -> new Skin(0xFF3A1E1E, 0xFFB04A3C, 0xFF1B1213, 0xFF3A2526); case "POCKETS" -> new Skin(0xFF3A2C14, 0xFFE0A23C, 0xFF1B1610, 0xFF3A3020); case "CRATE" -> OAK; case "REGISTER" -> SAGE; default -> STEEL; };
    }
    /** What you're in: somebody's body, their pockets, a crate, a shelf, a till, or just a box. */
    static String kind(Container c) {
        if (c instanceof rpg.objects.Corpse) return "BODY"; if (c.kind.equals("pockets")) return "POCKETS"; String n = (c.def + " " + c.name).toLowerCase(java.util.Locale.ROOT);
        for (String[] w : new String[][]{{"CRATE", "crate", "pallet", "box"}, {"SHELF", "shelf", "shelv", "rack"}, {"REGISTER", "register", "till", "cash"}}) for (int i = 1; i < w.length; i++) if (n.contains(w[i])) return w[0];
        return "STORAGE";
    }
    private float ownX, topY, bagY, cell, floorY;
    /** Everything's nailed down: pockets, backpack, duffel, box. A bag you ain't got leaves its outline, nothin' slides over. */
    private void layout(int w, int h) {
        var p = g.player; Container b = box(); float c = cell = (float) Math.floor(48 * k), gap = 34 * k, head = 44 * k, slide = (1 - in) * 60 * k;
        ownX = w - 40 * k - 11 * c - gap; topY = 72 * k + head; bagY = topY + 5 * c + 22 * k + head; floorY = h - 128 * k; float x = ownX + slide;
        panes.add(new Pane(p.inv, false, "Pockets", POCKETS, x, topY, c));
        bagPane(p.eq.get(Slot.BACK), PACK, x, bagY, 5, 5); bagPane(p.eq.get(Slot.DUFFEL), DUFFEL, x + 5 * c + gap, bagY, 6, 5); bagPane(p.eq.get(Slot.BELT), PACK, x + 8 * c + gap, topY, 2, 5);
        if (b != null) { float bc = (float) Math.floor(Math.min(c, Math.min(10 * c / b.contents.w, (floorY - topY - (b instanceof rpg.objects.Corpse ? 104 : 40) * k) / b.contents.h))); panes.add(new Pane(b.contents, true, b.name, skin(b), ownX - 44 * k - b.contents.w * bc - slide * .5f, topY, bc)); }
    }
    private void bagPane(ItemStack s, Skin skin, float x, float y, int wide, int high) { if (s != null && s.inner != null) panes.add(new Pane(s.inner, false, s.def.name, skin, x, y, (float) Math.floor(Math.min(cell, Math.min(wide * cell / s.inner.w, high * cell / s.inner.h))))); }
    private void ghost(String name, Skin s, float x, int cw, int ch) {
        float m = 9 * k, head = 36 * k, gx = x - m, gy = bagY - head, gw = cw * cell + 2 * m, gh = ch * cell + head + m; ui.alpha = in; ui.rect(gx, gy, gw, gh, 0xA8090D12); ui.border(gx, gy, gw, gh, 1, Style.fade(s.rim, .35f));
        ui.text(ui.menu, name, x + 2 * k, gy + 9 * k, z(16), Style.fade(Cue.MUTED, .7f)); ui.flatCentered(ui.body, "Not wearing one", gx + gw / 2, gy + gh / 2, z(13), Cue.MUTED); ui.alpha = 1;
    }
    private float leftEdge() { float x = 9999; for (Pane q : panes) x = Math.min(x, q.x); return x - 30 * k; }

    // ------------------------------------------------------------------ you
    private void me(int w, int h) {
        var p = g.player; var city = g.city; float x = 30 * k - (1 - in) * 50 * k, y = 34 * k, cw = 196 * k; ui.alpha = in;
        Cue.slab(ui, x, y, cw, 84 * k, Cue.GREEN); ui.text(ui.body, "Cash", x + 16 * k, y + 10 * k, z(13), Cue.MUTED); ui.text(ui.menu, "$" + String.format("%,d", city.money.pocketOf(city.me)), x + 16 * k, y + 25 * k, z(25), Style.CASH);
        ui.text(ui.body, "Checking", x + 16 * k, y + 60 * k, z(13), Cue.MUTED); Cue.right(ui, ui.menu, "$" + String.format("%,d", city.money.checkingOf(city.me)), x + cw - 12 * k, y + 60 * k, z(13), cw * .5f, Style.CHECKING);
        who(x + cw + 18 * k, y); y += 94 * k; Cue.slab(ui, x, y, cw, 86 * k, Cue.BLUE);
        String[] n = {"Health", "Armor", "Food", "Sleep"}; float[] v = {p.hp / Math.max(1, p.maxHp()), city.loadout.armor() / 100f, 1 - city.needs.hunger, 1 - city.needs.rest}; int[] hue = {Cue.RED, 0xFFB9C6D3, Cue.AMBER, Cue.BLUE};
        for (int i = 0; i < 4; i++) { float ry = y + (6 + i * 19) * k; ui.text(ui.body, n[i], x + 16 * k, ry, z(13), Cue.TEXT); Cue.bar(ui, x + 76 * k, ry + 5 * k, cw - 90 * k, 7 * k, v[i], hue[i]); }
        y += 94 * k; float rh = 48 * k; String group = "";
        for (Wear q : worn()) { ItemStack s = q.s; boolean hot = held != null && fits(q); String of = q.gun ? "Weapons" : q.id.equals("back") || q.id.equals("duffel") ? "Bags" : "On you";
            if (!of.equals(group)) { group = of; float tw = ui.width(ui.menu, of, z(12)); ui.text(ui.menu, of, x + 2 * k, y + 2 * k, z(12), Cue.MUTED); ui.rect(x + tw + 10 * k, y + 10 * k, cw - tw - 10 * k, 1, 0x50FFFFFF); y += 22 * k; }
            float bh = rh - 5 * k, ic = bh - 8 * k, iw = q.gun ? ic * 1.7f : ic; spots.add(new Spot(null, 0, 0, -1, q, x, y, cw, bh));
            int hue2 = hot ? Cue.GREEN : q.gun ? 0xFF8FA6BC : q.id.equals("back") ? PACK.rim : q.id.equals("duffel") ? DUFFEL.rim : Cue.AMBER;
            if (s != null) ui.rect(x + 3, y + 4, cw, bh, 0x40000000); ui.rect(x, y, cw, bh, hot ? 0xF0203A2C : s == null ? 0x780B1017 : Cue.INK); ui.rect(x, y, 3, bh, s == null && !hot ? Style.fade(hue2, .4f) : hue2);
            float px = x + 9 * k, py = y + 4 * k; ui.rect(px, py, iw, ic, s == null ? 0x20FFFFFF : 0xFF3D4D5E); String pic = q.gun ? s != null ? CityItems.icon(s.def) : q.id.compareTo("gun2") < 0 ? "weapon_pistol" : "weapon_assaultrifle" : q.id.equals("hand") && s == null ? "weapon_unarmed" : null; float dim = s == null ? .22f : held != null && held.s == s ? .3f : 1;
            if (pic != null) ui.imgFit(pic, px + 3 * k, py + 2 * k, iw - 6 * k, ic - 4 * k, Style.fade(0xFFFFFFFF, dim * in)); else hud.itemIcon(ui, s != null ? s : q.id.equals("back") ? NO_PACK : NO_DUFFEL, px, py, iw, ic, dim, false, false);
            float tx = px + iw + 8 * k; if (s != null) { Cue.line(ui, ui.menu, s.def.name, tx, y + 4 * k, z(13), x + cw - tx - 6 * k, Cue.TEXT); Cue.line(ui, ui.body, q.note.isEmpty() ? q.label : q.note, tx, y + 22 * k, z(12), x + cw - tx - 6 * k, Cue.MUTED); } else ui.text(ui.body, q.label, tx, y + 13 * k, z(13), Cue.OFF);
            y += rh; }
        // the five you reach for
        float s = 56 * k, hy = h - 40 * k - s; ui.rect(x - 8 * k, hy - 28 * k, 5 * s + 44 * k, s + 36 * k, 0xB0090D12); float hl = ui.width(ui.menu, "Hotbar", z(13)); ui.text(ui.menu, "Hotbar", x, hy - 22 * k, z(13), Cue.TEXT); ui.text(ui.body, "drag here, or point and press 1-5", x + hl + 9 * k, hy - 22 * k, z(12), Cue.MUTED);
        for (int i = 0; i < dark.Hotbar.SLOTS; i++) { float hx = x + i * (s + 7 * k); ItemStack q = city.hotbar.get(i); boolean hot = ui.hover(hx, hy, s, s); ui.rect(hx, hy, s, s, hot ? 0xF0263140 : 0xE00F151C); ui.border(hx, hy, s, s, 1, q != null ? 0xFF52667C : 0xFF27313D);
            if (q != null) { ui.rect(hx + 1, hy + 1, s - 2, s - 2, Style.fade(plate(q.def) | 0xFF000000, .75f)); if (q.def.gh >= q.def.gw * 2) hud.slantIcon(ui, q, hx - 1 * k, hy - 1 * k, s + 2 * k); else hud.itemIcon(ui, q, hx + 8 * k, hy + 8 * k, s - 16 * k, s - 16 * k, 1, false, false); if (q.amount > 1) { String a = Hud.amount(q.amount); ui.text(ui.menu, a, hx + s - ui.width(ui.menu, a, z(12)) - 5 * k, hy + s - 18 * k, z(12), Cue.TEXT); } if (ui.rclicked(hx, hy, s, s)) { city.hotbar.clear(i); hud.sound("UIbutton2", .3f); } }
            ui.text(ui.menu, String.valueOf(i + 1), hx + 5 * k, hy + 3 * k, z(12), q != null ? Cue.TEXT : Cue.OFF);
            if (held != null && hot && (ui.released && held.drag || ui.click)) { hot(i, held.s); ui.consumed = true; letGo(); } }
        ui.alpha = 1;
        // grab the air around him and spin
        boolean air = ui.mx > x + cw && ui.mx < leftEdge() && ui.my < hy - 30 * k; if (ui.click && air && held == null && !ui.consumed) spin = true; if (!ui.down) spin = false; if (spin) hud.casing.turn -= (float) (ui.mx - spinX) * .011f; spinX = (float) ui.mx;
    }
    /** Your name, your job, and what the law wants with you. */
    private void who(float x, float y) {
        var c = g.city; String job = c.roles.employment(c.me); int w = c.enforcement.warrantsAgainst(c.me); long owed = c.enforcement.bounty(c.me);
        String trouble = w > 0 ? w + (w == 1 ? " warrant" : " warrants") : owed > 0 ? "$" + String.format("%,d", owed) + " in fines" : null; if (job.startsWith("None")) job = "No job";
        float a = ui.width(ui.menu, c.legalName(), z(17)), b = ui.width(ui.body, job, z(13)), d = trouble == null ? 0 : ui.width(ui.menu, trouble, z(13)) + 18 * k; Cue.slab(ui, x, y, a + b + d + 46 * k, 34 * k, trouble == null ? Cue.BLUE : Cue.RED);
        ui.text(ui.menu, c.legalName(), x + 14 * k, y + 6 * k, z(17), Cue.TEXT); ui.text(ui.body, job, x + a + 28 * k, y + 9 * k, z(13), Cue.MUTED); if (trouble != null) ui.text(ui.menu, trouble, x + a + b + 46 * k, y + 9 * k, z(13), Cue.RED);
    }
    private boolean spin; private float spinX;
    private static final ItemStack NO_PACK = new ItemStack(rpg.item.Items.BACKPACK, 1), NO_DUFFEL = new ItemStack(CityItems.STASH_BAG, 1);
    private List<Wear> worn() {
        var p = g.player; var load = g.city.loadout; List<Wear> l = new ArrayList<>(); var guns = load.slots(); ItemStack hand = p.eq.get(Slot.MAIN);
        for (int i = 0; i < 4; i++) { ItemStack s = guns.get(i); l.add(new Wear("gun" + i, i < 2 ? "Handgun" : "Long gun", null, s, true, s == null ? "" : s.charges + " / " + ammo(s) + (s == hand ? "  in hand" : ""))); }
        l.add(new Wear("hand", "Hand", Slot.MAIN, hand != null && CityItems.firearm(hand.def) ? null : hand, false, ""));
        for (Slot s : new Slot[]{Slot.HEAD, Slot.BODY, Slot.OFF}) if (p.eq.get(s) != null) l.add(new Wear(s.name(), "Worn", s, p.eq.get(s), false, ""));
        l.add(bag("back", "Backpack", Slot.BACK)); l.add(bag("duffel", "Duffel", Slot.DUFFEL));
        return l;
    }
    private Wear bag(String id, String label, Slot at) { ItemStack s = g.player.eq.get(at); return new Wear(id, label, at, s, false, s == null || s.inner == null ? "" : s.inner.freeSlots() + " free"); }
    private int ammo(ItemStack gun) { var m = dark.item.Guns.model(gun.def); return m == null ? 0 : g.player.count(m.ammo()); }

    // ------------------------------------------------------------------ the case
    private void pane(Pane q, float t, boolean calm) {
        Inventory inv = q.inv; float gw = inv.w * q.c, gh = inv.h * q.c, m = 9 * k, head = 36 * k, x = q.x - m, y = q.y - head, w = gw + 2 * m, h = gh + head + m + (q.box ? 30 * k : 0); Skin s = q.skin; ui.alpha = in;
        hud.spots.put(inv, new float[]{q.x, q.y, q.c});
        ui.rect(x + 6 * k, y + 8 * k, w, h, 0x60000000); ui.rect(x, y, w, h, s.shell);
        ui.rect(x, y, w, h * .5f, 0x0CFFFFFF); ui.rect(x, y, w, 2 * k, s.rim); ui.rect(x, y + h - 2 * k, w, 2 * k, Style.fade(s.rim, .45f)); ui.rect(x, y, 1.5f * k, h, Style.fade(s.rim, .7f)); ui.rect(x + w - 1.5f * k, y, 1.5f * k, h, Style.fade(s.rim, .55f));
        float a = 17 * k, b = 4 * k; for (int i = 0; i < 4; i++) { boolean r = i % 2 == 1, d = i > 1; float cx = r ? x + w - a + 2 * k : x - 2 * k, cy = d ? y + h - a + 2 * k : y - 2 * k; ui.rect(cx, d ? cy + a - b : cy, a, b, s.rim); ui.rect(r ? cx + a - b : cx, cy, b, a, s.rim); }
        for (int i = 0; i < 2; i++) { float lx = x + w * (i == 0 ? .22f : .78f) - 13 * k; ui.rect(lx, y + h - 4 * k, 26 * k, 8 * k, 0xFF0B0E12); ui.rect(lx + 1, y + h - 3 * k, 26 * k - 2, 5 * k, s.rim); ui.rect(lx + 10 * k, y + h - 3 * k, 6 * k, 5 * k, 0xFF30363D); }
        Container c = box(); boolean theirs = q.box && c != null && c.isTheft(g.player); float tw = Cue.line(ui, ui.menu, q.name, q.x + 2 * k, y + 9 * k, z(16), gw * .5f, Cue.TEXT);
        String full = (inv.size() - inv.freeSlots()) + " / " + inv.size(); ui.text(ui.body, theirs ? "Stealing" : full, q.x + tw + 14 * k, y + 11 * k, z(13), theirs ? Cue.RED : inv.freeSlots() == 0 ? Cue.AMBER : Cue.MUTED);
        float bw = 52 * k; if (!q.box) { if (button("Sort", q.x + gw - bw, y + 6 * k, bw, held == null)) tidy(q); }
        else if (c != null) { float by = q.y + gh + 5 * k, bx = q.x, air = 9 * k, aw = Math.min(78 * k, (gw - 2 * air) / 3); boolean pocket = c.kind.equals("pockets");
            if (!pocket) { if (button("Take all", bx, by, aw, held == null && (!inv.isEmpty() || c instanceof rpg.objects.Corpse cp && !cp.worn(g).isEmpty()))) all(q); bx += aw + air; }
            if (!theirs && !pocket && !(c instanceof rpg.objects.Corpse)) { if (button("Store all", bx, by, aw, held == null && g.player.grids().stream().anyMatch(v -> !v.isEmpty()))) stow(); bx += aw + air; if (button("Sort", bx, by, aw, held == null)) tidy(q); }
            if (c instanceof rpg.objects.Corpse cp) body(cp, q, by + 40 * k); }
        ui.rect(q.x - 2 * k, q.y - 2 * k, gw + 4 * k, gh + 4 * k, 0xFF05070A);
        for (int j = 0; j < inv.h; j++) for (int i = 0; i < inv.w; i++) { float cx = q.x + i * q.c, cy = q.y + j * q.c; ui.rect(cx, cy, q.c, q.c, s.line); ui.rect(cx + 1, cy + 1, q.c - 2, q.c - 2, s.felt); ui.rect(cx + 1, cy + 1, q.c - 2, 2 * k, 0x38000000);
            int e = inv.at(i, j); if (e < 0 || held != null) spots.add(new Spot(q, i, j, -1, null, cx, cy, q.c, q.c)); }
        if (held == null) for (int e = 0; e < inv.size(); e++) { ItemStack o = inv.get(e); if (o != null) spots.add(new Spot(q, inv.x(e), inv.y(e), e, null, q.x + inv.x(e) * q.c, q.y + inv.y(e) * q.c, Inventory.fw(o.footprint(), inv.turned(e)) * q.c, Inventory.fh(o.footprint(), inv.turned(e)) * q.c)); }
        ui.alpha = 1;
    }
    /** What they still got on. Click it and it's yours. */
    private void body(rpg.objects.Corpse c, Pane q, float y) {
        var n = c.npc(g); var on = c.worn(g); if (n == null || on.isEmpty()) return; float s = 46 * k, x = q.x - 9 * k; ui.rect(x, y, on.size() * (s + 5 * k) + 13 * k, s + 32 * k, Cue.INK); ui.text(ui.menu, "Wearing", x + 9 * k, y + 4 * k, z(13), Cue.TEXT); x += 9 * k; y += 24 * k;
        for (Slot at : on) { ItemStack st = n.eq.get(at); if (st == null) continue; ui.rect(x, y, s, s, 0xFF3D4D5E); hud.itemIcon(ui, st, x + 3 * k, y + 3 * k, s - 6 * k, s - 6 * k, 1, false, false); if (ui.hover(x, y, s, s)) ui.border(x, y, s, s, 2, Cue.BLUE); spots.add(new Spot(null, 0, 0, -1, new Wear("body:" + at.name(), "Wearing", null, st, false, ""), x, y, s, s)); x += s + 5 * k; }
    }
    private static boolean theirs(Spot q) { return q != null && q.wear != null && q.wear.id.startsWith("body:"); }
    private void strip(Spot q) { Result r = g.interact.request(g.player, box(), "takeworn:" + q.wear.id.substring(5)); if (r.rejected()) no(r.reason() == null ? "No room" : r.reason()); else hud.sound("UI_Trading_ItemSelect", .4f); }
    /** Everything you carryin' goes in, as far as it fits. */
    private void stow() {
        int in = 0; String why = null; for (Pane q : List.copyOf(panes)) if (!q.box) for (int i = 0; i < q.inv.size(); i++) { ItemStack s = q.inv.get(i); if (s == null) continue; Container b = box(); String no; if (b instanceof StorageBox x) no = g.city.storage.put(g.player, q.inv, i, s.amount, x); else { Result r = g.interact.request(g.player, b, "deposit:" + g.player.grids().indexOf(q.inv) + ":" + i); no = r.rejected() ? r.reason() == null ? "No room" : r.reason() : null; } if (no == null) in++; else why = no; }
        if (why != null) no(in == 0 ? why : "Not everything fits"); else hud.sound("place_inventory", .45f);
    }
    private boolean button(String label, float x, float y, float w, boolean live) { float h = 24 * k; at.put(label, new float[]{x + w / 2, y + h / 2}); boolean hot = live && ui.hover(x, y, w, h); ui.rect(x, y, w, h, hot ? 0xFF35495F : 0xC0121A24); ui.border(x, y, w, h, 1, hot ? Cue.BLUE : 0x40FFFFFF); float s = z(13); ui.flatCentered(ui.menu, label, x + w / 2, y + (h - s * 1.25f) / 2, s, live ? Cue.TEXT : Cue.OFF); return live && ui.clicked(x, y, w, h); }
    /** What colour the felt goes under it. */
    static int plate(ItemDef d) { return switch (d.category()) { case WEAPON -> 0x6A4C6E94; case ARMOR -> 0x6A3B7470; case CONSUMABLE -> 0x6A3F7A4A; case TOOL -> 0x6A8A7038; case CONTAINER -> 0x6A6C5890; case CURRENCY -> 0x6A4F8A50; default -> 0x60576675; }; }
    private void things(Pane q) {
        Inventory inv = q.inv; ui.alpha = in;
        for (int e = 0; e < inv.size(); e++) {
            ItemStack s = inv.get(e); if (s == null) continue; boolean r = inv.turned(e); float x = q.x + inv.x(e) * q.c, y = q.y + inv.y(e) * q.c, w = Inventory.fw(s.footprint(), r) * q.c, h = Inventory.fh(s.footprint(), r) * q.c;
            boolean mine = held != null && held.from == inv && held.slot == e, gone = mine && held.n >= s.amount, hot = held == null && on != null && on.stack() == s; float lit = gone ? .28f : 1, pop = s == landed ? Nameplate.kick(hud.now - landedAt, false) : 0;
            ui.rect(x + 1, y + 1, w - 2, h - 2, Style.fade(plate(s.def) | 0xFF000000, lit * .5f)); ui.rect(x + 1, y + 1, w - 2, 2 * k, Style.fade(0x40FFFFFF, lit)); if (hot) ui.rect(x + 1, y + 1, w - 2, h - 2, 0x26FFFFFF);
            float gr = pop * 5 * k - 3 * k; hud.itemIcon(ui, s, x - gr, y - gr, w + 2 * gr, h + 2 * gr, lit, r, false);
            ui.border(x + 1, y + 1, w - 2, h - 2, hot ? 2 : 1, hot ? Cue.BLUE : s.stolen ? Cue.RED : Style.fade(0x50FFFFFF, lit)); if (s.stolen) ui.tri(x + w - 13 * k, y + 1, x + w - 1, y + 1, x + w - 1, y + 13 * k, Cue.RED);
            int n = s.amount - (mine && !gone ? held.n : 0); if (n > 1 || CityItems.firearm(s.def)) { String a = CityItems.firearm(s.def) ? String.valueOf(s.charges) : Hud.amount(n); float zz = z(13), aw = ui.width(ui.menu, a, zz) + 8 * k; ui.rect(x + w - aw - 2, y + h - 19 * k, aw, 17 * k, 0xD0090D12); ui.text(ui.menu, a, x + w - aw + 2 * k, y + h - 18 * k, zz, Cue.TEXT); }
            // Chris: David, how good it is, in the corner: R, S, F, P. Otherwise you're hovering over eleven bags of weed like it's a wine list
            if (dark.econ.Drug.of(s.def) != null) { var gd = dark.econ.Drug.grade(s); ui.rect(x + 2, y + h - 19 * k, 14 * k, 17 * k, Style.fade(0xD0090D12, lit)); ui.text(ui.menu, gd.title.substring(0, 1), x + 5 * k, y + h - 18 * k, z(13), Style.fade(gd.color | 0xFF000000, lit)); }
            for (int i = 0; i < dark.Hotbar.SLOTS; i++) if (g.city.hotbar.get(i) == s) { ui.rect(x + 2, y + 2, 15 * k, 16 * k, 0xD0090D12); ui.text(ui.menu, String.valueOf(i + 1), x + 6 * k, y + 2 * k, z(12), Cue.BLUE); }
        }
        ui.alpha = 1;
    }

    // ------------------------------------------------------------------ pointin'
    private void point(Spot was) {
        if (!keyed) { for (Spot s : spots) if (ui.hover(s.x, s.y, s.w, s.h)) on = s; }
        else { Spot now = null; for (Spot s : spots) if (s.same(was) || held != null && was != null && was.pane != null && s.pane != null && s.pane.inv == was.pane.inv && s.cx == was.cx && s.cy == was.cy) now = s;
            if (now == null && was != null) for (Spot s : spots) if (now == null || off(s, was) < off(now, was)) now = s;
            if (now == null) for (Spot s : spots) if (s.pane != null) { now = s; break; }
            if ((dx != 0 || dy != 0) && now != null && was != null) { Spot best = null; float far = 1e9f; for (Spot s : spots) { if (s == now) continue; float ax = s.x + s.w / 2 - now.x - now.w / 2, ay = s.y + s.h / 2 - now.y - now.h / 2, al = dx != 0 ? ax * dx : ay * dy, ac = Math.abs(dx != 0 ? ay : ax); if (al < 6) continue; float d = al + ac * 2.4f; if (d < far) { far = d; best = s; } } if (best != null) now = best; }
            on = now; }
        if (on != null && !on.same(was) && held == null && on.stack() != null) hud.sound("list_hover", .14f);
    }
    private static float off(Spot a, Spot b) { return Math.abs(a.x + a.w / 2 - b.x - b.w / 2) + Math.abs(a.y + a.h / 2 - b.y - b.h / 2); }

    // ------------------------------------------------------------------ doin'
    private void act() {
        if (hud.menuOpen()) return; ItemStack s = on == null ? null : on.stack(); boolean spinTurn = turn || hud.rotate;
        if (held != null) {
            if (held.wear == null && held.from.get(held.slot) != held.s || held.wear != null && worn().stream().noneMatch(q -> q.s == held.s)) { letGo(); return; }
            if (spinTurn) { held.turned = !held.turned; hud.sound("inventory_moveitem", .25f); }
            if (back || ui.rclick && !ui.consumed) { ui.consumed = true; letGo(); hud.sound("UIbutton2", .2f); return; }
            if (!held.drag && ui.click && !ui.consumed && hud.now - pickedAt < .32 && Math.hypot(mx - px, my - py) < 6 && picked != null) { ui.consumed = true; Spot p = picked; letGo(); quick(p); return; }
            if (held.drag ? ui.released : ok || ui.click && !ui.consumed) { ui.consumed = true; put(); } return;
        }
        if (sort) { tidy(on != null && on.pane != null ? on.pane : panes.get(0)); return; }
        if (ui.click && !ui.consumed && s != null && !keyed && !theirs(on)) { ui.consumed = true; pressed = on; px = mx; py = my; if (hud.shift) { pressed = null; quick(on); return; } }
        if (pressed != null) { ItemStack was = pressed.stack(); if (was == null) pressed = null; else if (ui.down && Math.hypot(mx - px, my - py) > 5) { lift(pressed, was.amount, true); pressed = null; return; } else if (ui.released) { lift(pressed, was.amount, false); picked = pressed; pickedAt = hud.now; pressed = null; return; } }
        if (s == null) return;
        if (theirs(on)) { if (ui.click || ui.rclick || ok || quick || use) { ui.consumed = true; strip(on); } return; }
        if (ui.rclick && !ui.consumed) { ui.consumed = true; if (box() != null && on.wear == null) quick(on); else menu(on); return; }
        if (ok) lift(on, s.amount, false); else if (split) { if (s.amount < 2) no("Just one"); else lift(on, s.amount / 2, false); } else if (quick) quick(on); else if (use) use(on); else if (drop) drop(on); else if (number >= 0) hot(number, s);
        else if (spinTurn && on.pane != null) { Inventory v = on.pane.inv; boolean r = !v.turned(on.slot); int[] at = null; for (int y = 0; y < v.h; y++) for (int x = 0; x < v.w; x++) if (v.fits(s.footprint(), x, y, r, on.slot) && (at == null || Math.hypot(x - v.x(on.slot), y - v.y(on.slot)) < Math.hypot(at[0] - v.x(on.slot), at[1] - v.y(on.slot)))) at = new int[]{x, y}; if (at != null && v.move(on.slot, at[0], at[1], r)) { hud.sound("inventory_moveitem", .3f); land(s); } else no("No room"); }
    }
    private void lift(Spot at, int n, boolean drag) { held = new Held(); held.s = at.stack(); held.n = n; held.drag = drag; held.wear = at.wear; if (at.pane != null) { held.from = at.pane.inv; held.slot = at.slot; held.box = at.pane.box; held.turned = at.pane.inv.turned(at.slot); } hud.sound("UI_Trading_ItemSelect", .35f); }
    /** Which cell its corner's over. By key it hangs off the cursor, by mouse you got it by the middle. */
    private int[] corner(Pane q) { int w = Inventory.fw(held.s.footprint(), held.turned), h = Inventory.fh(held.s.footprint(), held.turned); if (keyed) return new int[]{Math.max(0, Math.min(on.cx, q.inv.w - w)), Math.max(0, Math.min(on.cy, q.inv.h - h)), held.turned ? 1 : 0};
        return new int[]{Math.max(0, Math.min(Math.round((mx - q.x) / q.c - w / 2f), q.inv.w - w)), Math.max(0, Math.min(Math.round((my - q.y) / q.c - h / 2f), q.inv.h - h)), held.turned ? 1 : 0}; }
    private boolean fits(Wear q) { return held != null && !q.gun && q.slot != null && held.s.def.slot == q.slot && !CityItems.firearm(held.s.def); }
    /** Would it go there? Same answer the real move gives. */
    private boolean lands(Pane q, int[] at) {
        if (held.s.inner == q.inv || !q.inv.accepts(held.s) || CityItems.firearm(held.s.def) && !q.box) return false; int e = q.inv.at(at[0], at[1]); ItemStack there = e < 0 ? null : q.inv.get(e);
        if (there != null && there != held.s && there.def.stackable && there.sameKind(held.s)) return there.amount < Inventory.cap(there.def); int self = held.from == q.inv && held.n >= held.s.amount ? held.slot : -1;
        return q.inv.fits(held.s.footprint(), at[0], at[1], at[2] == 1, self) || held.wear == null && held.box == q.box && held.n >= held.s.amount && q.inv.only(held.s.footprint(), at[0], at[1], at[2] == 1) >= 0;
    }
    private void put() {
        Held d = held; held = null;
        if (on == null) { if (d.drag || ui.click) { float edge = leftEdge(); if (!d.box && mx < edge && mx > 240 * k) { ground(d); return; } } hud.sound("UIbutton2", .2f); return; }
        if (on.wear != null) { held = d; boolean can = fits(on.wear); held = null; if (!can) { no("Doesn't go there"); return; } if (d.box) { no("Pick it up first"); return; } if (d.from != null) say(g.items.equip(g.player, d.from, d.slot, on.wear.slot, g.state.newRequestId()), d.s); return; }
        held = d; int[] at = corner(on.pane); held = null; int under = on.pane.inv.at(at[0], at[1]); ItemStack pile = under < 0 ? null : on.pane.inv.get(under); if (pile != null && pile != d.s && d.s.def.stackable && pile.sameKind(d.s) && dark.econ.Drug.of(d.s.def) == null) { int left = Inventory.cap(d.s.def) - pile.amount; if (left <= 0) { no("Full"); return; } d.n = Math.min(d.n, left); }
        String why = move(d, on.pane, at); if (why != null) no(why); else { land(d.s); hud.sound("place_inventory", .45f); }
    }
    /** Every way a thing gets from here to there. Null: it's there. */
    private String move(Held d, Pane q, int[] at) {
        var p = g.player; Container b = box();
        if (d.wear != null) {
            if (d.wear.gun) { if (!q.box) return "Guns stay on you"; if (d.s == p.eq.get(Slot.MAIN)) return "Holster it first"; var h = g.city.loadout.holster().contents; int i = indexOf(h, d.s); return i < 0 ? "Gone" : b instanceof StorageBox s ? g.city.storage.put(p, h, i, 1, s, at) : "Use the gun locker"; }
            if (d.s.inner == q.inv) return "Can't go in itself"; if (q.box) return "Take it off first"; if (!q.inv.accepts(d.s)) return "Doesn't go in there"; if (p.cs.busy()) return "Busy";
            if (!q.inv.putAt(d.s, at[0], at[1], at[2] == 1)) return "No room"; p.eq.set(d.wear.slot, null); g.state.commit("Unequipped", p.id, 0, null, 0, d.s.def.name); return null;
        }
        if (d.box && !q.box) { if (b == null) return "Gone"; Result r = b.hand(g, p, d.slot, d.n, q.inv, at); return r.rejected() ? r.reason() == null ? "No room" : r.reason() : null; }
        if (!d.box && q.box) {
            if (b instanceof StorageBox s) return g.city.storage.put(p, d.from, d.slot, d.n, s, at); if (b == null) return "Gone"; if (d.n < d.s.amount) return "All of it";
            Result r = g.interact.request(p, b, "deposit:" + p.grids().indexOf(d.from) + ":" + d.slot + ":" + at[0] + ":" + at[1] + ":" + at[2]); return r.rejected() ? r.reason() : null;
        }
        return Inventory.shift(d.from, d.slot, d.n, q.inv, at);
    }
    private static int indexOf(Inventory v, ItemStack s) { for (int i = 0; i < v.size(); i++) if (v.get(i) == s) return i; return -1; }
    /** Straight over to the other side, wherever it fits. No box open: into a bag, or back out of it. */
    private void quick(Spot at) {
        ItemStack s = at.stack(); if (s == null) return; if (at.wear != null) { if (!at.wear.gun) use(at); else no("Holstered"); return; } Container b = box(); String why;
        if (at.pane.box) { Result r = b instanceof StorageBox x ? null : g.interact.request(g.player, b, "take:" + at.slot); why = b instanceof StorageBox x ? g.city.storage.take(g.player, x, at.slot, s.amount) : r.rejected() ? r.reason() : null; }
        else if (b != null) { Result r = b instanceof StorageBox ? null : g.interact.request(g.player, b, "deposit:" + g.player.grids().indexOf(at.pane.inv) + ":" + at.slot); why = b instanceof StorageBox x ? g.city.storage.put(g.player, at.pane.inv, at.slot, s.amount, x) : r.rejected() ? r.reason() : null; }
        else { why = "No bag"; for (Pane q : panes) if (q.inv != at.pane.inv && (why = Inventory.shift(at.pane.inv, at.slot, s.amount, q.inv, null)) == null) break; }
        if (why != null) no(why); else hud.sound("UI_Trading_ItemSelect", .4f);
    }
    private void all(Pane q) { int got = 0; String why = null; for (int i = 0; i < q.inv.size(); i++) if (q.inv.get(i) != null) { int n = q.inv.get(i).amount; Container b = box(); if (b == null) return; String no; if (b instanceof StorageBox s) no = g.city.storage.take(g.player, s, i, n); else { Result r = g.interact.request(g.player, b, "take:" + i); no = r.rejected() ? r.reason() : null; } if (no == null) got++; else why = no; } if (box() instanceof rpg.objects.Corpse cp) for (Slot at : List.copyOf(cp.worn(g))) { Result r = g.interact.request(g.player, cp, "takeworn:" + at.name()); if (r.rejected()) why = r.reason() == null ? "No room" : r.reason(); else got++; } if (why != null) no(got == 0 ? why : "Not everything fits"); else hud.sound("UI_Trading_ItemSelect", .45f); }
    private void tidy(Pane q) { if (q.box && box() != null && box().isTheft(g.player)) return; if (q.inv.sort()) hud.sound("inventory_moveitem", .4f); else no("Too full"); }
    private void use(Spot at) {
        ItemStack s = at.stack(); if (s == null) return; if (at.wear != null) { if (at.wear.gun) no("Use the wheel"); else say(g.items.unequip(g.player, at.wear.slot), s); return; } if (at.pane.box) { quick(at); return; }
        Option o = first(at); if (o == null) no("Nothing to do with it"); else if (!o.enabled()) no(o.reason()); else say(g.items.perform(g.player, at.pane.inv, at.slot, o.id()), s);
    }
    private Option first(Spot at) { for (Option o : g.items.options(g.player, at.pane.inv, at.slot)) if (!o.id().equals("drop") && !o.id().equals("examine")) return o; return null; }
    private void drop(Spot at) { ItemStack s = at.stack(); if (s == null) return; if (at.wear != null) { if (at.wear.gun) no("Use the wheel"); else say(g.items.dropEquipped(g.player, at.wear.slot), s); } else if (at.pane.box) no("Not yours yet"); else say(g.items.perform(g.player, at.pane.inv, at.slot, "drop"), s); }
    /** Let go of it over nothin': that's the floor. */
    private void ground(Held d) {
        var p = g.player; if (d.wear != null) { if (d.wear.gun) no("Use the wheel"); else say(g.items.dropEquipped(p, d.wear.slot), d.s); return; }
        if (d.n >= d.s.amount) { say(g.items.perform(p, d.from, d.slot, "drop"), d.s); return; } ItemStack some = d.from.take(d.slot, d.n); float fx = p.x - (float) Math.sin(p.yaw) * .7f, fz = p.z - (float) Math.cos(p.yaw) * .7f; g.objects.drop(some, fx, g.vox.groundY(fx, p.y + 1, fz) + .05f, fz); g.state.commit("ItemDropped", p.id, 0, rpg.world.Places.jurisdiction(p.x, p.z), 0, some.toString()); hud.sound("UI_windowclose", .25f);
    }
    private void hot(int i, ItemStack s) { String why = g.city.hotbar.assign(i, s); if (why != null) no(why); else hud.sound("UI_select", .35f); }
    private void menu(Spot at) {
        ItemStack s = at.stack(); List<Hud.MenuItem> l = new ArrayList<>(); if (at.wear != null) { if (at.wear.gun) return; l.add(new Hud.MenuItem("Take off", true, null, () -> use(at))); l.add(new Hud.MenuItem("Drop", true, null, () -> drop(at))); }
        else if (at.pane.box) { l.add(new Hud.MenuItem("Take", true, null, () -> quick(at))); if (s.amount > 1) l.add(new Hud.MenuItem("Split", true, null, () -> lift(at, s.amount / 2, false))); }
        else { if (box() != null) l.add(new Hud.MenuItem("Store", true, null, () -> quick(at))); for (Option o : g.items.options(g.player, at.pane.inv, at.slot)) if (!o.id().equals("examine")) l.add(new Hud.MenuItem(o.label(), o.enabled(), o.reason(), () -> say(g.items.perform(g.player, at.pane.inv, at.slot, o.id()), s))); if (s.amount > 1) l.add(new Hud.MenuItem("Split", true, null, () -> lift(at, s.amount / 2, false))); String no = g.city.hotbar.refusal(s); l.add(new Hud.MenuItem("Hotbar", no == null, no, () -> { String why = g.city.hotbar.assignFirstFree(s); if (why != null) no(why); })); }
        hud.openMenu(s.def.name, mx, my, l);
    }
    private void say(Result r, ItemStack s) { if (r.rejected()) { if (r.reason() != null) no(r.reason()); } else { land(s); hud.sound("UI_select", .35f); } }
    private void land(ItemStack s) { landed = s; landedAt = hud.now; }
    private void no(String why) { bad = why; badAt = hud.now; hud.sound("menu_error", .35f); }

    // ------------------------------------------------------------------ what it is, what you can do with it
    private void info(int w, int h) {
        float x = panes.get(0).x - 9 * k, y = h - 122 * k, iw = w - 31 * k - ownX + 9 * k, ih = 88 * k; ui.alpha = in; ItemStack s = held != null ? held.s : on == null ? null : on.stack(); boolean theft = held == null && on != null && on.pane != null && on.pane.box && box() != null && box().isTheft(g.player);
        Cue.slab(ui, x, y, iw, ih, hud.now - badAt < 1.6 ? Cue.RED : s != null && s.stolen || theft ? Cue.RED : Cue.BLUE); float tx = x + 18 * k;
        if (hud.now - badAt < 1.6) { Cue.no(ui, tx + 9 * k, y + 22 * k, 9 * k, Cue.RED); ui.text(ui.menu, bad, tx + 28 * k, y + 11 * k, z(18), Cue.TEXT); }
        else if (s != null) {
            float nw = Cue.line(ui, ui.menu, s.def.name + (held != null && held.n < s.amount ? "  " + held.n : s.amount > 1 ? "  x" + s.amount : ""), tx, y + 9 * k, z(19), iw * .42f, Cue.TEXT); var f = s.footprint(); String facts = f.gw + "x" + f.gh + (dark.econ.Drug.of(s.def) != null ? "   " + dark.econ.Drug.grade(s) + "   " + (dark.econ.Drug.loose(s) ? "loose" : "sealed") : "") + (s.def.value > 0 ? "   $" + String.format("%,d", s.value()) : "") + (CityItems.firearm(s.def) ? "   " + s.charges + " loaded" : "") + (s.inner != null ? "   " + s.inner.freeSlots() + " of " + s.inner.size() + " free" : "") + (s.def.heal > 0 ? "   +" + Math.round(s.def.heal) + " health" : ""); ui.text(ui.body, facts, tx + nw + 16 * k, y + 13 * k, z(13), Cue.MUTED);
            String who = s.stolen ? "Stolen from " + g.victims(s) : theft ? "Belongs to " + g.nameOf(s.owner != 0 ? s.owner : box().owner) : s.owner != 0 && s.owner != g.player.id ? "Belongs to " + g.nameOf(s.owner) : null; Cue.line(ui, ui.body, who != null ? who : s.def.examine == null ? "" : s.def.examine, tx, y + 34 * k, z(13), iw - 36 * k, who != null ? Cue.RED : 0xFFC5CFDA);
        } else { if (box() != null) { mouse(tx, y + 10 * k, 24 * k, true); ui.text(ui.menu, "Right click moves it across", tx + 24 * k, y + 13 * k, z(15), Cue.TEXT); } else ui.text(ui.body, "Drag to move", tx, y + 13 * k, z(15), Cue.MUTED); }
        float kx = tx, ky = y + 58 * k; if (held != null) { kx = key(Preferences.Action.CONFIRM, "Place", kx, ky); kx = key(Preferences.Action.ROTATE, "Turn", kx, ky); key(Preferences.Action.BACKSPACE, "Cancel", kx, ky); }
        else if (theirs(on)) { if (keyed) key(Preferences.Action.CONFIRM, "Take", kx, ky); else click(false, "Take", kx, ky); }
        else if (s != null) { boolean b = on.pane != null && on.pane.box, wear = on.wear != null; if (!(wear && on.wear.gun)) { kx = keyed ? key(Preferences.Action.CONFIRM, "Move", kx, ky) : click(false, "Move", kx, ky); Option o = wear || b ? null : first(on); String u = wear ? "Take off" : b ? null : o == null || !o.enabled() ? null : o.label(); if (u != null) kx = key(Preferences.Action.NEGATIVE, u, kx, ky); if (!wear) { String over = b ? "Take" : box() != null ? "Store" : panes.size() > 1 ? "Swap bag" : null; kx = keyed || box() == null ? key(Preferences.Action.WEAPON_WHEEL, over, kx, ky) : click(true, over, kx, ky); if (s.footprint().gw != s.footprint().gh) kx = key(Preferences.Action.ROTATE, "Turn", kx, ky); if (s.amount > 1) kx = key(Preferences.Action.SHEATHE, "Split", kx, ky); } if (!b) key(Preferences.Action.SPECIAL, "Drop", kx, ky); } }
        else { if (box() == null || !box().isTheft(g.player)) kx = key(Preferences.Action.FOCUS, "Sort", kx, ky); key(Preferences.Action.INVENTORY, "Close", kx, ky); }
        ui.alpha = 1;
    }
    private float click(boolean right, String what, float x, float y) { mouse(x, y, 21 * k, right); x += 20 * k; ui.text(ui.body, what, x, y + 2 * k, z(13), Cue.TEXT); return x + ui.width(ui.body, what, z(13)) + 14 * k; }
    private void mouse(float x, float y, float h, boolean right) { float w = h * .66f; ui.rect(x + 1, y, w - 2, h, 0xFFE9EDF2); ui.rect(x, y + 1, w, h - 2, 0xFFE9EDF2); ui.rect(right ? x + w / 2 : x + 1, y + 1, w / 2 - 1, h * .42f, 0xFF2F7FD0); ui.rect(x + w / 2 - .5f, y + 1, 1, h * .42f, 0xFF39424E); ui.rect(x + 1, y + 1 + h * .42f, w - 2, 1, 0xFF39424E); }
    private float key(Preferences.Action a, String what, float x, float y) { if (what == null) return x; float s = 21 * k; x += dark.ui.KeyGlyphs.draw(ui, hud.settings.values.label(a), x, y, s, in, true) + 6 * k; ui.text(ui.body, what, x, y + 2 * k, z(13), Cue.TEXT); return x + ui.width(ui.body, what, z(13)) + 14 * k; }
    /** Somethin' in your hand: green where it goes, red where it don't. */
    private void hand() {
        if (held == null) { if (keyed && on != null) ui.border(on.x - 1, on.y - 1, on.w + 2, on.h + 2, 2, Cue.BLUE); return; }
        int fw = Inventory.fw(held.s.footprint(), held.turned), fh = Inventory.fh(held.s.footprint(), held.turned); float c = panes.get(0).c, x = mx - fw * c / 2, y = my - fh * c / 2; if (on != null && on.pane != null) { Pane q = on.pane; c = q.c; int[] at = corner(q); boolean good = lands(q, at); float gx = q.x + at[0] * c, gy = q.y + at[1] * c; ui.rect(gx, gy, fw * c, fh * c, good ? 0x607FD69A : 0x60FF6A5C); ui.border(gx, gy, fw * c, fh * c, 2, good ? Cue.GREEN : Cue.RED); if (keyed) { x = gx; y = gy - 5 * k; } else { x = mx - fw * c / 2; y = my - fh * c / 2; } } else if (keyed && on != null) { x = on.x; y = on.y; }
        hud.itemIcon(ui, held.s, x + 7 * k, y + 9 * k, fw * c - 6 * k, fh * c - 6 * k, .22f, held.turned, false); hud.itemIcon(ui, held.s, x + 3 * k, y + 3 * k, fw * c - 6 * k, fh * c - 6 * k, .96f, held.turned, false);
    }
}
