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
 * The clothes screen (GDD 2.1, 13): one screen for the clothing store's rails and for the wardrobe at home. The resident
 * stands in the middle of the view, turned to face the camera, and whatever is selected is shown on them for free - a
 * shelf line, an owned garment or a saved outfit - until it is bought or worn, or the screen closes and the look goes
 * back to what they actually have on. In the store it opens on the rails; at home only the wardrobe and outfits.
 */
public final class ClothesScreen extends ShopFrame {
    private final boolean shop;
    /** The resident's turn on the stand (drag or the buttons). */
    float turn;

    public ClothesScreen(Rpg g, boolean shop) { super(g, shop ? "Clothing & Salon" : "Wardrobe"); this.shop = shop; }

    @Override protected boolean seeThrough() { return true; }
    // nothing is tried on until the resident picks it: the figure shows what they actually wear until then
    @Override protected boolean autoSelect() { return false; }
    @Override protected String nothingSelected() { return kind() == 0 ? "Select something on the rails to try it on." : kind() == 1 ? "Select a garment to try it on." : "Select an outfit to try it on."; }
    @Override public String[] tabs() { return shop ? new String[]{"Buy clothes", "Your wardrobe", "Outfits"} : new String[]{"Your wardrobe", "Outfits"}; }
    int kind() { return shop ? tab : tab + 1; }   // 0 the rails, 1 the wardrobe, 2 outfits
    @Override protected int accent() { return 0xFFE38AA8; }
    @Override protected String kicker() { return "Apparel"; }
    @Override protected String subtitle() {
        return kind() == 0 ? "Finite stock on the rails. Trying things on is free: select a line to see it on you."
                : "Changing is free. Select a garment or an outfit to see it on you; Wear keeps it.";
    }
    @Override public boolean closed() {
        if (!shop) return false;
        var p = dark.world.DevCity.placeOrNull("clothing");
        return p != null && !p.inside(g.player.x, g.player.z) && Math.hypot(g.player.x - p.cx(), g.player.z - p.cz()) > 16;
    }
    @Override public void onClose() {
        city.wardrobe.apply();
        if (framed) { g.controller.camYaw = yaw0; g.controller.camPitch = pitch0; g.player.camDist = dist0; g.controller.shoulder = shoulder0; g.controller.syncCamera(); }
    }
    // the shot: the camera put where there is the most room behind the resident, held there while the screen is open
    private boolean framed;
    private float yaw0, pitch0, dist0, shoulder0, shotYaw;
    private void frame() {
        var pc = g.controller;
        if (!framed) {
            framed = true; yaw0 = pc.camYaw; pitch0 = pc.camPitch; dist0 = g.player.camDist; shoulder0 = pc.shoulder;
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
        pc.camYaw = shotYaw; pc.camPitch = -0.14f; pc.shoulder = 0;   // nearly level: the whole figure, head to shoes
        g.player.yaw = rpg.actor.Actor.wrap(shotYaw + (float) Math.PI + turn);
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

    static String slotTitle(String s) { return switch (s) { case "top" -> "Tops"; case "outer" -> "Jackets & vests"; case "legs" -> "Trousers"; case "shoes" -> "Shoes"; case "hat" -> "Headwear"; case "mask" -> "Masks"; case "eyes" -> "Eyewear"; default -> "Jewellery"; }; }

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
        if (ui.hover(mid - 200, 170, 400, h - 280) && ui.down) turn += (float) (ui.mx - lastMx) * 0.012f;
        lastMx = ui.mx;
        frame();
        super.draw(ui, w, h, dt);
        if (Style.button(ui, "<", mid - 70, h - 150, 56, 36, true)) turn -= 0.5f;
        if (Style.button(ui, ">", mid + 14, h - 150, 56, 36, true)) turn += 0.5f;
    }
    private double lastMx;

    @Override protected void preview(Ui2D ui, float x, float y, float w, float h, Row r) {
        var wd = city.wardrobe;
        float px = x + 24, pw = w - 48, yy = y + 24;
        String[] k = r.key().split(":", 2);
        switch (k[0]) {
            case "buy" -> {
                var s = wd.shop.get(k[1]);
                ui.text(ui.mission, s.name, px, yy, 26, Style.TEXT); yy += 40;
                ui.text(ui.body, slotTitle(s.slot), px, yy, 15, accent()); yy += 30;
                long total = city.money.tax.total(s.price);
                boolean checking = city.money.routeFor(total) == dark.econ.Money.Route.CHECKING;
                ui.text(ui.money, "$" + String.format("%,d", s.price), px, yy, 30, checking ? Style.CHECKING : Style.CASH); yy += 44;
                ui.text(ui.body, "+ $" + (total - s.price) + " sales tax = $" + String.format("%,d", total) + (checking ? ", paid from Checking" : ", paid in Pocket Cash"), px, yy, 14, Style.DIM); yy += 24;
                ui.text(ui.body, s.qty > 0 ? s.qty + " on the rails" : "Sold out", px, yy, 14, s.qty > 0 ? Style.FAINT : Style.BAD); yy += 24;
                if (wd.owns(s.sku)) ui.text(ui.body, "You already own one.", px, yy, 14, Style.GOOD);
            }
            case "wear", "off" -> {
                var gm = k[0].equals("wear") ? wd.byId(Long.parseLong(k[1])) : null;
                ui.text(ui.mission, gm == null ? "Nothing" : gm.name, px, yy, 26, Style.TEXT); yy += 40;
                ui.text(ui.body, slotTitle(gm == null ? k[1] : gm.slot), px, yy, 15, accent()); yy += 30;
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
            case "wear" -> a.add(new Action("Wear", () -> { String why = changing(); if (why != null) return why; wd.wear(wd.byId(Long.parseLong(k[1]))); return null; }, true));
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
