package rpg.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.interact.Result;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.objects.Container;
import rpg.world.Places;

/**
 * The windows things in the world open: a container's grid (gamefixes: a free-standing window of its own beside the
 * inventory, never part of it) and a locker's storage.
 */
final class Windows {
    private Windows() { }

    static void register(Hud hud) {
        hud.add(new ContainerWin(hud));
        hud.add(new VaultWin(hud));
    }

    static abstract class Win extends Fragment {
        final float ww, wh;
        Win(String id, float ww, float wh) { super(id); this.ww = ww; this.wh = wh; fadeIn = 0.1f; fadeOut = 0.15f; }
        @Override public float width() { return ww; }
        @Override public float height() { return wh; }
        /** A free-standing window's card, title and close button; returns the content's top. */
        float card(Ui2D ui, String title, float x, float y) { return cardOf(ui, title, x, y, wh); }
        float lookCard(Ui2D ui, Look look, Container c, float x, float y) { return lookCardOf(this, ui, look, c, x, y); }
        float cardOf(Ui2D ui, String title, float x, float y, float wh) {
            Style.card(ui, x, y, ww, wh);
            ui.text(ui.body, title, x + 12, y + 6, 20, Style.ACCENT);
            if (Style.button(ui, "x", x + ww - 32, y + 7, 24, 22, live)) { hud.win = Hud.Win.NONE; hud.sound("UI_windowclose", 0.4f); }
            ui.rect(x + 12, y + 36, ww - 24, 1, Style.EDGE);
            return y + 46;
        }
    }

    /** Where a detached window stands: left of the inventory's frame, or at the screen's edge when that is too narrow. */
    static void detach(Win w) {
        float room = (w.hud.w - w.hud.frameWidth()) / 2f;
        w.moved = room >= w.ww + 28 ? null : Fragment.Placement.at(Fragment.Anchor.LEFT, 12, Hud.FRAME_Y);
    }

    // ------------------------------------------------------------------ a container: a window of its own, beside the inventory
    static final class ContainerWin extends Win {
        ContainerWin(Hud h) { super("container", 300, 500); }
        @Override protected boolean active() { detach(this); return hud.win == Hud.Win.CONTAINER && hud.container != null; }
        @Override public void draw(Ui2D ui, float x, float y) {
            Container c = hud.container;
            if (c == null) return;
            Rpg g = hud.g;
            boolean theft = c.isTheft(g.player);
            Look look = Look.of(c);
            float top = lookCard(ui, look, c, x, y), ix = x + 12, iw = ww - 24;
            ui.text(theft ? "Owned by " + g.nameOf(c.owner) + ": taking is theft" : c.owner == g.player.id ? "Yours" : "Free to take", ix, top, 11, theft ? Style.BAD : Style.DIM);
            float cs = Math.min(Math.min(30, iw / c.contents.w), (wh - (c.kind.equals("vault") ? 256 : 200)) / c.contents.h);
            backdrop(ui, look, ix, top + 20, cs * c.contents.w, cs * c.contents.h, cs, c.contents.h);
            hud.inventory.drawGrid(ui, c.contents, ix, top + 20, cs, InventoryPanel.Source.CONTAINER);
            // a shelf's boards run across the front of each row, over the cells' lower edge
            if (look == Look.SHELF) for (int r = 1; r <= c.contents.h; r++) { ui.rect(ix - 6, top + 20 + r * cs - 3, cs * c.contents.w + 12, 4, 0xFF9AB0C2); ui.rect(ix - 6, top + 20 + r * cs + 1, cs * c.contents.w + 12, 1, 0xFF4A5662); }
            float by = top + 20 + c.contents.h * cs + 10;
            x = ix;
            // a body: what they still wear, as it is on them - a piece taken comes off the body
            if (c instanceof rpg.objects.Corpse cp) {
                var worn = cp.worn(g);
                ui.text(worn.isEmpty() ? "Wearing nothing worth taking" : "Wearing", x, by, 11, Style.DIM);
                float ws = 40;
                int i = 0;
                for (var slot : worn) {
                    float wx = x + (i % 6) * (ws + 4), wy = by + 16 + (i / 6) * (ws + 4);
                    i++;
                    Style.well(ui, wx, wy, ws, ws);
                    var npc = cp.npc(g);
                    var st = npc == null ? null : npc.eq.get(slot);
                    if (st == null) continue;
                    hud.itemIcon(ui, st, wx + 2, wy + 2, ws - 4, ws - 4, 1);
                    if (ui.hover(wx, wy, ws, ws)) hud.tooltip(st.def.name + " (" + slot.name().toLowerCase() + ")\nClick to take");
                    if (live && ui.clicked(wx, wy, ws, ws)) g.interact.request(g.player, cp, "takeworn:" + slot.name());
                }
                by += 16 + ((worn.size() + 5) / 6) * (ws + 4) + 8;
            }
            // two take-alls (gamefixes): the gear (anything worn or wielded, and what is still on a body) and the rest
            if (!c.kind.equals("pockets")) {
                boolean gear = c instanceof rpg.objects.Corpse cp2 && !cp2.worn(g).isEmpty() || c.contents.stacks().stream().anyMatch(s -> s.def.equippable());
                boolean rest = c.contents.stacks().stream().anyMatch(s -> !s.def.equippable());
                float bw = (iw - 8) / 2;
                if (Style.button(ui, "Take All Equipment", ix, by, bw, 28, live && gear)) g.interact.request(g.player, c, "takeall:equipment");
                if (Style.button(ui, "Take All Items", ix + bw + 8, by, bw, 28, live && rest)) g.interact.request(g.player, c, "takeall:items");
                by += 36;
            }
            // a locker (gamefixes): everything carried into it in one go
            if (c.kind.equals("vault")) {
                boolean carrying = g.player.grids().stream().anyMatch(grid -> !grid.stacks().isEmpty());
                if (Style.button(ui, "Move All", ix, by, iw, 28, live && carrying)) {
                    var r = g.interact.request(g.player, c, "depositall");
                    if (r.rejected()) g.chat.add(r.reason(), rpg.Chat.Kind.WARN);
                }
                if (ui.hover(ix, by, iw, 28)) hud.tooltip("Move everything in your inventory into storage\n(what you wear stays on you)");
                by += 36;
            }
            ui.text(String.format("%.1f kg inside", c.contents.weight()), ix, by + 2, 12, Style.FAINT);
        }
    }

    /**
     * (gamefixes: every container looked the same) What is being gone through, and so how its window looks: a body
     * searched, pockets picked, a crate, a shelf, a till's drawer, or any other storage.
     */
    enum Look {
        BODY("Searching a body", 0xFFB04A3C), POCKETS("Picking pockets", 0xFFE0A23C), CRATE("Crate", 0xFFB88A52),
        SHELF("Shelf", 0xFF8FA6B8), REGISTER("Cash drawer", 0xFF6FBF73), STORAGE("Storage", 0xFF7DB9E8);
        final String what; final int accent;
        Look(String what, int accent) { this.what = what; this.accent = accent; }
        static Look of(Container c) {
            if (c instanceof rpg.objects.Corpse) return BODY;
            if (c.kind.equals("pockets")) return POCKETS;
            String n = (c.def + " " + c.name).toLowerCase(java.util.Locale.ROOT);
            if (n.contains("crate") || n.contains("pallet") || n.contains("box")) return CRATE;
            if (n.contains("shelf") || n.contains("shelv") || n.contains("rack")) return SHELF;
            if (n.contains("register") || n.contains("till") || n.contains("cash")) return REGISTER;
            return STORAGE;
        }
    }
    /** The window's card in the look of what is being gone through: its band, its mark, its name and what it is. */
    static float lookCardOf(Win w, Ui2D ui, Look look, Container c, float x, float y) {
        Style.card(ui, x, y, w.ww, w.wh);
        ui.rect(x, y, w.ww, 4, look.accent);
        mark(ui, look, x + 14, y + 12, 28);
        ui.text(ui.body, c.name, x + 50, y + 8, 18, Style.TEXT);
        ui.text(look.what, x + 50, y + 29, 11, look.accent);
        if (Style.button(ui, "x", x + w.ww - 32, y + 9, 24, 22, w.live)) { w.hud.win = Hud.Win.NONE; w.hud.sound("UI_windowclose", 0.4f); }
        ui.rect(x + 12, y + 48, w.ww - 24, 1, Style.EDGE);
        return y + 56;
    }
    /** A small drawn mark for each look (no image files: shapes in the accent colour). */
    static void mark(Ui2D ui, Look look, float x, float y, float s) {
        int c = look.accent, dark = 0xFF14171B;
        ui.roundRect(x, y, s, s, 5, 0xFF1C2026);
        switch (look) {
            case BODY -> { ui.disc(x + s / 2, y + s * 0.3f, s * 0.16f, c); ui.roundRect(x + s * 0.28f, y + s * 0.48f, s * 0.44f, s * 0.38f, 4, c); }
            case POCKETS -> { ui.roundRect(x + s * 0.22f, y + s * 0.28f, s * 0.56f, s * 0.52f, 5, c); ui.rect(x + s * 0.22f, y + s * 0.4f, s * 0.56f, 2, dark); }
            case CRATE -> { ui.rect(x + s * 0.18f, y + s * 0.22f, s * 0.64f, s * 0.56f, c); for (int i = 1; i < 3; i++) ui.rect(x + s * 0.18f, y + s * (0.22f + 0.187f * i), s * 0.64f, 2, dark); ui.line(x + s * 0.2f, y + s * 0.76f, x + s * 0.8f, y + s * 0.24f, 2, dark); }
            case SHELF -> { for (int i = 0; i < 3; i++) ui.rect(x + s * 0.16f, y + s * (0.3f + 0.22f * i), s * 0.68f, 3, c); ui.rect(x + s * 0.16f, y + s * 0.2f, 3, s * 0.64f, c); ui.rect(x + s * 0.81f, y + s * 0.2f, 3, s * 0.64f, c); }
            case REGISTER -> { ui.rect(x + s * 0.16f, y + s * 0.48f, s * 0.68f, s * 0.32f, c); for (int i = 1; i < 4; i++) ui.rect(x + s * (0.16f + 0.17f * i), y + s * 0.5f, 2, s * 0.28f, dark); ui.rect(x + s * 0.3f, y + s * 0.22f, s * 0.4f, s * 0.2f, c); }
            default -> { ui.rect(x + s * 0.2f, y + s * 0.26f, s * 0.6f, s * 0.5f, c); ui.rect(x + s * 0.2f, y + s * 0.26f, s * 0.6f, s * 0.12f, dark); }
        }
    }
    /** Behind the grid: a crate's planks, a shelf's boards under each row, a drawer's tray and dividers, a body's dark cloth. */
    static void backdrop(Ui2D ui, Look look, float x, float y, float w, float h, float cs, int rows) {
        switch (look) {
            case CRATE -> {
                ui.rect(x - 6, y - 6, w + 12, h + 12, 0xFF5A3E24);
                for (float py = y - 6; py < y + h + 6; py += 14) ui.rect(x - 6, py, w + 12, 1, 0xFF3E2A18);
                ui.rect(x - 6, y - 6, 4, h + 12, 0xFF7A5634); ui.rect(x + w + 2, y - 6, 4, h + 12, 0xFF7A5634);
            }
            case SHELF -> {
                ui.rect(x - 6, y - 4, w + 12, h + 8, 0xFF2A3036);
                for (int r = 1; r <= rows; r++) ui.rect(x - 6, y + r * cs - 2, w + 12, 4, 0xFF8FA6B8);
            }
            case REGISTER -> {
                ui.rect(x - 6, y - 6, w + 12, h + 12, 0xFF3A4046);
                ui.border(x - 6, y - 6, w + 12, h + 12, 2, 0xFF6A7078);
            }
            case BODY, POCKETS -> ui.rect(x - 4, y - 4, w + 8, h + 8, look == Look.BODY ? 0xFF2A1A1A : 0xFF2A2418);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ a locker: the centre of its window
    /**
     * Locked storage (gamefixes: the storage itself takes centre stage): its name across the top with the room left;
     * the grid, large, in the middle - drag into it from the pack on the right, or out of it; and under it the two
     * errands one comes to a locker for in one press: put away everything carried, take everything out.
     */
    static final class VaultWin extends Win {
        VaultWin(Hud h) { super("vault", Hud.VAULT_W, Hud.FH + 120); }
        @Override protected boolean active() { return hud.vaultOpen(); }
        @Override public void draw(Ui2D ui, float x, float y) {
            Container c = hud.container;
            if (c == null) return;
            Rpg g = hud.g;
            Style.card(ui, x, y, ww, wh);
            ui.text(ui.heading, c.name, x + 20, y + 12, 26, Style.ACCENT);
            ui.text("Locked storage - only you can open it", x + 22, y + 44, 13, Style.DIM);
            if (Style.button(ui, "x", x + ww - 36, y + 12, 26, 26, live)) { hud.win = Hud.Win.NONE; hud.sound("UI_windowclose", 0.4f); }
            // what is held
            int used = c.contents.stacks().size(), cells = c.contents.size();
            float ix = x + 330;
            ui.text(used + " of " + cells + " spaces used", ix + 28, y + 40, 11, Style.DIM);
            Style.bar(ui, ix + 28, y + 56, 230, 4, used / (float) Math.max(1, cells), used > cells * 0.9f ? Style.BAD : Style.GOOD);
            Style.rule(ui, x + 12, y + 74, ww - 24);
            // the storage, large
            float gw = ww - 40, gh = wh - 74 - 26 - 64;
            float cs = Math.min(Math.min(56, gw / c.contents.w), gh / c.contents.h);
            float gx = x + (ww - cs * c.contents.w) / 2, gy = y + 86;
            Style.well(ui, gx - 4, gy - 4, cs * c.contents.w + 8, cs * c.contents.h + 8);
            hud.inventory.drawGrid(ui, c.contents, gx, gy, cs, InventoryPanel.Source.CONTAINER);
            // the two errands
            float by = y + wh - 56, bw = (ww - 24 - 8) / 2;
            boolean carrying = g.player.grids().stream().anyMatch(grid -> !grid.stacks().isEmpty());
            boolean held = !c.contents.isEmpty();
            if (Style.button(ui, "Deposit Inventory", x + 12, by, bw, 34, live && carrying)) { var r = g.interact.request(g.player, c, "depositall"); if (r.rejected()) g.chat.warn(r.reason()); }
            if (Style.button(ui, "Withdraw All", x + 20 + bw, by, bw, 34, live && held)) { var r = g.interact.request(g.player, c, "takeall:items"); var r2 = g.interact.request(g.player, c, "takeall:equipment"); if (r.rejected() && r2.rejected()) g.chat.warn(r.reason()); }
            if (ui.hover(x + 12, by, bw, 34)) hud.tooltip("Everything in your pack into storage\n(what you wear stays on you)");
            if (ui.hover(x + 20 + bw, by, bw, 34)) hud.tooltip("Everything in storage back into your pack, as far as it fits");
            ui.text("Drag between storage and your pack; right-click a thing for more.", x + 12, y + wh - 16, 11, Style.FAINT);
        }
    }
}
