package dark.ui;

import astratto.skaletech.Nameplate;
import dark.City;
import dark.klasp.Social.Feeling;
import dark.role.Roles.Role;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.ui.Cue;
import rpg.ui.Fragment;
import rpg.ui.Hud;
import rpg.ui.Ui2D;

/** Who you're talkin' to, so they ain't gotta tell you theyself. Sits on top of the replies and leaves when the talk does. */
final class TalkCard extends Fragment {
    private final Rpg g; private final City city; private final CityHud home;
    private record Row(String label, List<String> text, int hue) {}
    private long who; private double since; private String name = ""; private String job = ""; private Feeling mood = Feeling.NEUTRAL; private int way; private double moved = 99;
    private final List<Row> rows = new ArrayList<>(); private int hue = Cue.BLUE;
    TalkCard(Rpg g, CityHud home) { super("city.talk"); this.g = g; this.city = g.city; this.home = home; fadeIn = .08f; fadeOut = .18f; }
    private Npc them() { return city.klasp.social.talkingTo(); }
    @Override protected boolean active() { return hud.scene == Hud.Scene.WORLD && g.player.alive && !hud.modal() && !city.klasp.restricted() && them() != null; }
    @Override public float width() { return home.side(250); }
    @Override public float height() {
        float h = home.ts(job.isEmpty() ? 34 : 50) + home.ts(30);
        for (Row r : rows) h += home.ts(r.text.size() * 17 + 5);
        return h;
    }
    private static int hue(Role r) { return switch (r) { case MAFIA -> 0xFFE0C084; case DEMONIOS -> 0xFF6EA8FF; case KINFOLK -> 0xFF8FD694; case YAKUZA -> 0xFFE87D8C; case LAW_ENFORCEMENT -> 0xFF8FC7FF; case MEDICAL_RESPONDER -> 0xFFF2F6FA; case UNION -> 0xFFFFC46B; default -> Cue.BLUE; }; }
    private void read(Ui2D ui, Npc n) {
        if (n.id != who || alpha <= .02f) { who = n.id; since = hud.now; }
        name = city.klasp.nameOf(n); job = n.routine == null || n.routine.title == null ? n.title == null ? "" : n.title : n.routine.title;
        if (job.equals(name)) job = "";
        rows.clear(); float size = home.ts(13), room = width() - home.ts(98);
        var role = city.roles.role(n.id); String rank = role == Role.CIVILIAN ? "" : city.roles.rankName(n.id, role);
        hue = role.faction() || role == Role.LAW_ENFORCEMENT || role == Role.MEDICAL_RESPONDER ? hue(role) : Cue.BLUE;
        if (role.faction()) rows.add(new Row("With", List.of(role.title()), hue));
        if (!rank.isEmpty() && !job.toLowerCase().contains(rank.toLowerCase())) rows.add(new Row("Rank", List.of(rank), Cue.TEXT));
        // what's on the table, if they made an offer
        var d = city.klasp.social.conversation();
        if (d != null) for (String[] s : d.sheet) if (s[1] != null && !s[1].isBlank()) rows.add(new Row(s[0], Cue.wrap(ui, ui.body, s[1], size, room), Cue.TEXT));
        mood = city.klasp.social.feeling(n); way = city.klasp.social.swing(n); moved = city.klasp.social.since();
    }
    static int tint(Feeling f) { return f.level <= -2 ? Cue.RED : f.level < 0 ? Cue.AMBER : f.level == 0 ? Cue.MUTED : Cue.GREEN; }
    @Override public void draw(Ui2D ui, float x, float y) {
        Npc n = them(); if (active() && n != null) read(ui, n);
        if (name.isEmpty()) return;
        boolean calm = hud.settings != null && hud.settings.values.reducedMotion;
        float t = (float) (hud.now - since), w = width(), h = height(), was = ui.alpha, big = home.ts(17), text = home.ts(13), pad = 14;
        y = home.prompts.top - 8 - h; x += (1 - Nameplate.open(t, calm)) * 40;
        Cue.slab(ui, x, y, w, h, hue);
        float head = home.ts(job.isEmpty() ? 34 : 50); Cue.head(ui, x, y, w, head);
        Cue.line(ui, ui.menu, name, x + pad, y + home.ts(7), big, w - pad * 2, Cue.TEXT);
        if (!job.isEmpty()) Cue.line(ui, ui.body, job, x + pad, y + home.ts(28), text, w - pad * 2, Cue.MUTED);
        float ry = y + head + home.ts(5); int i = 0;
        for (Row r : rows) {
            ui.alpha = was * Nameplate.row(t, i++, calm);
            ui.text(ui.body, r.label, x + pad, ry, text, Cue.MUTED);
            for (String s : r.text) { Cue.line(ui, ui.body, s, x + home.ts(84), ry, text, w - home.ts(84) - pad, r.hue); ry += home.ts(17); }
            ry += home.ts(5);
        }
        // the mood: seven little steps, no math
        ui.alpha = was * Nameplate.row(t, i, calm);
        int col = tint(mood); float kick = Nameplate.kick(moved, calm);
        ui.text(ui.body, "Mood", x + pad, ry, text, Cue.MUTED);
        float mw = Cue.line(ui, ui.menu, mood.label, x + home.ts(84), ry, text, w - home.ts(84) - pad - 60, col), px = x + w - pad - 7 * 7, my = ry + text * .6f;
        if (way != 0) { float ax = x + home.ts(84) + mw + 11, r = 4 + kick * 2.5f; int c = way > 0 ? Cue.GREEN : Cue.RED; ui.tri(ax - r, my + way * r * .7f, ax + r, my + way * r * .7f, ax, my - way * r * .8f, c); }
        for (int k = -3; k <= 3; k++) { boolean on = k == mood.level; float s = on ? 6 + kick * 3 : 4; ui.rect(px + (k + 3) * 7 + 2 - s / 2, my - s / 2, s, s, on ? col : 0x50FFFFFF); }
        ui.alpha = was;
    }
}
