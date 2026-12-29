package dark.ui;

import dark.City;
import dark.econ.Haggle;
import dark.econ.Haggle.Band;
import dark.econ.Haggle.Choice;
import dark.econ.Haggle.Move;
import dark.econ.Haggle.Reaction;
import dark.econ.Haggle.Round;
import dark.econ.Market.Dealer;
import dark.talk.LineBook;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.ui.Cue;
import rpg.ui.Dialog;
import rpg.ui.Hud;
import rpg.ui.Ui2D;

/** Two people and a price. Chris does the math, this is they face while he does it. */
public final class HaggleBoard {
    /** The little ones. Yes and Offer sit over 'em, big, 'cause that's all anybody presses. */
    private static final Move[] REST = {Move.FIRM, Move.QUANTITY, Move.PITCH, Move.SWEETEN, Move.BUNDLE, Move.WALK};
    private static final int INK = 0xF517120E, SIDE = 0xFF231A14, CREAM = 0xFFF4E9D8, DIM = 0xFFB09F8A, GOLD = 0xFFE9B44C, RULE = 0x30F4E9D8;
    private static final float TALK = 270;
    private final Rpg g; private final City city; private final Dealer dealer; private final Npc buyer; private final java.util.function.Consumer<Dialog> show;
    private Haggle h;
    private record Button(String label, String side, boolean off, boolean big) {}
    private final List<Button> buttons = new ArrayList<>();
    private String asking;   // null: the whole list. Else what "how much" we're picking
    /** How many frames somebody really had this in front of 'em. First time out all 17 checks passed and it never showed up once. */
    public int drawn;
    private int read = -1; private final List<String> said = new ArrayList<>();

    public HaggleBoard(Rpg g, City city, Dealer dealer, java.util.function.Consumer<Dialog> show) { this.g = g; this.city = city; this.dealer = dealer; this.buyer = null; this.show = show; }
    /** Chris: your corner. Somebody walked up, you already know what they want, so no list and no Buy. */
    public HaggleBoard(Rpg g, City city, Npc buyer, java.util.function.Consumer<Dialog> show) { this.g = g; this.city = city; this.dealer = null; this.buyer = buyer; this.show = show; }
    private Npc who() { return dealer == null ? buyer : city.market.npc(dealer); }
    private String name() { return dealer == null ? city.klasp.social.introduced(buyer) ? buyer.name : "Customer" : dealer.name; }
    public void open(Haggle x) { h = x; read = -1; table(); }

    /** What they got, or what they'd take off you. */
    public void browse(boolean buying) {
        String why = city.market.unavailable(dealer); if (why != null) { city.notices.refuse(why); return; }
        h = null; asking = buying ? "Buy" : "Sell"; Dialog d = page();
        for (String id : dealer.catalog) {
            var c = city.market.commodities.get(id); int n = buying ? city.market.stock(dealer, id) : city.market.carried(id); String no = city.market.refusal(dealer, id, buying);
            add(d, c.name(), no != null ? no : dark.econ.Drug.of(c.def()).measure(n), no != null, () -> { if (no != null) { city.notices.refuse(no); browse(buying); } else open(id, 1, buying); });
        }
        add(d, buying ? "Sell" : "Buy", "", false, () -> browse(!buying)); leave(d); show.accept(d);
    }
    /** Null back from them: it says why, and that's that. Same deal's still on? You're right where you left it. */
    public boolean open(String commodity, int units, boolean buying) {
        Haggle x = city.market.haggle(dealer, commodity, units, buying); if (x == null) { city.notices.refuse(city.market.refusal(dealer, commodity, buying)); return false; }
        h = x; read = -1; table(); return true;
    }
    public Haggle deal() { return h; }

    private Dialog page() { Dialog d = new Dialog(name(), ""); Npc n = who(); d.npc = n == null ? 0 : n.id; d.haggle = this; buttons.clear(); return d; }
    private void add(Dialog d, String label, String side, boolean off, Runnable r) { buttons.add(new Button(label, side == null ? "" : side, off, false)); d.choice(label, r); }
    private void leave(Dialog d) { buttons.add(new Button("Leave", "", false, h != null)); d.closeChoice("Leave", () -> {}); }

    private void table() {
        asking = null; var v = h.view(); Dialog d = page(); String off = h.interrupted();
        if (off != null) city.notices.refuse(off);
        else if (v.over() && v.agreed() > 0) { buttons.add(new Button(v.buying() ? "Pay" : "Hand over", "$" + v.agreed(), false, true)); d.closeChoice("Pay", this::shake); }
        else if (!v.over()) {
            // one yes, not two. They came down, that's the one you'd say yes to. Can't do it right now? Then it ain't up there
            var can = new EnumMap<Move, Choice>(Move.class); for (Choice c : h.moves()) if (c.open()) can.put(c.move(), c);
            Choice yes = can.getOrDefault(Move.TAKE, can.get(Move.STANDARD)), bid = can.get(Move.COUNTER);
            if (yes != null) { buttons.add(new Button("Accept", yes.argNames().getFirst(), false, true)); d.choice("Accept", () -> go(yes.move(), 0)); }
            if (bid != null) { buttons.add(new Button("Offer", "", false, true)); d.choice("Offer", () -> pick(bid)); }
            for (Move m : REST) { Choice c = can.get(m); if (c != null) add(d, c.label(), "", false, () -> { if (c.args().isEmpty()) go(m, 0); else pick(c); }); }
        }
        if (off != null || v.over()) leave(d);
        show.accept(d);
    }
    private void pick(Choice c) {
        asking = c.label(); Dialog d = page();
        for (int i = 0; i < c.args().size(); i++) { int arg = c.args().get(i); String[] say = c.argNames().get(i).split("  "); add(d, say[say.length - 1], say.length > 1 ? say[0] : "", false, () -> go(c.move(), arg)); }
        add(d, "Back", "", false, this::table); show.accept(d);
    }
    private void go(Move m, int arg) {
        Round r = h.make(m, arg); if (r != null && m != Move.WALK) { String s = lines().getLast(); Npc n = who(); if (!s.isEmpty() && n != null && !h.view().phone()) g.ai.say(n, s); }
        table(); Npc n = who(); if (r == null || r.band() == null || n == null || h.view().phone()) return;
        // the face on the panel's his real one, so let him use it
        n.reply = switch (r.band()) { case EAGER, COMFORTABLE -> Npc.Reply.NOD; case STRETCHING -> Npc.Reply.SHRUG; case INSULTED -> Npc.Reply.SHAKE; }; n.replyAt = g.time + .1;
        rpg.render.Faces.react(g, n, switch (r.band()) { case EAGER, COMFORTABLE -> rpg.render.Faces.Mood.HAPPY; case STRETCHING -> rpg.render.Faces.Mood.DISGUSTED; case INSULTED -> rpg.render.Faces.Mood.ANGRY; }, 4);
    }
    /** Shook on it. Broke or no room? It holds till midnight, go get your money. */
    private void shake() { city.market.shake(h, t -> { if (t.ok()) city.say(t.message()); else { city.notices.refuse(t.message()); table(); } }); }

    /** What they said each round. Comes off the round's own tell, so a saved deal reads back word for word. */
    public List<String> lines() {
        var rounds = h.rounds(); if (read == rounds.size()) return said; said.clear(); read = rounds.size(); String last = "";
        for (Round r : rounds) {
            String s = r.move() == Move.WALK ? "" : LineBook.book().told("haggle." + (r.band() == null ? "phone" : word(r.band())), r.reaction().name().toLowerCase(Locale.ROOT), r.tell(), last);
            said.add(s); if (!s.isEmpty()) last = s;
        }
        return said;
    }
    private static String word(Band b) { return b.name().toLowerCase(Locale.ROOT); }
    public static String mood(Band b) { return b == null ? "" : b.name().charAt(0) + word(b).substring(1); }
    private static final Map<Band, Integer> HUE = new EnumMap<>(Map.of(Band.EAGER, 0xFF8FDC97, Band.COMFORTABLE, 0xFFD9E08A, Band.STRETCHING, 0xFFFFB45E, Band.INSULTED, 0xFFFF7263));

    // ------------------------------------------------------------------ on the screen
    /** No taller than what's in it. It was sittin' on top of the man you're talkin' to. */
    public float height() { return h != null ? TALK : Math.max(178, 58 + (buttons.size() + 2) / 3 * 47); }
    /** Three seconds: what they want, what you said, yes or no. The rest's small. */
    public void draw(Hud hud, Ui2D ui, float x, float y, float w, boolean live) {
        float tall = height(); drawn++; ui.rect(x + 5, y + 7, w, tall, 0x60000000); ui.rect(x, y, w, tall, INK); ui.rect(x, y, 146, tall, SIDE); ui.rect(x, y, w, 3, GOLD);
        Npc n = who(); float a = x + 16, left = x + 166, wide = w - 184;
        Cue.line(ui, ui.menu, name(), a, y + 12, 15, 122, CREAM);
        ui.rect(a, y + 38, 114, 124, 0xFF31261E); if (n != null) hud.portrait(ui, n, a, y + 38, 114);
        if (h == null) { Cue.line(ui, ui.menu, asking, left, y + 14, 20, wide, GOLD); row(hud, ui, 0, buttons.size(), left, y + 50, wide, 3, 41, live); return; }
        var v = h.view(); StringBuilder what = new StringBuilder(); for (var l : v.lines()) what.append(what.isEmpty() ? "" : " + ").append(l.measure()).append(' ').append(l.name()); if (v.sweetener() != null) what.append(" + ").append(v.sweetener());
        if (v.band() != null) { face(ui, v.band(), a + 13, y + 183, 12); Cue.line(ui, ui.menu, mood(v.band()), a + 32, y + 175, 15, 92, HUE.get(v.band())); }
        Cue.line(ui, ui.body, "Trust " + v.trust() + "%", a, y + 208, 13, 114, DIM);
        float mid = wide * .5f, logX = left + mid + 20; Cue.line(ui, ui.menu, what.toString(), left, y + 12, 19, mid - 74, CREAM); Cue.right(ui, ui.body, v.lines().getFirst().grade(), left + mid, y + 16, 13, 70, DIM);
        price(ui, "Theirs", v.counter() > 0 ? v.counter() : v.standard(), left, y + 42, 38, GOLD); price(ui, "Yours", v.ask(), left + mid * .4f, y + 42, 38, CREAM);
        if (v.counter() > 0 && v.counter() != v.standard()) price(ui, "Usual", v.standard(), left + mid * .78f, y + 42, 20, DIM);
        ui.text(ui.body, "Patience", left, y + 110, 13, DIM); float pip = Math.min(24, (mid - 74) / v.patienceMax());
        for (int i = 0; i < v.patienceMax(); i++) { float px = left + 74 + i * pip; if (i < v.patience()) ui.rect(px, y + 113, pip - 5, 9, v.patience() == 1 ? 0xFFFF7263 : GOLD); else ui.border(px, y + 113, pip - 5, 9, 1, DIM); }
        ui.text(ui.body, "Interest", left, y + 131, 13, DIM); ui.rect(left + 74, y + 135, mid - 79, 7, 0xFF3A2E25); ui.rect(left + 74, y + 135, (mid - 79) * v.interest() / 100f, 7, 0xFF8FDC97);
        ui.rect(logX - 11, y + 14, 1, 134, RULE); log(ui, logX, y + 12, left + wide - logX);
        if (asking != null) { ui.rect(left, y + 158, wide, 1, RULE); row(hud, ui, 0, buttons.size(), left, y + 166, wide, 4, 43, live); return; }
        int big = 0; while (big < buttons.size() && buttons.get(big).big) big++;
        if (big > 0) row(hud, ui, 0, big, left, y + 160, wide, big, 50, live); if (big < buttons.size()) row(hud, ui, big, buttons.size(), left, y + 220, wide, buttons.size() - big, 36, live);
    }
    private void row(Hud hud, Ui2D ui, int from, int to, float left, float top, float wide, int cols, float bh, boolean live) {
        float bw = (wide - (cols - 1) * 8) / cols;
        for (int i = from; i < to; i++) {
            Button b = buttons.get(i); int k = i - from; float bx = left + k % cols * (bw + 8), yy = top + k / cols * (bh + 6); boolean hot = live && !b.off && ui.hover(bx, yy, bw, bh);
            ui.rect(bx, yy, bw, bh, hot ? GOLD : b.off ? 0xFF1E1813 : b.big ? 0xFF4A382A : 0xFF33281F); int ink = hot ? 0xFF1A130D : b.off ? 0xFF85786A : CREAM; float size = b.big ? 20 : 14, tx = bx + (b.big ? 14 : 10), ty = yy + (bh - size) / 2 - 1;
            if (i < 5) { ui.text(ui.menu, String.valueOf(i + 1), tx, ty + (size - 13) / 2, 13, hot || b.off ? ink : GOLD); tx += b.big ? 20 : 15; }
            float room = bx + bw - 10 - tx; if (b.side.isEmpty()) { Cue.line(ui, ui.menu, b.label, tx, ty, size, room, ink); }
            else if (b.big) { Cue.line(ui, ui.menu, b.label, tx, ty, size, room * .6f, ink); Cue.right(ui, ui.menu, b.side, bx + bw - 14, ty - 1, 22, room * .4f, hot ? ink : GOLD); }
            else { Cue.line(ui, ui.menu, b.label, tx, yy + 5, 14, room, ink); Cue.line(ui, ui.body, b.side, tx, yy + 22, 12, room, hot || b.off ? ink : DIM); }
            if (live && ui.clicked(bx, yy, bw, bh)) { hud.choose(i); return; }
        }
    }
    private static void price(Ui2D ui, String what, long dollars, float x, float y, float size, int hue) { ui.text(ui.body, what, x, y, 13, DIM); ui.text(ui.menu, dollars > 0 ? "$" + dollars : "-", x, y + 17 + (38 - size) * .6f, size, hue); }
    /** Newest at the bottom, like anybody's texts. As many as fit, whole ones only. */
    private void log(Ui2D ui, float x, float y, float w) {
        var rounds = h.rounds(); var says = lines(); float room = 142; int from = rounds.size(); List<List<String>> rows = new ArrayList<>();
        while (from > 0) { var l = wrap(ui, says.get(from - 1), w - 26, 14); float tall = 20 + l.size() * 18; if (tall > room) break; room -= tall; rows.addFirst(l); from--; }
        for (int i = from; i < rounds.size(); i++) {
            Round r = rounds.get(i); Cue.line(ui, ui.body, did(r), x, y, 12, w, DIM); y += 17; if (r.band() != null && r.move() != Move.WALK) face(ui, r.band(), x + 9, y + 9, 8);
            for (String s : rows.get(i - from)) { ui.text(ui.body, s, x + 26, y, 14, i == rounds.size() - 1 ? CREAM : 0xFFCDBFAD); y += 18; } y += 5;
        }
    }
    private static String did(Round r) { return "You: " + r.move().label + (r.move() == Move.COUNTER ? " " + (r.arg() > 0 ? "+" : "") + r.arg() + "%" : ""); }
    /** Four faces and none of 'em lean on the color: big grin, little grin, flat and sweatin', brows down. */
    private static void face(Ui2D ui, Band b, float cx, float cy, float r) {
        int c = HUE.get(b); float t = Math.max(1.5f, r / 7), e = r * .36f; ui.ring(cx, cy, r, t, c); float d = Math.max(2, r * .2f);
        for (int s : new int[]{-1, 1}) { ui.rect(cx + s * e - d / 2, cy - r * .3f, d, d, c); if (b == Band.INSULTED) ui.line(cx + s * r * .62f, cy - r * .62f, cx + s * r * .16f, cy - r * .36f, t, c); }
        float bend = switch (b) { case EAGER -> .42f; case COMFORTABLE -> .18f; case STRETCHING -> 0; case INSULTED -> -.3f; }, my = cy + r * (b == Band.INSULTED ? .55f : .32f), px = 0, py = 0;
        for (int i = 0; i <= 6; i++) { float u = i / 3f - 1, qx = cx + u * r * .52f, qy = my + (1 - u * u) * bend * r; if (i > 0) ui.line(px, py, qx, qy, t, c); px = qx; py = qy; }
        if (b == Band.STRETCHING) ui.line(cx + r * .74f, cy - r * .7f, cx + r * .74f, cy - r * .3f, t, c);
    }
    private static List<String> wrap(Ui2D ui, String s, float w, float size) {
        List<String> l = new ArrayList<>(); String now = ""; if (s.isEmpty()) return l;
        for (String word : s.split(" ")) { String t = now.isEmpty() ? word : now + " " + word; if (!now.isEmpty() && ui.width(ui.body, t, size) > w) { l.add(now); now = word; } else now = t; }
        l.add(now); return l;
    }
}
