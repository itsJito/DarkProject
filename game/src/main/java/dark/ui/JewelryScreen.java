package dark.ui;

import dark.econ.Money;
import dark.econ.Stores;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.item.ItemStack;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/** Fool's Fortune, a tray at a time. */
public final class JewelryScreen extends ShopFrame {
    private static final int GOLD = 0xFFE0B65A;
    public JewelryScreen(Rpg g) { super(g, g.city.stores.get("jeweler").name); }
    private Stores.Store store() { return city.stores.get("jeweler"); }
    @Override protected int accent() { return GOLD; }
    @Override protected String kicker() { return "Jeweler"; }
    @Override protected String[] tabs() { return new String[]{"Rings", "Chains", "Amulets"}; }
    private static final String[] KIND = {"_ring", "_necklace", "_amulet"};
    @Override protected List<Row> rows() {
        List<Row> out = new ArrayList<>();
        for (Stores.Line l : store().lines.values()) if (l.sku.endsWith(KIND[tab]) && l.def() != null)
            out.add(new Row(l.sku, l.name(), l.qty > 0 ? "$" + String.format("%,d", l.price) : "Sold", false, l.qty > 0, l.qty > 0 ? Style.DIM : Style.BAD, null));
        return out;
    }
    @Override protected boolean rowIcon(Ui2D ui, Row r, float x, float y, float s, boolean on) { if (g.ui == null) return false; g.ui.itemIcon(ui, new ItemStack(store().line(r.key()).def(), 1), x, y, s, s, r.enabled() ? 1 : .4f); return true; }
    @Override protected void preview(Ui2D ui, float x, float y, float w, float h, Row r) {
        Stores.Line l = store().line(r.key());
        if (l == null || l.def() == null) return;
        long tax = city.money.tax.sales(l.price), total = l.price + tax;
        boolean bank = city.money.routeFor(total) == Money.Route.CHECKING;
        long have = bank ? city.money.checkingOf(city.me) : city.money.pocketOf(city.me);
        // velvet under a lamp
        float px = x + 28, pw = w - 56, bh = h * .56f, cx = px + pw / 2, cy = y + 24 + bh * .5f;
        for (int i = 0; i < 24; i++) ui.rect(px, y + 24 + bh * i / 24f, pw, bh / 24f + 1, mix(0xFF26355C, 0xFF0E1428, i / 23f));
        for (int i = 9; i > 0; i--) ui.disc(cx, cy, bh * .05f * i, 0x0BFFF0C8);
        ui.border(px, y + 24, pw, bh, 2, GOLD); ui.border(px + 7, y + 31, pw - 14, bh - 14, 1, 0x60E0B65A);
        float box = Math.min(bh * .74f, pw * .6f);
        for (int i = 0; i < 6; i++) ui.disc(cx, cy + box * .4f, box * (.32f - i * .045f), 0x12000000);
        if (g.ui != null) g.ui.itemIcon(ui, new ItemStack(l.def(), 1), cx - box / 2, cy - box / 2, box, box, l.qty > 0 ? 1 : .35f);
        ui.roundRect(px + pw - 100, y + 24 + bh - 48, 84, 32, 4, 0xFFF4ECD8); ui.centered(ui.menu, l.qty > 0 ? l.qty + " left" : "Sold", px + pw - 58, y + 24 + bh - 41, 15, 0xFF2A2320);
        float ty = y + 24 + bh + 24;
        ui.text(ui.splash, l.name(), px, ty, Math.min(32, pw * .6f / ui.width(ui.splash, l.name(), 1)), 0xFFEFE8D6);
        ui.right(ui.money, "$" + String.format("%,d", total), px + pw, ty - 2, 32, GOLD);
        ui.text(ui.body, l.def().examine, px, ty + 46, 16, Style.DIM);
        ui.right(ui.body, "$" + String.format("%,d", l.price) + " + $" + tax + " tax", px + pw, ty + 46, 14, Style.DIM);
        ui.rect(px, ty + 80, pw, 1, 0x1CFFFFFF);
        ui.text(ui.menu, bank ? "Checking" : "Cash", px, ty + 96, 16, Style.TEXT);
        ui.right(ui.menu, have >= total ? "$" + String.format("%,d", have - total) + " after" : "$" + String.format("%,d", total - have) + " short", px + pw, ty + 96, 16, have >= total ? Style.CASH : Style.BAD);
    }
    @Override protected List<Action> actions(Row r) {
        Stores.Line l = store().line(r.key());
        if (l == null) return List.of();
        return List.of(new Action("Pay: " + city.money.payLabel(), () -> { city.money.nextPay(); return null; }, city.money.tax.total(l.price) < 1000),
                new Action("Buy", () -> { String why = city.services.buy(store(), l.sku, 1); if (why == null) message = "Bought: " + l.name(); return why; }, l.qty > 0));
    }
}
