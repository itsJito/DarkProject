package rpg.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import rpg.Rpg;
import rpg.actor.Player;
import rpg.interact.ItemActions;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.item.Inventory;
import rpg.item.ItemDef;
import rpg.item.ItemDef.Slot;
import rpg.item.ItemStack;

/**
 * The inventory panel (gamefixes: tabbed, filterable inventories over the spatial grids). Every grid the player carries
 * is drawn as it really is (the base 4 x 10, the backpack's, the pouch's), items at their footprints. Tabs and the name
 * filter dim what does not match rather than reflowing, because where things lie is part of the inventory.
 *
 * <p>Items are dragged: within a grid or between grids (R turns the item while it is held), onto an equipment slot to
 * wear it, onto the hotbar to bind it, into an open container, or out of the panel to drop it on the ground.
 * A click without a drag does the item's first action; a right click lists them all.
 */
final class InventoryPanel extends Fragment {
    enum Source { PLAYER, CONTAINER }
    /** An item in the hand: where it came from, and how it is turned. */
    static final class Drag {
        final Source source;
        final Inventory grid;
        final int slot;
        final ItemStack stack;
        boolean turned;
        Drag(Source source, Inventory grid, int slot, ItemStack stack, boolean turned) { this.source = source; this.grid = grid; this.slot = slot; this.stack = stack; this.turned = turned; }
        int fw() { return Inventory.fw(stack.footprint(), turned); }
        int fh() { return Inventory.fh(stack.footprint(), turned); }
    }
    record Zone(float x, float y, float w, float h, Consumer<Drag> accept) {}

    /** The largest a cell is drawn (px); the carried grid is drawn as large as the panel's height allows, up to it. */
    static final float CS = 44;
    /** The cell size each grid was last drawn at (the item in the hand is drawn at its own grid's). */
    private float carriedCs = 40;

    boolean filterFocus;
    String filter = "";
    ItemStack hovered;
    private Drag drag;
    private Source pressSource;
    private Inventory pressGrid;
    private int pressSlot = -1;
    private float pressX, pressY;
    private final List<Zone> zones = new ArrayList<>(), nextZones = new ArrayList<>();
    private double hoverSoundAt;
    private ItemStack lastHovered;
    private ItemDef received;
    private double receivedAt;
    void received(ItemDef item) { received = item; receivedAt = hud.now; }

    InventoryPanel(Hud h) { super("grids"); this.hud = h; fadeIn = 0.12f; fadeOut = 0.12f; }

    @Override public float width() { return 372; }
    @Override public float height() { return 452; }

    boolean dragging() { return drag != null; }
    void cancelDrag() { drag = null; pressSlot = -1; }

    /** A place this frame that takes a dropped item (registered while drawing; the last registered is on top). */
    void zone(float x, float y, float w, float h, Consumer<Drag> accept) { nextZones.add(new Zone(x, y, w, h, accept)); }

    boolean matches(ItemStack s) {
        return s != null && (filter.isEmpty() || s.def.name.toLowerCase().contains(filter.toLowerCase()));
    }

    @Override public void draw(Ui2D ui, float x, float y) {
        Rpg g = hud.g;
        Player p = g.player;
        if (hovered != null && (lastHovered == null || hovered.def != lastHovered.def) && hud.now - hoverSoundAt > 0.15) { hud.sound("UI_hover", 0.18f); hoverSoundAt = hud.now; }
        lastHovered = hovered;
        hovered = null;
        // the carried grid as large as the panel's height allows; beside it the name filter, the bags and what just came in.
        // No sorting: things stay where they were put
        List<Inventory> grids = p.grids();
        Inventory carried = grids.get(0);
        float gy = y;
        float cs = carriedCs = Math.min(CS, (height() - (gy - y) - 22) / carried.h);
        label(ui, "Carried", carried, x, gy, cs);
        drawGrid(ui, carried, x, gy + 18, cs, Source.PLAYER);
        float bx = x + carried.w * cs + 14, bw = width() - (bx - x), by = gy;
        // the filter box
        ui.rect(bx, by, bw, 24, filterFocus ? 0x30FFFFFF : 0x14FFFFFF);
        ui.border(bx, by, bw, 24, 1, filterFocus ? Style.ACCENT : Style.EDGE);
        if (filterFocus) {
            filter += hud.typed.replaceAll("[^ -~]", "");
            if (hud.backspace && !filter.isEmpty()) filter = filter.substring(0, filter.length() - 1);
        }
        boolean blink = filterFocus && (hud.now * 2 % 2) < 1;
        ui.text(filter.isEmpty() && !filterFocus ? "Filter by name..." : filter + (blink ? "|" : ""), bx + 8, by + 5, 13, filter.isEmpty() && !filterFocus ? Style.FAINT : Style.TEXT);
        if (!filter.isEmpty() && Style.button(ui, "x", bx + bw - 22, by + 3, 18, 18, live)) filter = "";
        if (live && ui.clicked(bx, by, bw, 24)) filterFocus = true;
        by += 30;
        boolean taken = g.city.wardrobe.wearingTaken();
        int cloth = taken ? Style.ACCENT : Style.TEXT;
        ui.rect(bx+4, by+1, 14, 5, cloth);
        ui.rect(bx+7, by+4, 8, 6, cloth);
        ui.rect(bx+7, by+11, 3, 6, cloth);
        ui.rect(bx+12, by+11, 3, 6, cloth);
        if (taken) {
            ui.rect(bx+17, by+8, 6, 5, cloth);
            ui.rect(bx+15, by+14, 10, 4, cloth);
        }
        ui.text(taken ? "Taken outfit" : "My outfit", bx+31, by+2, 12, cloth);
        by += 24;
        List<String> names = new ArrayList<>(List.of("Carried"));
        for (Slot sl : new Slot[]{Slot.BACK, Slot.BELT}) { ItemStack bag = p.eq.get(sl); if (bag != null && bag.inner != null) names.add(bag.def.name); }
        for (int i = 1; i < grids.size(); i++) {
            Inventory inv = grids.get(i);
            float bcs = Math.min(cs, bw / inv.w);
            label(ui, names.get(i), inv, bx, by, bcs);
            drawGrid(ui, inv, bx, by + 18, bcs, Source.PLAYER);
            by += inv.h * bcs + 30;
        }
        if (grids.size() == 1) {
            // no bag worn: where one would go, as a slot of its own to drop it in
            Panels.Panel.sheet(ui, bx, by, bw, 62);
            ui.text("More room", bx + 10, by + 8, 13, Style.DIM);
            ui.text("Wear a backpack or a belt", bx + 10, by + 27, 12, Style.FAINT);
            ui.text("pouch for another grid.", bx + 10, by + 42, 12, Style.FAINT);
            by += 74;
        }
        if (received != null && hud.now - receivedAt < 1.8) {
            ui.text("Received", bx, by, 12, Style.GOOD);
            ui.text(received.name, bx, by + 17, 13, Style.TEXT);
            by += 42;
        }
    }

    private void label(Ui2D ui, String name, Inventory inv, float x, float y, float cs) {
        ui.text(name.toUpperCase(), x, y, 12, Style.TEXT);
        String kg = String.format("%.1f kg", inv.weight());
        ui.text(kg, x + inv.w * cs - ui.width(kg, 12), y, 12, Style.DIM);
    }

    /** One grid: its cells, its items at their footprints, the drop preview, and the mouse on it. */
    void drawGrid(Ui2D ui, Inventory inv, float x, float y, float cs, Source src) {
        hud.spots.put(inv, new float[]{x, y, cs});
        // a clean tray: dark cells separated by hairline gaps, a soft inner shade, a thin frame
        float gw = inv.w * cs, gh = inv.h * cs;
        ui.rect(x - 3, y - 3, gw + 6, gh + 6, 0xFF0A0C0E);
        for (int j = 0; j < inv.h; j++) for (int i = 0; i < inv.w; i++) {
            float cx = x + i * cs, cy = y + j * cs;
            ui.rect(cx + 1, cy + 1, cs - 2, cs - 2, 0xFF1A1E23);
            ui.rect(cx + 1, cy + 1, cs - 2, 2, 0x22FFFFFF);
            ui.rect(cx + 1, cy + cs - 3, cs - 2, 2, 0x40000000);
        }
        ui.border(x - 3, y - 3, gw + 6, gh + 6, 1, 0xFF2E343B);
        boolean any = !filter.isEmpty();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.get(i);
            if (s == null) continue;
            boolean turned = inv.turned(i);
            float ix = x + inv.x(i) * cs, iy = y + inv.y(i) * cs, iw = Inventory.fw(s.footprint(), turned) * cs, ih = Inventory.fh(s.footprint(), turned) * cs;
            boolean held = drag != null && drag.grid == inv && drag.slot == i;
            float dim = held ? 0.25f : any && !matches(s) ? 0.22f : 1f;
            ui.rect(ix + 2, iy + 2, iw - 4, ih - 4, Style.fade(plate(s.def), dim));
            ui.rect(ix + 2, iy + ih - 4, iw - 4, 2, Style.fade(plate(s.def) | 0xFF000000, dim * 0.6f));
            hud.itemIcon(ui, s, ix + 3, iy + 3, iw - 6, ih - 6, dim, turned);
            if (src == Source.PLAYER && s.def == received && hud.now - receivedAt < 1.8) {
                float fade = (float)Math.clamp(1 - (hud.now-receivedAt)/1.8, 0, 1);
                ui.border(ix, iy, iw, ih, 2, ((int)(fade*220)<<24) | 0x86B97E);
            }
            if (!live || drag != null) continue;
            if (ui.hover(ix, iy, iw, ih)) {
                hovered = s;
                // (0.4.6, gamefixes: items could not be turned) R over an item - pointed at, or pressed and not yet dragged
                // - turns it where it lies, if there is room for it turned there (or at another corner of its own space)
                if (hud.rotate && s.footprint().gw != s.footprint().gh) { if (turnInPlace(inv, i)) hud.sound("UIbutton2", 0.25f); else hud.g.chat.warn("There is no room to turn the " + s.def.name.toLowerCase() + " there."); hud.rotate = false; }
                ui.border(ix, iy, iw, ih, 1, Style.EDGE_HI);
                hud.tooltip(hud.describe(s) + hint(src));
                if (ui.click && !ui.consumed) { ui.consumed = true; pressSource = src; pressGrid = inv; pressSlot = i; pressX = ui.mx; pressY = ui.my; }
                if (ui.rclicked(ix, iy, iw, ih)) contextMenu(ui, src, inv, i, s);
            }
        }
        // a press that moves becomes a drag
        if (drag == null && pressGrid == inv && pressSlot >= 0 && ui.down && Math.hypot(ui.mx - pressX, ui.my - pressY) > 5 && inv.get(pressSlot) != null) {
            drag = new Drag(pressSource, inv, pressSlot, inv.get(pressSlot), inv.turned(pressSlot));
            hud.sound("UI_Trading_ItemSelect", 0.35f);
        }
        if (drag == null && pressGrid == inv && pressSlot >= 0 && ui.released) { click(src, inv, pressSlot); pressSlot = -1; }
        // where the held item would land
        if (drag != null && ui.hover(x, y, inv.w * cs, inv.h * cs)) {
            int[] c = cell(drag, x, y, cs, ui);
            boolean ok = landing(drag, inv, c[0], c[1]);
            ui.rect(x + c[0] * cs, y + c[1] * cs, drag.fw() * cs, drag.fh() * cs, ok ? 0x3086B97E : 0x30D06A5E);
        }
        zone(x, y, inv.w * cs, inv.h * cs, d -> dropOnGrid(d, inv, x, y, cs, src));
    }

    /** The soft colour plate under an item, by what kind of thing it is (shape and name still say what it is). */
    static int plate(ItemDef d) {
        return switch (d.category()) {
            case WEAPON -> 0x40B8584A; case ARMOR -> 0x404A7AB8; case CONSUMABLE -> 0x405AA060; case TOOL -> 0x40B8964A;
            case CONTAINER -> 0x40866AB0; case CURRENCY -> 0x4078C070; default -> 0x30A0A8B0;
        };
    }

    private String hint(Source src) {
        return switch (src) {
            case CONTAINER -> "\nClick or drag to take";
            default -> hud.win == Hud.Win.CONTAINER ? "\nClick or drag to deposit" : "\nDrag to move; right-click for options";
        };
    }

    private int[] cell(Drag d, float x, float y, float cs, Ui2D ui) {
        return new int[]{Math.round((ui.mx - x) / cs - d.fw() / 2f), Math.round((ui.my - y) / cs - d.fh() / 2f)};
    }

    /** Whether the held item can go at a cell of a grid (into free room, or onto a stack of its kind). */
    private boolean landing(Drag d, Inventory to, int cx, int cy) {
        if (d.stack.inner == to) return false;
        int there = to.at(Math.max(0, cx), Math.max(0, cy));
        if (there >= 0 && there != (to == d.grid ? d.slot : -2) && d.stack.def.stackable && to.get(there).sameKind(d.stack)) return true;
        if (to != d.grid && !to.accepts(d.stack)) return false;
        return to.fits(d.stack.footprint(), cx, cy, d.turned, to == d.grid ? d.slot : -1);
    }

    // ------------------------------------------------------------------ clicks and menus
    private void click(Source src, Inventory inv, int slot) {
        Rpg g = hud.g;
        ItemStack s = inv.get(slot);
        if (s == null) return;
        switch (src) {
            case CONTAINER -> {
                if (hud.container == null) return;
                // (0.3.7, gamefixes: shift-click to move things quickly) shift: every stack of the kind, not just this one
                if (hud.shift) { for (int i = inv.size() - 1; i >= 0; i--) if (inv.get(i) != null && inv.get(i).def == s.def) g.interact.request(g.player, hud.container, "take:" + i); hud.sound("UI_Trading_ItemSelect", 0.35f); }
                else g.interact.request(g.player, hud.container, "take:" + slot);
            }
            default -> {
                // (0.3.7, gamefixes: shift-click to equip, unequip and move between containers) with a chest or the
                // vault open, every stack of the kind goes into it; otherwise what
                // can be worn or wielded is put on
                if (hud.shift && hud.win == Hud.Win.CONTAINER && hud.container != null) {
                    int gi = g.player.grids().indexOf(inv);
                    for (int i = inv.size() - 1; i >= 0; i--) if (inv.get(i) != null && inv.get(i).def == s.def) g.interact.request(g.player, hud.container, "deposit:" + gi + ":" + i);
                    hud.sound("UI_Trading_ItemSelect", 0.35f); return;
                }
                if (hud.shift && s.def.equippable() && hud.win == Hud.Win.NONE) {
                    Result r = g.items.equip(g.player, inv, slot, s.def.slot, g.state.newRequestId());
                    if (r.rejected() && r.reason() != null) g.chat.warn(r.reason()); else hud.sound("UI_Trading_ItemSelect", 0.4f);
                    return;
                }
                int gi = g.player.grids().indexOf(inv);
                if (hud.win == Hud.Win.CONTAINER) { g.interact.request(g.player, hud.container, "deposit:" + gi + ":" + slot); return; }
                for (Option op : g.items.options(g.player, inv, slot)) {
                    if (op.id().equals("drop") || op.id().equals("examine")) continue;
                    if (op.enabled()) { g.items.perform(g.player, inv, slot, op.id()); hud.sound("UI_select", 0.35f); } else g.chat.warn(op.reason());
                    return;
                }
                g.items.perform(g.player, inv, slot, "examine");
            }
        }
    }

    private void contextMenu(Ui2D ui, Source src, Inventory inv, int slot, ItemStack s) {
        Rpg g = hud.g;
        List<Hud.MenuItem> items = new ArrayList<>();
        if (src == Source.CONTAINER) items.add(new Hud.MenuItem("Take " + s.def.name, true, null, () -> g.interact.request(g.player, hud.container, "take:" + slot)));
        else if (src == Source.PLAYER) {
            int gi = g.player.grids().indexOf(inv);
            if (hud.win == Hud.Win.CONTAINER) items.add(new Hud.MenuItem("Deposit " + s.def.name, true, null, () -> g.interact.request(g.player, hud.container, "deposit:" + gi + ":" + slot)));
            for (Option op : g.items.options(g.player, inv, slot)) items.add(new Hud.MenuItem(op.label() + " " + s.def.name, op.enabled(), op.reason(), () -> g.items.perform(g.player, inv, slot, op.id())));
            { String no = g.city.hotbar.refusal(s); items.add(new Hud.MenuItem("Assign to hotbar", no == null, no, () -> { String why = g.city.hotbar.assignFirstFree(s); if (why != null) g.city.notices.critical(why); })); }
        }
        hud.openMenu(s.def.name, ui.mx, ui.my, items);
    }

    // ------------------------------------------------------------------ dropping
    private void dropOnGrid(Drag d, Inventory to, float x, float y, float cs, Source toSrc) {
        Rpg g = hud.g;
        int[] c = cell(d, x, y, cs, hud.ui);
        if (d.source == Source.CONTAINER && toSrc == Source.PLAYER) { g.interact.request(g.player, hud.container, "take:" + d.slot); return; }
        if (d.source == Source.PLAYER && toSrc == Source.CONTAINER) {
            int gi = g.player.grids().indexOf(d.grid);
            g.interact.request(g.player, hud.container, "deposit:" + gi + ":" + d.slot + ":" + c[0] + ":" + c[1] + ":" + (d.turned ? 1 : 0));
            return;
        }
        // rearranging within what is carried (or within the open container)
        if (!landing(d, to, c[0], c[1])) { hud.sound("UIbutton2", 0.25f); return; }
        if (to == d.grid && to.fits(d.stack.footprint(), c[0], c[1], d.turned, d.slot)) { to.move(d.slot, c[0], c[1], d.turned); hud.sound("inventory_moveitem", 0.4f); return; }
        ItemStack taken = d.grid.take(d.slot, d.stack.amount);
        if (taken == null) return;
        if (!to.putAt(taken, Math.max(0, c[0]), Math.max(0, c[1]), d.turned) && !d.grid.add(taken)) g.objects.drop(taken, g.player.x, g.player.y + 0.05f, g.player.z);
        hud.sound("UI_Trading_ItemSelect", 0.3f);
    }

    void equipFromDrag(Drag d, Slot where) {
        Rpg g = hud.g;
        if (d.source != Source.PLAYER) return;
        ItemDef def = d.stack.def;
        Slot to = where == Slot.OFF && ItemActions.offHandable(def) ? Slot.OFF : def.slot;
        if (to != where) { g.chat.warn("That doesn't go there."); return; }
        Result r = g.items.equip(g.player, d.grid, d.slot, where, g.state.newRequestId());
        if (r.rejected() && r.reason() != null) g.chat.warn(r.reason());
        else hud.sound("UI_Trading_ItemSelect", 0.4f);
    }

    /** Turns an item where it lies: kept at its corner if it fits turned, else at the nearest corner within its old space that does. */
    private static boolean turnInPlace(Inventory inv, int i) {
        ItemStack s = inv.get(i);
        if (s == null) return false;
        boolean t = !inv.turned(i);
        int x0 = inv.x(i), y0 = inv.y(i), w = Inventory.fw(s.footprint(), !t), h = Inventory.fh(s.footprint(), !t), nw = Inventory.fw(s.footprint(), t), nh = Inventory.fh(s.footprint(), t);
        java.util.List<int[]> tries = new java.util.ArrayList<>();
        for (int dy = 0; dy <= Math.max(0, h - nh) + Math.max(0, nh - 1); dy++) for (int dx = 0; dx <= Math.max(0, w - nw) + Math.max(0, nw - 1); dx++) {
            tries.add(new int[]{x0 + dx, y0 + dy}); tries.add(new int[]{x0 - dx, y0 - dy});
        }
        tries.sort(java.util.Comparator.comparingInt(c -> Math.abs(c[0] - x0) + Math.abs(c[1] - y0)));
        for (int[] c : tries) if (c[0] >= 0 && c[1] >= 0 && inv.fits(s.footprint(), c[0], c[1], t, i) && inv.move(i, c[0], c[1], t)) return true;
        return false;
    }

    /** Called once all fragments have drawn: the held item follows the mouse; a release lands it. */
    void drawDragged(Ui2D ui) {
        zones.clear();
        zones.addAll(nextZones);
        nextZones.clear();
        if (!ui.down && drag == null) pressSlot = -1;
        if (drag == null) return;
        if (hud.rotate) { drag.turned = !drag.turned; hud.sound("UIbutton2", 0.25f); }
        float[] at = hud.spots.get(drag.grid);
        float dcs = at == null ? carriedCs : at[2];
        float iw = drag.fw() * dcs, ih = drag.fh() * dcs;
        hud.itemIcon(ui, drag.stack, ui.mx - iw / 2, ui.my - ih / 2, iw, ih, 0.9f, drag.turned);
        if (!ui.released) return;
        Drag d = drag;
        drag = null;
        pressSlot = -1;
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone z = zones.get(i);
            if (ui.mx >= z.x() && ui.my >= z.y() && ui.mx < z.x() + z.w() && ui.my < z.y() + z.h()) { z.accept().accept(d); return; }
        }
        // outside every panel: it goes on the ground (only what the player carries)
        float fx = (hud.w - Hud.FW) / 2, fy = (hud.h - Hud.FH) / 2 + Hud.FRAME_Y;
        boolean inFrame = ui.mx >= fx && ui.my >= fy && ui.mx < fx + Hud.FW && ui.my < fy + Hud.FH;
        if (!inFrame && d.source == Source.PLAYER && d.grid.get(d.slot) == d.stack) { hud.g.items.perform(hud.g.player, d.grid, d.slot, "drop"); hud.sound("UI_windowclose", 0.25f); }
    }
}
