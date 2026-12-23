package dark.ui;

import dark.life.Wardrobe;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * The clothes screen: one screen for the clothing store's rails and for the wardrobe at home. The resident
 * stands in the middle of the view, turned to face the camera, and whatever is selected is shown on them for free - a
 * shelf line, an owned garment or a saved outfit - until it is bought or worn, or the screen closes and the look goes
 * back to what they actually have on. In the store it opens on the rails; at home only the wardrobe and outfits.
 */
public final class ClothesScreen extends ShopFrame {
    private final boolean shop;
    /** The resident's turn on the stand (drag or the buttons). */
    float turn;

    public ClothesScreen(Rpg g, boolean shop) { super(g, shop ? "Clothing & Salon" : "Wardrobe"); this.shop = shop; before = g.player.look.copy(); }
    private final rpg.actor.Appearance before;

    @Override protected boolean seeThrough() { return true; }
    // nothing is tried on until the resident picks it: the figure shows what they actually wear until then
    @Override protected boolean autoSelect() { return false; }
    @Override protected String nothingSelected() { return kind() == 0 ? "Select something on the rails to try it on." : kind() == 1 ? "Select a garment to try it on." : "Select an outfit to try it on."; }
    @Override public String[] tabs() { return shop ? new String[]{"Buy clothes", "Your wardrobe", "Outfits"} : new String[]{"Your wardrobe", "Outfits"}; }
    int kind() { return shop ? tab : tab + 1; }   // 0 the rails, 1 the wardrobe, 2 outfits
    @Override protected int accent() { return 0xFFE38AA8; }
    @Override protected String kicker() { return "Apparel"; }
    @Override protected String subtitle() {
        return kind() == 0 ? "Try on a piece for free. Drag to turn."
                : "Preview a look, then choose Wear to keep it.";
    }
    @Override public boolean closed() {
        if (!shop) return false;
        var p = dark.world.DevCity.placeOrNull("clothing");
        return p != null && !p.inside(g.player.x, g.player.z) && Math.hypot(g.player.x - p.cx(), g.player.z - p.cz()) > 16;
    }
    @Override public void onClose() {
        g.fitting = false;
        var a = g.player.look;
        // Empty slots retain their underlying colors. Never leak a try-on into the save.
        a.topColor = before.topColor; a.bottomColor = before.bottomColor; a.shoesColor = before.shoesColor;
        a.outerColor = before.outerColor; a.maskColor = before.maskColor;
        city.wardrobe.apply();
        if (framed) { g.player.yaw = bodyYaw0; g.controller.camYaw = yaw0; g.controller.camPitch = pitch0; g.player.camDist = dist0; g.controller.shoulder = shoulder0; g.controller.syncCamera(); }
    }
    // the shot: the camera put where there is the most room behind the resident, held there while the screen is open
    private boolean framed;
    private float bodyYaw0, yaw0, pitch0, dist0, shoulder0, shotYaw;
    private void frame() {
        var pc = g.controller;
        if (!framed) {
            framed = true; bodyYaw0 = g.player.yaw; yaw0 = pc.camYaw; pitch0 = pc.camPitch; dist0 = g.player.camDist; shoulder0 = pc.shoulder;
            // the direction with the clearest line to the resident: walls, counters and furniture, and other people,
            // all count as in the way (a counter between the camera and the figure hides the very clothes being tried)
            float best = -1; shotYaw = pc.camYaw;
            for (int i = 0; i < 24; i++) {
                float yaw = (float) (i * Math.PI / 12);
                float dx = (float) Math.sin(yaw), dz = (float) Math.cos(yaw);   // behind the camera's look: +sin, +cos
                float room = 4.2f;
                for (float hy : new float[]{0.35f, 1.0f, g.player.eyeY() - g.player.y}) {
                    var h = g.vox.ray(g.player.x, g.player.y + hy, g.player.z, dx, 0.08f, dz, 4.2f, false);
                    if (h.hit) room = Math.min(room, h.dist);
                }
                for (var f : g.objects.furniture) room = Math.min(room, along(f.x0, f.z0, f.x1 + 1, f.z1 + 1, dx, dz));
                for (var n : g.npcs) if (n.alive && n.distTo(g.player) < 5) {
                    float t = (n.x - g.player.x) * dx + (n.z - g.player.z) * dz;
                    float off = (float) Math.hypot(n.x - g.player.x - dx * t, n.z - g.player.z - dz * t);
                    if (t > 0.2f && off < 0.6f) room = Math.min(room, t - 0.3f);
                }
                if (room > best + 0.05f) { best = room; shotYaw = yaw; }
            }
            g.player.camDist = Math.min(3.6f, Math.max(1.8f, best - 0.35f));
        }
        pc.camYaw = shotYaw; pc.camPitch = -0.24f; pc.shoulder = 0;   // nearly level: the whole figure, head to shoes
        g.player.yaw = rpg.actor.Actor.wrap(shotYaw + (float) Math.PI + turn);
        // eyes front: the head was still trying to look where the camera does
        g.player.aimYaw = pc.aimYaw = g.player.yaw; g.player.pitch = 0; g.fitting = true;
        pc.syncCamera();
    }

    /** How far a ray from the resident along (dx, dz) runs before it enters a footprint (x0, z0)-(x1, z1); 99 if never. */
    private float along(float x0, float z0, float x1, float z1, float dx, float dz) {
        float ox = g.player.x, oz = g.player.z;
        if (ox >= x0 && ox <= x1 && oz >= z0 && oz <= z1) return 99;   // standing in it (a rug, the room's own piece)
        float tmin = 0, tmax = 99;
        if (Math.abs(dx) < 1e-5) { if (ox < x0 || ox > x1) return 99; } else { float a = (x0 - ox) / dx, b = (x1 - ox) / dx; tmin = Math.max(tmin, Math.min(a, b)); tmax = Math.min(tmax, Math.max(a, b)); }
        if (Math.abs(dz) < 1e-5) { if (oz < z0 || oz > z1) return 99; } else { float a = (z0 - oz) / dz, b = (z1 - oz) / dz; tmin = Math.max(tmin, Math.min(a, b)); tmax = Math.min(tmax, Math.max(a, b)); }
        return tmax >= tmin ? tmin : 99;
    }

    static String slotTitle(String s) { return switch (s) { case "top" -> "Tops"; case "outer" -> "Jackets & vests"; case "legs" -> "Trousers"; case "shoes" -> "Shoes"; case "hat" -> "Headwear"; case "mask" -> "Masks"; case "eyes" -> "Eyewear"; case "socks" -> "Socks"; case "watch" -> "Watches"; default -> "Jewellery"; }; }

    @Override protected List<Row> rows() {
        var w = city.wardrobe;
        List<Row> l = new ArrayList<>();
        switch (kind()) {
            case 0 -> {
                for (String slot : Wardrobe.SLOTS) {
                    boolean any = false;
                    for (Wardrobe.Stock s : w.shop.values()) if (s.slot.equals(slot)) {
                        if (!any) { l.add(Row.header(slotTitle(slot))); any = true; }
                        boolean owned = w.owns(s.sku);
                        String right = s.qty <= 0 ? "Sold out" : "$" + String.format("%,d", s.price) + (owned ? "  (owned)" : "");
                        l.add(new Row("buy:" + s.sku, s.name, right, false, s.qty > 0, s.qty <= 0 ? Style.BAD : owned ? Style.GOOD : Style.DIM, null));
                    }
                }
            }
            case 1 -> {
                for (String slot : Wardrobe.SLOTS) {
                    l.add(Row.header(slotTitle(slot)));
                    boolean optional = !slot.equals("top") && !slot.equals("legs") && !slot.equals("shoes");
                    Wardrobe.Garment on = w.worn(slot);
                    l.add(new Row("off:" + slot, optional ? "Nothing" : "Nothing (underwear)", on == null ? "Wearing" : "", false, true, Style.GOOD, null));
                    for (Wardrobe.Garment gm : w.forSlot(slot)) l.add(new Row("wear:" + gm.id, gm.name, gm.worn ? "Wearing" : "", false, true, Style.GOOD, null));
                }
            }
            default -> {
                l.add(Row.header("Saved outfits  " + w.outfits.size() + " / " + Wardrobe.OUTFIT_SLOTS));
                for (int i = 0; i < w.outfits.size(); i++) { var o = w.outfits.get(i); l.add(new Row("outfit:" + i, o.name, w.complete(o) ? "" : "Incomplete", false, true, Style.WARN, null)); }
                l.add(new Row("save", "Save what you're wearing", "", false, w.outfits.size() < Wardrobe.OUTFIT_SLOTS, Style.DIM, null));
            }
        }
        return l;
    }

    /** What the resident would have on with the selected row: the worn garments, one slot (or the whole outfit) swapped. */
    Map<String, Wardrobe.Garment> previewOf(Row r) {
        var w = city.wardrobe;
        Map<String, Wardrobe.Garment> on = new LinkedHashMap<>();
        for (String slot : Wardrobe.SLOTS) { var gm = w.worn(slot); if (gm != null) on.put(slot, gm); }
        if (r == null || r.key() == null) return on;
        String[] k = r.key().split(":", 2);
        switch (k[0]) {
            case "buy" -> { var s = w.shop.get(k[1]); if (s != null) on.put(s.slot, Wardrobe.preview(s)); }
            case "wear" -> { var gm = w.byId(Long.parseLong(k[1])); if (gm != null) on.put(gm.slot, gm); }
            case "off" -> on.remove(k[1]);
            case "outfit" -> {
                var o = w.outfits.get(Integer.parseInt(k[1]));
                on.clear();
                for (var e : o.slots.entrySet()) { var gm = w.byId(e.getValue()); if (gm != null) on.put(e.getKey(), gm); }
            }
            default -> { }
        }
        return on;
    }

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        // the resident turned to face the camera (and by hand), dressed in the preview, before the panels are drawn over
        Row sel = selectedRow(rows());
        Wardrobe.project(g.player.look, previewOf(sel));
        float mid = w * 0.5f;
        float span = Math.min(200, w * .10f);
        boolean drag = ui.hover(mid - span, 170, 2 * span, h - 330) && ui.down;
        if (drag && dragging) turn += (float) (ui.mx - lastMx) * 0.012f;
        dragging = drag;
        lastMx = ui.mx;
        frame();
        super.draw(ui, w, h, dt);
        // Keep the feet clear when previewing shoes.
        ui.rect(mid - 104, 178, 208, 44, 0xE010161B);
        ui.flatCentered(ui.menu, "DRAG TO TURN", mid, 192, 12, accent());
        if (Style.button(ui, "<", mid - 100, 182, 40, 36, true)) turn -= .5f;
        if (Style.button(ui, ">", mid + 60, 182, 40, 36, true)) turn += .5f;
    }
    private double lastMx;
    private boolean dragging;

    @Override protected boolean rowIcon(Ui2D ui, Row r, float x, float y, float size, boolean on) {
        int color;
        if (r.key().startsWith("buy:")) { var s = city.wardrobe.shop.get(r.key().substring(4)); color = Wardrobe.rgb(s.sku, s.color); }
        else if (r.key().startsWith("wear:")) { var gm = city.wardrobe.byId(Long.parseLong(r.key().substring(5))); color = Wardrobe.rgb(gm.sku, gm.color); }
        else return false;
        swatch(ui, x + 4, y + 4, color);
        return true;
    }

    private void swatch(Ui2D ui, float x, float y, int color) {
        ui.rect(x, y, 24, 24, 0xFF8996A0);
        ui.rect(x + 1, y + 1, 22, 22, 0xFF000000 | color);
    }

    @Override protected void emptyPreview(Ui2D ui, float x, float y, float w, float h) {
        ui.text(ui.splash, "Current look", x + 22, y + 24, 24, Style.TEXT);
        ui.wrap(nothingSelected(), x + 22, y + 64, w - 44, 14, Style.DIM);
        lineup(ui, x + 22, y + 122, w - 44, y + h - 12, null);
    }

    private void lineup(Ui2D ui, float x, float y, float width, float end, Row r) {
        if (end - y < 74) return;
        ui.rect(x, y, width, 1, 0x30FFFFFF);
        ui.text(ui.menu, r == null ? "WEARING" : "PREVIEW", x, y + 14, 13, accent());
        y += 40;
        var look = previewOf(r);
        if (look.isEmpty()) ui.text("No garments equipped", x, y, 14, Style.DIM);
        for (String slot : Wardrobe.SLOTS) {
            var gm = look.get(slot);
            if (gm == null || y + 34 > end) continue;
            swatch(ui, x, y, Wardrobe.rgb(gm.sku, gm.color));
            float size = Math.min(15, 15 * (width - 36) / Math.max(1, ui.width(ui.menu, gm.name, 15)));
            ui.text(ui.menu, gm.name, x + 36, y + 4, size, Style.TEXT);
            y += 36;
        }
    }

    private void cost(Ui2D ui, float x, float y, float width, String label, long value, int color) {
        ui.text(ui.body, label, x, y, 14, Style.DIM);
        ui.right(ui.menu, "$" + String.format("%,d", value), x + width, y, 15, color);
    }

    @Override protected void preview(Ui2D ui, float x, float y, float w, float h, Row r) {
        var wd = city.wardrobe;
        float px = x + 24, pw = w - 48, yy = y + 24;
        String[] k = r.key().split(":", 2);
        switch (k[0]) {
            case "buy" -> {
                var s = wd.shop.get(k[1]);
                ui.text(ui.splash, s.name, px, yy, Math.min(26, pw / ui.width(ui.splash, s.name, 1)), 0xFFE9E6DA); yy += 40;
                ui.text(ui.body, slotTitle(s.slot), px, yy, 15, accent()); yy += 30;
                long total = city.money.tax.total(s.price);
                boolean checking = city.money.routeFor(total) == dark.econ.Money.Route.CHECKING;
                long available = checking ? city.money.checkingOf(city.me) : city.money.pocketOf(city.me);
                cost(ui, px, yy, pw, "Price", s.price, Style.TEXT);
                cost(ui, px, yy + 24, pw, "Sales tax", total - s.price, Style.TEXT);
                ui.rect(px, yy + 50, pw, 1, 0x30FFFFFF);
                cost(ui, px, yy + 64, pw, checking ? "Checking" : "Cash", total, checking ? Style.CHECKING : Style.CASH);
                String status = s.qty <= 0 ? "Sold out" : available < total ? "$" + (total - available) + " short"
                        : s.qty + " in stock" + (wd.owns(s.sku) ? "   /   Already owned" : "");
                ui.text(ui.body, status, px, yy + 92, 14, s.qty <= 0 || available < total ? Style.BAD : Style.GOOD);
                lineup(ui, px, yy + 130, pw, y + h - 12, r);
            }
            case "wear", "off" -> {
                var gm = k[0].equals("wear") ? wd.byId(Long.parseLong(k[1])) : null;
                String name = gm == null ? "Nothing" : gm.name;
                ui.text(ui.splash, name, px, yy, Math.min(26, pw / ui.width(ui.splash, name, 1)), 0xFFE9E6DA); yy += 40;
                ui.text(ui.body, slotTitle(gm == null ? k[1] : gm.slot), px, yy, 15, accent()); yy += 30;
                lineup(ui, px, yy + 48, pw, y + h - 12, r);
                if (gm != null) ui.wrap(gm.worn ? "You're wearing this." : "In your collection.", px, yy, pw, 14, Style.DIM);
            }
            case "outfit" -> {
                var o = wd.outfits.get(Integer.parseInt(k[1]));
                ui.text(ui.mission, o.name, px, yy, 26, Style.TEXT); yy += 40;
                for (var e : o.slots.entrySet()) { var gm = wd.byId(e.getValue()); ui.text(ui.body, slotTitle(e.getKey()) + ": " + (gm == null ? "missing" : gm.name), px, yy, 14, gm == null ? Style.BAD : Style.DIM); yy += 22; }
                if (!wd.complete(o)) ui.wrap("A garment in this outfit is gone. Wear what you can and save it again.", px, yy + 8, pw, 14, Style.WARN);
            }
            default -> ui.wrap("Saves the clothes you have on as a new outfit, ready to change into in one go.", px, yy, pw, 15, Style.DIM);
        }
    }

    @Override protected List<Action> actions(Row r) {
        var wd = city.wardrobe;
        List<Action> a = new ArrayList<>();
        String[] k = r.key().split(":", 2);
        switch (k[0]) {
            case "buy" -> {
                a.add(new Action("Buy", () -> wd.buy(k[1], false), r.enabled()));
                a.add(new Action("Buy and wear", () -> changing() != null ? changing() : wd.buy(k[1], true), r.enabled()));
            }
            case "wear" -> a.add(new Action("Wear", () -> { String why = changing(); if (why != null) return why; var gm = wd.byId(Long.parseLong(k[1])); if (wd.clash(gm.sku, gm.slot) instanceof String no) return no; wd.wear(gm); return null; }, true));
            case "off" -> a.add(new Action("Take off", () -> { String why = changing(); if (why != null) return why; return wd.remove(k[1]) ? null : "Nothing on there."; }, wd.worn(k[1]) != null));
            case "outfit" -> {
                int i = Integer.parseInt(k[1]); var o = wd.outfits.get(i);
                a.add(new Action("Wear outfit", () -> changing() != null ? changing() : wd.equip(o), true));
                a.add(new Action("Overwrite", () -> wd.saveOutfit(o.name, i), true));
                a.add(new Action("Rename", () -> { wd.rename(o, dark.Services.nextName(o.name)); return null; }, true));
                a.add(new Action("Delete", () -> { wd.delete(o); selected = null; return null; }, true));
            }
            default -> a.add(new Action("Save outfit", () -> wd.saveOutfit("Outfit " + (wd.outfits.size() + 1), -1), r.enabled()));
        }
        return a;
    }
    private String changing() { return city.wardrobe.changeRefusal(); }
    @Override protected void onDone(Action a) { city.wardrobe.apply(); }
}
