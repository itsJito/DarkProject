package dark.ui;

import dark.item.CityItems;
import dark.item.Guns;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.render.GunModels;
import rpg.render.ItemModels;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * The Gunstore's screen (GDD 7.4): Buy (every model, grouped by its class, with its handling and its class's attachment
 * table), Ammunition (and supplies), Modify (one owned gun at a time: its optic, muzzle and laser slots, and the paid
 * upgrade) and Finish (two colours and a camouflage). Selecting an option previews it for free - the gun drawn with it
 * and its statistics against the gun as it is - and nothing changes until the purchase is confirmed.
 */
public final class GunstoreScreen extends ShopFrame {
    static final String[] TABS = {"Buy guns", "Ammo and gear", "Modify", "Finish", "Range"};
    /** The owned gun being modified (Modify and Finish). */
    public ItemStack gun;

    public GunstoreScreen(Rpg g) { super(g, "Gunstore"); }

    @Override protected String[] tabs() { return TABS; }
    @Override protected int accent() { return 0xFFE8A43C; }
    @Override protected String kicker() { return "Firearms dealer"; }
    @Override protected String subtitle() {
        return "Licensed sales. Carry two sidearms and two longarms; the rest wait in your Gunstore Locker. Prices before 3% sales tax; $"
                + String.format("%,d", city.money.threshold) + " and up with tax is paid from Checking.";
    }
    @Override public boolean closed() {
        var p = dark.world.DevCity.placeOrNull("gunstore");
        return p != null && !p.inside(g.player.x, g.player.z) && Math.hypot(g.player.x - p.cx(), g.player.z - p.cz()) > 14;
    }
    @Override public boolean escape() { if ((tab == 2 || tab == 3) && gun != null) { gun = null; selected = null; return true; } return false; }

    dark.econ.Stores.Store store() { return city.stores.get("gunstore"); }

    @Override protected List<Row> rows() {
        List<Row> l = new ArrayList<>();
        var s = store();
        switch (tab) {
            case 0 -> {
                for (Guns.GunClass c : Guns.GunClass.values()) {
                    l.add(Row.header(c.label + "  /  " + (c.carry == CityItems.Gun.HANDGUN ? "sidearm" : "longarm")));
                    for (Guns.Model m : Guns.MODELS.values()) if (m.cls() == c) {
                        var line = s.line(m.id());
                        int qty = line == null ? 0 : line.qty;
                        l.add(new Row(m.id(), m.name(), qty > 0 ? "$" + String.format("%,d", line.price) : "Sold out", false, qty > 0, qty > 0 ? Style.DIM : Style.BAD, m.icon()));
                    }
                }
            }
            case 1 -> {
                l.add(Row.header("Ammunition (one box fills a magazine)"));
                for (String sku : new String[]{"pistol_ammo", "magnum_ammo", "shotgun_shells", "rifle_ammo"}) line(l, s, sku);
                l.add(Row.header("Attachments"));
                for (Guns.Part p : Guns.PARTS.values()) line(l, s, "att_" + p.id());
                l.add(Row.header("Melee and explosives"));
                for (String sku : new String[]{"knife", "bat", "pool_cue", "axe", "grenade", "sticky_bomb"}) line(l, s, sku);
                l.add(Row.header("Supplies"));
                line(l, s, "stash_bag");
            }
            case 4 -> {
                l.add(Row.header("The range behind the shop"));
                l.add(new Row("range", "Range training", "$" + dark.combat.RangeTraining.PRICE, false, true, Style.DIM, "weapon_pistol"));
            }
            default -> {
                if (gun == null) {
                    l.add(Row.header("Your guns (carried and in your locker)"));
                    List<ItemStack> mine = city.gunsmith.accessible();
                    for (int i = 0; i < mine.size(); i++) { ItemStack st = mine.get(i); Guns.Model m = Guns.model(st.def); l.add(new Row("gun" + i, st.def.name, m.cls().label, false, true, Style.DIM, m.icon())); }
                    if (mine.isEmpty()) l.add(new Row("none", "You don't own a gun you can reach here", "", false, false, Style.DIM, null));
                } else if (tab == 2) {
                    Guns.Model m = Guns.model(gun.def);
                    for (String slot : new String[]{"optic", "muzzle", "laser"}) {
                        l.add(Row.header(slot.equals("optic") ? "Optic" : slot.equals("muzzle") ? "Muzzle" : "Laser"));
                        String fitted = Guns.mod(gun, slot);
                        l.add(new Row(slot + ":none", fitted == null ? "Nothing fitted" : "Remove", fitted == null ? "Fitted" : "Free", false, true, fitted == null ? Style.GOOD : Style.DIM, null));
                        for (Guns.Part p : Guns.PARTS.values()) if (p.slot().equals(slot)) {
                            boolean ok = Guns.compatible(m, p), own = g.player.has(Guns.partItem(p.id()), 1);
                            String right = !ok ? "Not compatible" : p.id().equals(fitted) ? "Fitted" : "$" + city.gunsmith.fitPrice(p, own) + (own ? " (yours)" : "");
                            l.add(new Row(slot + ":" + p.id(), p.name(), right, false, ok, !ok ? Style.FAINT : p.id().equals(fitted) ? Style.GOOD : Style.DIM, null));
                        }
                    }
                    l.add(Row.header("Upgrade"));
                    int lv = Guns.upgrade(gun);
                    for (int k = 1; k <= Guns.UPGRADE_MAX; k++)
                        l.add(new Row("upgrade:" + k, Guns.UPGRADE_NAME + " " + k, lv >= k ? "Done" : "$" + Guns.UPGRADE_PRICE[k], false, lv == k - 1 || lv >= k, lv >= k ? Style.GOOD : Style.DIM, null));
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
        l.add(new Row(sku, d.name + (have > 0 ? "  (" + have + " carried)" : ""), line == null ? "Not stocked" : qty > 0 ? "$" + line.price : "Sold out", false, qty > 0, qty > 0 ? Style.DIM : Style.BAD, null));
    }

    @Override protected void preview(Ui2D ui, float x, float y, float w, float h, Row r) {
        float px = x + 28, pw = w - 56;
        if (tab == 0) {
            Guns.Model m = Guns.model(r.key());
            gunPreview(ui, m, Map.of(), px, y + 24, pw, 190);
            float yy = y + 230;
            ui.text(ui.mission, m.name(), px, yy, 28, Style.TEXT); yy += 38;
            ui.text(ui.body, Guns.maker(m) + "  /  " + m.cls().label + "  /  " + (m.cls().carry == CityItems.Gun.HANDGUN ? "Sidearm (concealed)" : "Longarm (carried visibly)") + "  /  " + modeName(m), px, yy, 15, accent()); yy += 28;
            yy += Math.max(22, ui.wrap(m.examine(), px, yy, pw, 15, Style.DIM)) + 14;
            yy = stats(ui, m, null, null, px, yy, Math.min(560, pw));
            yy += 10;
            ui.text(ui.body, "Ammunition: " + m.ammo().name + "  /  Reload: " + reloadName(m), px, yy, 14, Style.DIM); yy += 22;
            ui.text(ui.body, "Fits: " + Guns.compatibility(m.cls()), px, yy, 14, Style.DIM);
            return;
        }
        if (tab == 1) {
            ItemDef d = rpg.item.Items.find(r.key());
            if (d == null) return;
            ui.text(ui.mission, d.name, px, y + 28, 28, Style.TEXT);
            ui.wrap(d.examine == null ? "" : d.examine, px, y + 72, pw, 15, Style.DIM);
            var line = store().line(r.key());
            if (line != null) ui.text(ui.body, line.qty + " in stock", px, y + 140, 15, Style.FAINT);
            return;
        }
        if (tab == 4) {
            var rt = city.range;
            ui.text(ui.mission, "Range training", px, y + 28, 28, Style.TEXT);
            float yy = y + 72;
            yy += ui.wrap("Put " + dark.combat.RangeTraining.HITS + " rounds into the target at the end of the lane within " + (int) dark.combat.RangeTraining.TIME
                    + " seconds, with a gun of your own. Hits nearer the centre score more. Passing the first time teaches you Focus: hold it in a fight to slow the world around you while you aim.", px, yy, pw, 15, Style.DIM) + 18;
            ui.text(ui.body, "Focus: " + (city.focus.unlocked ? "learned" : "not learned yet"), px, yy, 15, city.focus.unlocked ? Style.GOOD : Style.WARN); yy += 26;
            ui.text(ui.body, "Best score: " + rt.best + "    Sessions passed: " + rt.passes, px, yy, 15, Style.DIM); yy += 26;
            if (!rt.lastResult.isEmpty()) ui.text(ui.body, rt.lastResult, px, yy, 15, Style.FAINT);
            return;
        }
        if (gun == null) {
            ItemStack st = gunAt(r.key());
            if (st == null) { ui.wrap("Buy a gun on the first tab, or fetch one from your locker. Only guns registered to you can be modified.", px, y + 28, pw, 15, Style.DIM); return; }
            Guns.Model m = Guns.model(st.def);
            gunPreview(ui, m, st.mods == null ? Map.of() : st.mods, px, y + 24, pw, 190);
            ui.text(ui.mission, st.def.name, px, y + 230, 28, Style.TEXT);
            ui.right(ui.body, Guns.maker(m), px + pw, y + 240, 15, Style.DIM);
            ui.text(ui.body, fittedLine(st), px, y + 270, 15, Style.DIM);
            ui.text(ui.body, "Choose " + (tab == 2 ? "Modify" : "Refinish") + " to work on this gun.", px, y + 296, 15, Style.FAINT);
            return;
        }
        // a free preview: the gun with the selected option, its stats against the gun as it is
        Guns.Model m = Guns.model(gun.def);
        Map<String, String> mods = new TreeMap<>(gun.mods == null ? Map.of() : gun.mods);
        String[] k = r.key().split(":");
        if (k[0].equals("finish")) { if (k[1].equals("factory")) mods.remove("finish"); else mods.put("finish", k[1]); }
        else if (k[0].equals("upgrade")) mods.put("upgrade", k[1]);
        else if (k[1].equals("none")) mods.remove(k[0]);
        else if (Guns.compatible(m, Guns.PARTS.get(k[1]))) mods.put(k[0], k[1]);
        gunPreview(ui, m, mods, px, y + 24, pw, 190);
        float yy = y + 230;
        ui.text(ui.mission, gun.def.name, px, yy, 28, Style.TEXT); yy += 38;
        if (k[0].equals("finish")) ui.text(ui.body, Guns.finish(k[1]).name() + (Guns.finish(k[1]).camo() ? " (camouflage pattern)" : ""), px, yy, 15, accent());
        else if (k[0].equals("upgrade")) ui.text(ui.body, Guns.UPGRADE_NAME + " " + k[1] + ": +8% damage, +10% range, -12% spread a level", px, yy, 15, accent());
        else if (!k[1].equals("none")) { Guns.Part p = Guns.PARTS.get(k[1]); ui.text(ui.body, p.effect() + (Guns.compatible(m, p) ? "" : " - not compatible with this gun"), px, yy, 15, Guns.compatible(m, p) ? accent() : Style.BAD); }
        yy += 34;
        ItemStack after = gun.copy(1); after.mods = mods.isEmpty() ? null : mods;
        stats(ui, m, gun, after, px, yy, Math.min(560, pw));
    }

    private float stats(Ui2D ui, Guns.Model m, ItemStack now, ItemStack after, float x, float y, float w) {
        float dmgNow = now == null ? m.damage() * m.pellets() : Guns.damage(now) * m.pellets(), dmgAfter = after == null ? dmgNow : Guns.damage(after) * m.pellets();
        float rNow = now == null ? m.range() : Guns.range(now), rAfter = after == null ? rNow : Guns.range(after);
        float aNow = now == null ? Guns.spreadOf(m, Map.of(), true) : Guns.spread(now, true), aAfter = after == null ? aNow : Guns.spread(after, true);
        stat(ui, "Damage", x, y, w, dmgNow / 8f, dmgAfter / 8f); y += 26;
        stat(ui, "Range", x, y, w, rNow / 150f, rAfter / 150f); y += 26;
        stat(ui, "Fire rate", x, y, w, (float) (1 - Math.log10(m.interval() * 10) / 1.3), (float) (1 - Math.log10(m.interval() * 10) / 1.3)); y += 26;
        stat(ui, "Accuracy", x, y, w, 1 - aNow / 0.09f, 1 - aAfter / 0.09f); y += 26;
        stat(ui, "Magazine", x, y, w, m.magazine() / 100f, m.magazine() / 100f); y += 26;
        stat(ui, "Recoil control", x, y, w, 1 - m.recoil() / 0.13f, 1 - m.recoil() / 0.13f); y += 30;
        return y;
    }
    static String modeName(Guns.Model m) { return switch (m.mode()) { case AUTO -> "Automatic"; case BURST -> "Three-round burst"; case PUMP -> m.cls() == Guns.GunClass.SHOTGUN ? "Pump action" : "Lever action"; case BOLT -> "Bolt action"; default -> "Semi-automatic"; }; }
    static String reloadName(Guns.Model m) { return switch (m.cls().reload) { case CYLINDER -> "cylinder emptied and refilled"; case SHELLS -> m.magazine() <= 2 ? "broken open, both barrels at once" : "shell by shell"; default -> m.cls() == Guns.GunClass.SMALL_RIFLE && m.mode() == Guns.Mode.PUMP ? "loading gate" : "magazine"; }; }
    static String fittedLine(ItemStack s) {
        List<String> l = new ArrayList<>();
        for (String slot : new String[]{"optic", "muzzle", "laser"}) { String p = Guns.mod(s, slot); if (p != null) l.add(Guns.PARTS.get(p).name()); }
        if (Guns.upgrade(s) > 0) l.add("Upgrade " + Guns.upgrade(s));
        String f = Guns.mod(s, "finish"); if (f != null) l.add(Guns.finish(f).name());
        return l.isEmpty() ? "Factory condition, nothing fitted." : String.join("  /  ", l);
    }

    // ------------------------------------------------------------------ the gun drawn side on
    private final Map<String, int[][]> sides = new HashMap<>();
    /** The gun's own model seen from the side (each column's nearest voxel), scaled to fit: the preview shows exactly what will be drawn in the hand. */
    public void gunPreview(Ui2D ui, Guns.Model m, Map<String, String> mods, float x, float y, float w, float h) {
        GunModels.Spec spec = Guns.spec(m, mods);
        String key = m.id() + mods.toString();
        int[][] side = sides.computeIfAbsent(key, kk -> {
            var vox = GunModels.build(spec).vox();
            int[][] c = new int[vox.sy][vox.sz];
            for (int yy = 0; yy < vox.sy; yy++) for (int zz = 0; zz < vox.sz; zz++) for (int xx = vox.sx - 1; xx >= 0; xx--) { int v = vox.get(xx, yy, zz); if (v != 0) { c[yy][zz] = 0xFF000000 | (v & 0xFFFFFF); break; } }
            return c;
        });
        // the case: a dark pegboard lit from above, a pool of light behind the gun
        for (int i = 0; i < 12; i++) ui.rect(x, y + h * i / 12f, w, h / 12f + 1, mix(0xFF1B2027, 0xFF0D0F12, i / 11f));
        for (float gx = x + 14; gx < x + w - 6; gx += 22) for (float gy = y + 14; gy < y + h - 6; gy += 22) ui.rect(gx, gy, 2, 2, 0x12FFFFFF);
        for (int i = 0; i < 8; i++) { float k = 1 - i / 8f; ui.roundRect(x + w * (0.5f - 0.36f * k), y + h * (0.5f - 0.42f * k), w * 0.72f * k, h * 0.84f * k, 40 * k, 0x07FFFFFF); }
        ui.border(x, y, w, h, 1, 0x1AFFFFFF);
        int len = side.length, tall = side[0].length;
        int y0 = len, y1 = 0, z0 = tall, z1 = 0;
        for (int a = 0; a < len; a++) for (int b = 0; b < tall; b++) if (side[a][b] != 0) { y0 = Math.min(y0, a); y1 = Math.max(y1, a); z0 = Math.min(z0, b); z1 = Math.max(z1, b); }
        if (y1 < y0) return;
        // shown at about two thirds of the case's width, room round it so it sits on the board rather than filling it
        float px = Math.min(w * 0.62f / (y1 - y0 + 1), h * 0.66f / (z1 - z0 + 1));
        px = Math.max(1, (float) Math.floor(px));
        float ox = x + (w - (y1 - y0 + 1) * px) / 2, oy = y + (h - (z1 - z0 + 1) * px) / 2 - 6;
        // the shadow it casts on the shelf under it, and its silhouette dropped behind it
        float gw = (y1 - y0 + 1) * px, base = oy + (z1 - z0 + 1) * px + 10;
        for (int i = 0; i < 6; i++) { float k = 1 - i / 6f; ui.roundRect(ox + gw * (0.5f - 0.48f * k), base - 3 * k, gw * 0.96f * k, 6 * k + 2, 3, 0x18000000); }
        for (int a = y0; a <= y1; a++) for (int b = z0; b <= z1; b++) if (side[a][b] != 0) ui.rect(ox + (a - y0) * px + Math.max(2, px * 0.5f), oy + (b - z0) * px + Math.max(2, px * 0.7f), px, px, 0x50000000);
        for (int a = y0; a <= y1; a++) for (int b = z0; b <= z1; b++) {
            int c = side[a][b];
            if (c == 0) continue;
            // a little light from above: upper voxels lit, lower ones shaded
            float lit = 1.15f - 0.35f * (b - z0) / Math.max(1, z1 - z0);
            int r = Math.min(255, (int) (((c >> 16) & 255) * lit)), gg = Math.min(255, (int) (((c >> 8) & 255) * lit)), bb = Math.min(255, (int) ((c & 255) * lit));
            ui.rect(ox + (a - y0) * px, oy + (b - z0) * px, px, px, 0xFF000000 | r << 16 | gg << 8 | bb);
        }
    }

    ItemStack gunAt(String key) {
        if (key == null || !key.startsWith("gun")) return null;
        List<ItemStack> mine = city.gunsmith.accessible();
        int i = Integer.parseInt(key.substring(3));
        return i < mine.size() ? mine.get(i) : null;
    }

    @Override protected List<Action> actions(Row r) {
        List<Action> a = new ArrayList<>();
        switch (tab) {
            case 0 -> a.add(new Action("Buy " + Guns.model(r.key()).name(), () -> city.services.buy(store(), r.key(), 1), r.enabled()));
            case 4 -> a.add(new Action("Start training ($" + dark.combat.RangeTraining.PRICE + ")", () -> { String why = city.range.start(); if (why == null && g.ui != null) g.ui.escape(); return why; }, !city.range.active));
            case 1 -> { a.add(new Action("Buy one", () -> city.services.buy(store(), r.key(), 1), r.enabled())); a.add(new Action("Buy five", () -> city.services.buy(store(), r.key(), 5), r.enabled())); }
            default -> {
                if (gun == null) { ItemStack st = gunAt(r.key()); a.add(new Action(tab == 2 ? "Modify" : "Refinish", () -> { if (st == null) return "Choose one of your guns."; gun = st; selected = null; return null; }, st != null)); }
                else {
                    String[] k = r.key().split(":");
                    if (k[0].equals("finish")) a.add(new Action("Apply finish", () -> city.gunsmith.finish(gun, k[1]), r.enabled()));
                    else if (k[0].equals("upgrade")) a.add(new Action("Buy upgrade", () -> Integer.parseInt(k[1]) == Guns.upgrade(gun) + 1 ? city.gunsmith.upgrade(gun) : "Upgrade levels go in order.", r.enabled() && Integer.parseInt(k[1]) == Guns.upgrade(gun) + 1));
                    else if (k[1].equals("none")) a.add(new Action("Remove part", () -> city.gunsmith.remove(gun, k[0]), Guns.mod(gun, k[0]) != null));
                    else a.add(new Action("Fit part", () -> city.gunsmith.fit(gun, k[1]), r.enabled() && !k[1].equals(Guns.mod(gun, k[0]))));
                    a.add(new Action("Back to your guns", () -> { gun = null; selected = null; return null; }, true));
                }
            }
        }
        return a;
    }
}
