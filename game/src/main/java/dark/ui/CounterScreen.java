package dark.ui;

import dark.econ.Stores;
import dark.item.CityItems;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * A shop counter (the diner, the General Store): the store's real lines on one menu, grouped as a menu board is - hot food,
 * snacks, drinks, everyday goods - each with its price and what is left on the shelf. The selected line shows the thing
 * itself, what it does for you (how much of your hunger it takes, what it heals), how many you already carry and what your
 * money comes to after it. Sales go through the counter as ever: stock and money together, or neither.
 */
public final class CounterScreen extends ShopFrame {
    private static final String PAY = "Pay: ";
    private final String storeId;

    public CounterScreen(Rpg g, String storeId) {
        super(g, g.city.stores.get(storeId).name);
        this.storeId = storeId;
    }

    private Stores.Store store() { return city.stores.get(storeId); }
    private boolean diner() { return storeId.equals("diner"); }

    @Override protected int accent() { return diner() ? 0xFFEA6A52 : 0xFF62C6A2; }
    @Override protected String kicker() { return diner() ? "Counter service" : "Corner shop"; }
    @Override protected String subtitle() {
        if (city.stores.discounted(store(),city.me)) return "Officer discount applied to food and drinks (" + city.stores.officerDiscount + "%, rounded to whole dollars).";
        return diner() ? "Cooked to order and paid at the counter. Whatever runs out is gone until the next delivery."
                : "Everyday goods off the shelves, paid at the till. What is on the shelf is all there is until the next delivery.";
    }
    @Override protected String[] tabs() { return new String[]{diner() ? "Menu" : "Shelves"}; }

    private static String group(ItemDef d, boolean diner) {
        if (CityItems.drink(d)) return "Drinks";
        Float n = CityItems.NUTRITION.get(d.id);
        if (n != null) return n >= 0.3f ? (diner ? "Hot food" : "Food") : "Snacks";
        return "Everyday goods";
    }

    @Override protected List<Row> rows() {
        List<Row> out = new ArrayList<>();
        String[] order = {"Hot food", "Food", "Snacks", "Drinks", "Everyday goods"};
        for (String grp : order) {
            List<Row> in = new ArrayList<>();
            for (Stores.Line l : store().lines.values()) {
                ItemDef d = l.def();
                if (d == null || !group(d, diner()).equals(grp) || CityItems.cocktail(d) && !dark.ai.Nightlife.ON) continue;
                boolean left = l.qty > 0;
                in.add(new Row(l.sku, l.name(), left ? "$" + String.format("%,d", city.stores.quote(store(),city.me,l,1)) : "Sold out", false, left, left ? Style.DIM : Style.BAD, null));
            }
            if (in.isEmpty()) continue;
            out.add(Row.header(grp));
            out.addAll(in);
        }
        return out;
    }

    @Override protected boolean rowIcon(Ui2D ui, Row r, float x, float y, float s, boolean on) {
        Stores.Line l = store().line(r.key());
        if (l == null || l.def() == null || g.ui == null) return false;
        if (diner() && dish(ui, l.sku, x + s / 2, y + s / 2, s)) return true;
        g.ui.itemIcon(ui, new ItemStack(l.def(), 1), x, y, s, s, r.enabled() ? 1 : 0.4f);
        return true;
    }

    @Override protected void preview(Ui2D ui, float x, float y, float w, float h, Row r) {
        Stores.Line l = store().line(r.key());
        if (l == null || l.def() == null) return;
        ItemDef d = l.def();
        int acc = accent();
        float px = x + 28, pw = w - 56;
        // the thing itself on a lit card
        float box = Math.min(190, h * 0.34f);
        for (int i = 0; i < 10; i++) ui.rect(px, y + 28 + box * i / 10f, box, box / 10f + 1, mix(0xFF1D2229, 0xFF101215, i / 9f));
        for (int i = 0; i < 6; i++) { float k = 1 - i / 6f; ui.roundRect(px + box * (0.5f - 0.4f * k), y + 28 + box * (0.5f - 0.4f * k), box * 0.8f * k, box * 0.8f * k, 30 * k, 0x08FFFFFF); }
        ui.border(px, y + 28, box, box, 1, 0x1EFFFFFF);
        if (g.ui != null && !(diner() && dish(ui, d.id, px + box / 2, y + 28 + box / 2, box * .88f))) g.ui.itemIcon(ui, new ItemStack(d, 1), px + 18, y + 46, box - 36, box - 36, l.qty > 0 ? 1 : 0.4f);
        if (diner()) {
            ui.ring(px + box / 2, y + 28 + box / 2, box * .46f, 2, acc);
            ui.ring(px + box / 2, y + 28 + box / 2, box * .43f, 1, 0x78FFFFFF);
        }
        // the name, its group, its price
        float tx = px + box + 26, tw = pw - box - 26;
        ui.text(ui.body, group(d, diner()).toUpperCase(), tx, y + 34, 12, acc);
        ui.text(ui.splash, d.name, tx, y + 54, Math.min(30, tw / ui.width(ui.splash, d.name, 1)), 0xFFE9E6DA);
        // the shelf price, and the sales tax added at the till
        long price = city.stores.quote(store(),city.me,l,1);
        long tax = city.money.tax.sales(price);
        boolean bank = city.money.routeFor(price + tax) == dark.econ.Money.Route.CHECKING;
        ui.text(ui.money, "$" + String.format("%,d", price + tax), tx, y + 92, 28, acc);
        String route = bank ? "Checking" : "Cash";
        String breakdown = "$" + price + " + $" + tax + " tax   /   " + route;
        ui.text(ui.menu, breakdown, tx, y + 128, Math.min(15, tw / ui.width(ui.menu, breakdown, 1)), Style.TEXT);
        float yy = y + 28 + box + 26;
        if (d.examine != null && !d.examine.isEmpty()) yy += ui.wrap(d.examine, px, yy, pw, 16, Style.DIM) + 18;
        // what it does for you, read from the item itself
        Float fill = CityItems.NUTRITION.get(d.id);
        float sw = Math.min(760, pw);
        if (fill != null) { meter(ui, "Takes off your hunger", px, yy, sw, fill, String.format("%.0f%%", fill * 100), acc); yy += 34; }
        var m = CityItems.meal(d);
        if (m.hp() > 0) { meter(ui, "Health", px, yy, sw, m.hp() / 100f, "+" + m.hp(), Style.GOOD); yy += 34; }
        if (m.stamina() > 0) { meter(ui, "Stamina", px, yy, sw, m.stamina() / 100f, "+" + m.stamina(), Style.GOOD); yy += 34; }
        if (m.focus() > 0 && city.focus.unlocked) { meter(ui, "Focus", px, yy, sw, m.focus() / 100f, "+" + m.focus(), Style.GOOD); yy += 34; }
        int cap = Math.max(l.qty, Math.max(1, store().restockTo));
        meter(ui, "On the shelf", px, yy, sw, l.qty / (float) cap, l.qty > 0 ? String.valueOf(l.qty) : "none", l.qty > 3 ? Style.TEXT : l.qty > 0 ? Style.WARN : Style.BAD);
        yy += 44;
        // the facts of the sale
        ui.rect(px, yy, sw, 1, 0x1CFFFFFF); yy += 16;
        int have = g.player.count(d);
        long cash = bank ? city.money.checkingOf(city.me) : city.money.pocketOf(city.me), after = cash - city.money.tax.total(price);
        fact(ui, "You carry", have == 0 ? "none" : String.valueOf(have), px, yy, sw, Style.TEXT); yy += 28;
        fact(ui, route + " after one", after >= 0 ? "$" + String.format("%,d", after) : "$" + String.format("%,d", -after) + " short", px, yy, sw, after >= 0 ? Style.CASH : Style.BAD);
    }

    /** The four illustrated menu items, scaled for both the menu and the plate. */
    private static boolean dish(Ui2D ui, String sku, float x, float y, float size) {
        float u = size / 40;
        int bun = 0xFFEAA855, toast = 0xFFB76631, cream = 0xFFFFEDC1, yolk = 0xFFFFBE32;
        switch (sku) {
            case "burger" -> {
                ui.roundRect(x - 14*u, y + 5*u, 28*u, 7*u, 3*u, toast);
                ui.roundRect(x - 14*u, y + 5*u, 28*u, 5*u, 2*u, bun);
                ui.roundRect(x - 15*u, y, 30*u, 7*u, 3*u, 0xFF713624);
                ui.tri(x - 14*u, y, x + 14*u, y, x + 5*u, y + 5*u, yolk);
                ui.rect(x - 13*u, y - 3*u, 26*u, 3*u, 0xFFC63926);
                for (int i = -4; i <= 4; i++) ui.disc(x + i*3.2f*u, y - (3 + (i & 1))*u, 2.6f*u, 0xFF80AD46);
                ui.roundRect(x - 14*u, y - 12*u, 28*u, 9*u, 4.5f*u, bun);
                ui.rect(x - 14*u, y - 7*u, 28*u, 3*u, bun);
                for (int i = -3; i <= 3; i++) ui.disc(x + 3*i*u, y - (8 + (i & 1)*2)*u, .65f*u, cream);
            }
            case "coffee" -> {
                ui.roundRect(x - 9*u, y - 8*u, 18*u, 23*u, 3*u, cream);
                ui.rect(x - 10*u, y - 5*u, 20*u, 13*u, 0xFFB96134);
                ui.disc(x, y + u, 4*u, 0xFF513123);
                ui.line(x - u, y + 4*u, x + u, y - 2*u, u, cream);
                ui.roundRect(x - 10*u, y - 12*u, 20*u, 4*u, 2*u, 0xFF91664C);
                ui.rect(x - 12*u, y - 10*u, 24*u, 3*u, 0xFF503323);
            }
            case "donut" -> {
                ui.ring(x, y + 2*u, 14*u, 10*u, toast);
                ui.ring(x, y, 14*u, 10*u, bun);
                ui.ring(x, y - u, 13*u, 8*u, 0xFFF5769F);
                for (int i = 0; i < 18; i++) {
                    double a = i * Math.PI / 9;
                    float r = (7 + (i % 2)*3)*u, dx = x + r*(float)Math.cos(a), dy = y - u + r*(float)Math.sin(a);
                    ui.line(dx, dy, dx + 1.4f*u, dy + (i % 2 == 0 ? u : -u), u, i % 3 == 0 ? yolk : i % 3 == 1 ? cream : 0xFF52C6C8);
                }
            }
            case "meal" -> {
                ui.disc(x, y, 16*u, 0xFFABC0C3);
                ui.disc(x, y - u, 15*u, cream);
                ui.ring(x, y - u, 13*u, .6f*u, 0xFF72908D);
                for (int i = 0; i < 3; i++) {
                    ui.roundRect(x - 10*u, y + i*2.7f*u, 17*u, 2.6f*u, u, 0xFF9B412C);
                    ui.rect(x - 9*u, y + i*2.7f*u + u, 14*u, .6f*u, 0xFFF9AD81);
                }
                for (int i : new int[]{-1, 1}) {
                    ui.disc(x + i*5*u, y - 5*u, 5.5f*u, 0xFFFFFFFF);
                    ui.disc(x + i*5*u, y - 5*u, 2.7f*u, yolk);
                }
            }
            default -> { return false; }
        }
        return true;
    }

    private static void meter(Ui2D ui, String label, float x, float y, float w, float share, String value, int color) {
        ui.text(ui.body, label, x, y, 14, Style.DIM);
        float bx = x + 190, bw = w - 190 - 56;
        ui.roundRect(bx, y + 4, bw, 10, 3, 0x2CFFFFFF);
        float s = Math.max(0, Math.min(1, share));
        if (s > 0) ui.roundRect(bx, y + 4, Math.max(6, bw * s), 10, 3, color);
        ui.right(ui.body, value, x + w, y + 1, 14, color);
    }
    private static void fact(Ui2D ui, String label, String value, float x, float y, float w, int color) {
        ui.text(ui.body, label, x, y, 15, Style.DIM);
        ui.right(ui.menuHover, value, x + w, y, 15, color);
    }

    @Override protected List<Action> actions(Row r) {
        Stores.Line l = store().line(r.key());
        if (l == null) return List.of();
        List<Action> a = new ArrayList<>();
        a.add(new Action(PAY + city.money.payLabel(), () -> { city.money.nextPay(); return null; }, true));
        var bar = city.smart.counters.barOf(storeId); if (bar != null && CityItems.cocktail(l.def())) { a.add(new Action("Order", () -> bar.order(l.sku), l.qty > 0)); return a; }   // Simon: that one gets mixed first
        if (l.qty >= 3) a.add(new Action("Buy 3", () -> city.services.buy(store(), l.sku, 3), true));
        a.add(new Action("Buy", () -> city.services.buy(store(), l.sku, 1), l.qty > 0));
        return a;
    }
    @Override protected void onDone(Action a) {
        if (a.label().startsWith(PAY)) { message = PAY + city.money.payLabel() + "."; return; }
        Stores.Line l = store().line(selected);
        if (l != null) message = (a.label().equals("Buy 3") ? "Bought 3 x " : "Bought: ") + l.name() + ".";
    }
}
