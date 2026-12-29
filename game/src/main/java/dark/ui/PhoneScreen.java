package dark.ui;

import dark.City;
import dark.phone.Phone;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.ui.Dialog;
import rpg.ui.Hud;
import rpg.ui.Screen;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * The phone in the hand: the active device drawn at the lower right of the view - its own shell, its own home
 * screen and its own way of moving between views - over the same six applications. Arrow keys move the focus, Enter
 * opens, Backspace goes back one view, then home, then puts the phone away (the mouse works too). The phone opens in
 * 300 ms and closes in 250 ms. The town portal and the contact calls reuse the town's own services: their pages are drawn
 * inside the phone instead of as a dialog. The camera is world-active: the HUD and the phone step aside for the
 * viewfinder, and Enter keeps the frame on the device (ten photographs at most).
 */
public final class PhoneScreen implements Screen {
    /** The logical screen (360 x 640), scaled to fit. */
    static final float LW = 360, LH = 640;
    static final double OPEN = 0.30, CLOSE = 0.25;

    final Rpg g;
    final City city;
    final Hud hud;
    /** The flip phone does its own drawing and has its own buttons. */
    private Brickle flip;
    private boolean brick() { return dev() != null && dev().model == Phone.Model.BRICKLE; }
    Brickle flip() { if (flip == null) flip = new Brickle(this); return flip; }
    /** The same press, in the handset's own voice. */
    private void snd(String name, float gain) {
        if (!brick()) { hud.deviceSound(name, gain); return; }
        switch (name) { case "UIbutton1" -> flip().sound("brickle.select", .5f); case "UIbutton2" -> flip().sound("brickle.back", .5f); case "click_list", "menu_tab_switch" -> flip().sound("brickle.nav", .5f); case "UI_select" -> flip().sound("brickle.shutter", .7f); default -> { } }
    }
    /** A key on the handset, by name. */
    public void press(String key) { flip().key(key); }
    public String typed() { return flip().dialled; }
    void clearTargets() { targets.clear(); }
    void aim(int i, float x, float y, float w, float h) { target(i, x, y, w, h); }
    void touch(float x, float y) { for (Target t : targets) if (x >= t.x && x < t.x + t.w && y >= t.y && y < t.y + t.h) { top().focus = t.index; nav(0, 0, true, false); return; } }
    void emergency() { openApp("contacts"); top().rows.get(0).action().run(); }
    /** The navigation stack: each view is a list page (or home, a gallery, a call, the viewfinder). */
    private final List<View> stack = new ArrayList<>();
    private double openedAt, closingAt = -1, viewAt;
    private boolean done;
    /** Photo thumbnails made for the gallery (released on close). */
    private final java.util.Map<Long, Integer> thumbs = new java.util.HashMap<>();

    enum Kind { HOME, LIST, TEXT, GALLERY, PHOTO, CAMERA, CALL, DRAWER }
    /** One row of a list page. */
    record Row(String label, String sub, int badge, Runnable action, long face) {
        Row(String label, String sub, int badge, Runnable action) { this(label, sub, badge, action, 0); }
    }
    /** A page: what it is, its title, rows, text, focus and scroll. */
    final class View {
        final Kind kind; final String title; String text = ""; final List<Row> rows = new ArrayList<>(); int focus; float scroll; Phone.Photo photo; int tab;
        /** Whose head heads the page (a contact's or an adversary's own face), 0 for none. */
        long face;
        boolean confirming;   // a photo's deletion waits for a second Enter
        Runnable refresh;
        View(Kind kind, String title) { this.kind = kind; this.title = title; }
    }

    public PhoneScreen(Rpg g, City city, Hud hud) {
        this.g = g; this.city = city; this.hud = hud;
        openedAt = hud.now;
        stack.add(new View(Kind.HOME, "Home"));
        if (city.phone.call != null) push(callView());
        city.services.sink = this::page;
    }

    Phone.Device dev() { return city.phone.device(); }
    View top() { return stack.get(stack.size() - 1); }
    void push(View v) { stack.add(v); viewAt = hud.now; snd("UIbutton1", 0.3f); }
    void pop() {
        if (top().kind == Kind.CAMERA) leaveCamera();
        if (stack.size() > 1) { stack.remove(stack.size() - 1); viewAt = hud.now; snd("UIbutton2", 0.3f); if (top().refresh != null) top().refresh.run(); }
        else if (!brick() || !flip().back()) close();
    }
    public boolean atHome() { return stack.size() == 1 && (flip == null || !brick() || !flip.menu && flip.dialled.isEmpty()); }
    void home() { if (top().kind == Kind.CAMERA) leaveCamera(); while (stack.size() > 1) stack.remove(stack.size() - 1); viewAt = hud.now; }
    void close() { if (closingAt < 0) { closingAt = hud.now; snd("UI_windowclose", 0.4f); } }

    @Override public boolean closed() { return done || dev() == null; }
    @Override public boolean escape() { if (top().kind == Kind.CAMERA) { pop(); return true; } return false; }
    @Override public boolean hidesWorldHud() { return top().kind == Kind.CAMERA; }
    /** The world never waits for the phone: browsing, calls and the camera all run in world time. */
    @Override public boolean worldActive() { return true; }
    @Override public void onClose() {
        if (top().kind == Kind.CAMERA) leaveCamera();
        g.player.phoneUp = 0; g.player.phoneFlip = false;
        city.services.sink = null;
        releaseTextures();
        if (city.hud != null) city.hud.moneyRequested = false;
    }

    // ------------------------------------------------------------------ input
    private static String ok(int dx, int dy, boolean confirm) { return confirm ? "ok" : dx < 0 ? "left" : dx > 0 ? "right" : dy < 0 ? "up" : "down"; }
    @Override public boolean nav(int dx, int dy, boolean confirm, boolean back) {
        if (closingAt >= 0) return true;
        View v = top();
        if (brick()) { if (back) flip().press("clear"); else flip().press(ok(dx, dy, confirm)); }
        if (back) {
            if (v.kind == Kind.PHOTO && v.confirming) v.confirming = false;
            else pop();
            return true;
        }
        switch (v.kind) {
            case HOME -> {
                if (brick()) return flip().nav(v, dx, dy, confirm);
                int cols = dev().model == Phone.Model.PANE ? (dev().largeTiles ? 1 : 2) : 3;
                int n = Phone.APPS.length;
                if (dx != 0) v.focus = Math.floorMod(v.focus + dx, n);
                if (dy != 0) {
                    int f = v.focus + dy * cols;
                    if (dev().model == Phone.Model.AURORA && f >= n) { push(drawer()); return true; }
                    if (f >= 0 && f < n) v.focus = f;
                }
                if (confirm) openApp(Phone.APPS[v.focus]);
            }
            case CAMERA -> { if (confirm) capture(); if (dy != 0) zoom = Math.max(1, Math.min(4, zoom - dy * 0.5f)); if (dx < 0) selfie(!selfie); if (dx > 0) { lens = (lens + 1) % 3; snd("click_list", .3f); } }
            case CALL -> {
                var c = city.phone.call;
                if (c == null) { pop(); return true; }
                if (c.state == Phone.CallState.RINGING) { if (dx != 0) v.focus = 1 - v.focus; if (confirm) { if (v.focus == 0) { city.phone.accept(); } else { city.phone.decline(); pop(); } } }
                else if (confirm) { city.phone.decline(); pop(); }
            }
            case PHOTO -> {
                // deleting asks first: Enter, then Enter again; Backspace cancels the question before leaving
                if (confirm && v.photo != null) {
                    if (!v.confirming) { v.confirming = true; snd("UIbutton2", 0.3f); }
                    else { city.phone.delete(dev(), v.photo); city.notices.post("Photo deleted."); pop(); }
                }
            }
            default -> {
                int n = v.rows.size();
                if (v.kind == Kind.GALLERY) { n = dev().photos.size(); if (dx != 0) v.focus = Math.floorMod(v.focus + dx, Math.max(1, n)); if (dy != 0) v.focus = Math.max(0, Math.min(n - 1, v.focus + dy * (brick() ? 1 : 3))); if (confirm && n > 0) push(photoView(dev().photos.get(v.focus))); return true; }
                if (n > 0 && dy != 0) { v.focus = Math.floorMod(v.focus + dy, n); snd("click_list", 0.3f); }
                if (dx != 0 && v.tab >= 0 && v.refresh != null && "tabs".equals(v.text)) { v.tab = Math.floorMod(v.tab + dx, TOWN_TABS.length); v.refresh.run(); snd("menu_tab_switch", 0.45f); }
                if (confirm && n > 0) { Row r = v.rows.get(Math.min(v.focus, n - 1)); if (r.action() != null) r.action().run(); }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ the six apps
    static String label(Phone.Model m, String app) {
        return switch (app) {
            case "contacts" -> m == Phone.Model.PANE ? "people" : "Contacts";
            case "messages" -> m == Phone.Model.PANE ? "messaging" : "Messages";
            case "map" -> m == Phone.Model.PANE ? "maps" : "Map";
            case "town" -> m == Phone.Model.PANE ? "town" : m == Phone.Model.KORE ? "Town" : "Town Hub";
            case "camera" -> m == Phone.Model.PANE ? "camera" : "Camera";
            default -> m == Phone.Model.PANE ? "settings" : "Settings";
        };
    }
    static int appColour(String app) {
        return switch (app) {
            case "contacts" -> 0xFFE8742A; case "messages" -> 0xFF2FB34A; case "map" -> 0xFF2A8FE8; case "town" -> 0xFF8A5AD8; case "camera" -> 0xFF505860; default -> 0xFF6A7480;
        };
    }
    int badge(String app) {
        return switch (app) { case "messages" -> city.phone.unread(); case "contacts" -> city.phone.call != null && city.phone.call.state == Phone.CallState.RINGING ? 1 : 0; default -> 0; };
    }

    public void openApp(String app) {
        switch (app) {
            case "contacts" -> push(contacts());
            case "messages" -> push(messages());
            case "map" -> push(map());
            case "town" -> push(town(0));
            case "camera" -> {
                View v = new View(Kind.LIST, label(dev().model, "camera"));
                v.refresh = () -> { v.rows.clear(); v.rows.add(new Row("Viewfinder", "Take a photo", 0, () -> push(new View(Kind.CAMERA, "Camera")))); v.rows.add(new Row("Gallery", dev().photos.size() + " / " + Phone.PHOTO_SLOTS, 0, () -> push(gallery()))); };
                v.refresh.run();
                push(v);
            }
            default -> push(settings());
        }
    }

    View contacts() {
        View v = new View(Kind.LIST, label(dev().model, "contacts"));
        v.refresh = () -> {
            v.rows.clear();
            v.rows.add(new Row("Emergency Services", "Police or EMS", 0, () -> {
                View options = new View(Kind.LIST, "Emergency Services");
                for (var service : dark.phone.Emergency.Service.values()) {
                    options.rows.add(new Row(service.label, "Call to this location", 0, () -> {
                        if (city.phone.call!=null) return;
                        city.phone.dialEmergency(service, answer -> page(new Dialog(service.label, answer).closeChoice("Hang up", () -> {})));
                        if (city.phone.call!=null) push(callView());
                    }));
                }
                push(options);
            }));
            // the player's own card (their head, their name), below the emergency line that always heads the list
            v.rows.add(new Row(g.player.name, "My card", 0, () -> push(myCard()), g.player.id));
            // the adversaries the player knows of, inside Contacts
            var known = city.adversaries.known();
            if (!known.isEmpty()) {
                int enemies = 0; for (var r : known) if (city.adversaries.standing(r.npc) == dark.social.Adversaries.Standing.ENEMY) enemies++;
                v.rows.add(new Row("Adversaries", known.size() + (known.size() == 1 ? " person holds" : " people hold") + " a grudge" + (enemies > 0 ? ", " + enemies + " an enemy" : ""), enemies, () -> push(adversaries())));
            }
            for (var e : dark.ai.Residents.IDS.entrySet()) {
                if (!(g.actor(e.getValue()) instanceof Npc n) || city.relations.kind(n.id) == dark.social.Relations.Kind.STRANGER && city.relations.of(city.me, n.id) == 0) continue;
                v.rows.add(new Row(n.name, n.routine.title, 0, () -> push(contact(n)), n.id));
            }
            v.rows.add(new Row("Recent calls", city.phone.callLog.isEmpty() ? "None" : city.phone.callLog.get(0), 0, () -> {
                View h = new View(Kind.LIST, "Recent calls");
                for (String c : city.phone.callLog) h.rows.add(new Row(c, null, 0, null));
                if (h.rows.isEmpty()) h.rows.add(new Row("No calls yet", null, 0, null));
                push(h);
            }));
        };
        v.refresh.run();
        return v;
    }
    /** Opens the Adversaries page (and, given one, an adversary's file) from Contacts. */
    public void openAdversaries(dark.social.Adversaries.Adversary r) { openApp("contacts"); push(adversaries()); if (r != null) push(adversary(r)); }
    /** The adversaries the player knows of, worst grudge first: each one's head, name, earned title, standing and last sighting. */
    View adversaries() {
        View v = new View(Kind.LIST, "Adversaries");
        v.refresh = () -> {
            v.rows.clear();
            var R = city.adversaries;
            var known = R.known();
            v.text = known.isEmpty() ? "Nobody you know of holds a grudge against you." : "Worst grudge first. Only what you have seen or heard for yourself.";
            for (var r : known) {
                String name = g.nameOf(r.npc), title = r.title();
                String seen = r.seenAt < 0 ? "Not seen lately" : r.seenWhere + ", " + ago(r.seenAt);
                v.rows.add(new Row(name + (title.isEmpty() ? "" : "  \u201C" + title + "\u201D"), standingWord(R.standing(r.npc)) + "  |  " + seen,
                        R.standing(r.npc) == dark.social.Adversaries.Standing.ENEMY ? 1 : 0, () -> push(adversary(r)), r.npc));
            }
        };
        v.refresh.run();
        return v;
    }
    /**
     * One adversary's file: their head beside who they are and where they stand; then the grudge in their own words, every
     * grievance with when it happened, the fights, the scars seen, where they were last seen (a waypoint on request) and
     * what came of each meeting, newest first.
     */
    View adversary(dark.social.Adversaries.Adversary r) {
        var R = city.adversaries;
        View v = new View(Kind.LIST, g.nameOf(r.npc));
        v.face = r.npc;
        v.refresh = () -> {
            v.rows.clear();
            Npc n = g.actor(r.npc) instanceof Npc x ? x : null;
            StringBuilder b = new StringBuilder();
            b.append(standingWord(R.standing(r.npc)));
            if (n != null && n.routine != null) b.append("\n").append(n.routine.title);
            if (!r.titles.isEmpty()) b.append("\nKnown as ").append(String.join(", ", r.titles));
            if (n != null && !n.alive && !city.recovery.isDowned(n)) b.append("\nDead");
            v.text = b.toString();
            var gv = r.open();
            v.rows.add(new Row(gv != null ? dark.social.Adversaries.cap(dark.social.Adversaries.about(gv.what)) : r.reconciled ? "Made peace" : "Nothing outstanding", "The grudge", 0, null));
            for (int i = r.grievances.size() - 1, k = 0; i >= 0 && k < 4; i--, k++) {
                var x = r.grievances.get(i);
                v.rows.add(new Row(dark.social.Adversaries.cap(x.what), g.state.clockText(x.minutes) + (x.apologised ? "  |  you apologised" : x.resolved ? "  |  settled" : ""), 0, null));
            }
            if (r.grievances.size() > 4) v.rows.add(new Row((r.grievances.size() - 4) + " older grievances", null, 0, null));
            if (r.defeats > 0) v.rows.add(new Row("You put them down " + (r.defeats == 1 ? "once" : r.defeats + " times"), r.returns > 0 ? "They came back " + (r.returns == 1 ? "once" : r.returns + " times") : "Not seen back since", 0, null));
            if (r.scarsSeen != 0) v.rows.add(new Row(dark.social.Adversaries.cap(dark.social.Adversaries.scars(r.scarsSeen)), "Scars you have seen", 0, null));
            if (r.seenAt >= 0) v.rows.add(new Row("Last seen: " + r.seenWhere, ago(r.seenAt) + "  |  set a waypoint", 0, () -> {
                city.phone.pin = new float[]{r.seenX, dark.world.DevCity.FLOOR, r.seenZ}; city.phone.pinName = g.nameOf(r.npc) + " (last seen)";
                city.notices.post("Waypoint set where you last saw " + g.nameOf(r.npc) + ".");
            }));
            else v.rows.add(new Row("Last seen: unknown", null, 0, null));
            for (int i = r.outcomes.size() - 1; i >= 0; i--) {
                String o = r.outcomes.get(i); int tab = o.indexOf('\t');
                v.rows.add(tab < 0 ? new Row(o, null, 0, null) : new Row(o.substring(tab + 1), o.substring(0, tab), 0, null));
            }
        };
        v.refresh.run();
        return v;
    }
    /** The player's own card: their head, name and standing. */
    View myCard() {
        View v = new View(Kind.LIST, g.player.name);
        v.face = g.player.id;
        v.text = "Social Profile: " + city.profile.tier() + "\nCash $" + city.money.pocketOf(city.me);
        v.rows.add(new Row("Conduct", city.profile.history.isEmpty() ? "Nothing yet" : dark.social.Profile.word(city.profile.history.getLast().reason()), 0, () -> push(conduct())));
        v.rows.add(new Row("Adversaries", city.adversaries.known().size() + " known", 0, () -> push(adversaries())));
        return v;
    }
    /** What you did, newest on top. No numbers, he knows what he did. */
    View conduct() {
        View v = new View(Kind.LIST, "Conduct"); v.text = city.profile.tier();
        for (var e : city.profile.history.reversed()) v.rows.add(new Row(dark.social.Profile.word(e.reason()), "Day " + ((long) (e.at() / 1440) + 1), 0, null)); return v;
    }
    /** Whose head a message thread wears: the sender, when a resident goes by that name. */
    long faceOf(String name) {
        for (Npc n : g.npcs) if (name.equals(n.name)) return n.id;
        return 0;
    }
    static String cap(String s) { return s == null || s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
    static String standingWord(dark.social.Adversaries.Standing s) {
        return switch (s) { case ENEMY -> "Enemy"; case RIVAL -> "Rival"; case DISLIKED -> "Dislikes you"; default -> "Cooled off"; };
    }
    String ago(double minutes) {
        double d = g.state.minutes - minutes;
        if (d < 60) return "just now";
        if (d < 1440) return (int) (d / 60) + (d < 120 ? " hour ago" : " hours ago");
        return (int) (d / 1440) + (d < 2880 ? " day ago" : " days ago");
    }
    View contact(Npc n) {
        View v = new View(Kind.LIST, n.name);
        v.face = n.id;
        var k = city.relations.kind(n.id);
        v.text = n.routine.title + "\n" + cap(k.name().toLowerCase().replace('_', ' ')) + (city.adversaries.adversary(n.id) != null && city.adversaries.adversary(n.id).known ? "\nHolds a grudge against you" : "");
        if (city.adversaries.adversary(n.id) instanceof dark.social.Adversaries.Adversary rv && rv.known) v.rows.add(new Row("Adversary file", "What you know of the grudge", 0, () -> push(adversary(rv))));
        v.rows.add(new Row("Call", n.alive ? "Mobile" : "Unavailable", 0, () -> {
            if (city.phone.call != null) return;
            city.phone.dial(n, () -> page(new Dialog(n.name, city.services.phoneLine(n)).closeChoice("Hang up", () -> {})));
            push(callView());
        }));
        if (city.phone.threads.containsKey(n.name)) v.rows.add(new Row("Messages", city.phone.unread(n.name) + " unread", city.phone.unread(n.name), () -> push(thread(n.name))));
        return v;
    }
    View callView() { View v = new View(Kind.CALL, "Call"); return v; }

    View messages() {
        View v = new View(Kind.LIST, label(dev().model, "messages"));
        v.refresh = () -> {
            v.rows.clear();
            List<String> keys = new ArrayList<>(city.phone.threads.keySet());
            java.util.Collections.reverse(keys);
            for (String t : keys) {
                var l = city.phone.threads.get(t);
                String last = l.isEmpty() ? "" : l.get(l.size() - 1).body;
                v.rows.add(new Row(t, last, city.phone.unread(t), () -> push(thread(t)), faceOf(t)));
            }
            if (v.rows.isEmpty()) v.rows.add(new Row("No messages", "Messages arrive as things happen", 0, null));
        };
        v.refresh.run();
        return v;
    }
    View thread(String t) {
        View v = new View(Kind.TEXT, t);
        StringBuilder b = new StringBuilder();
        for (var m : city.phone.threads.getOrDefault(t, List.of())) b.append(m.at).append("\n").append(m.body).append("\n\n");
        v.text = b.toString().trim();
        city.phone.markRead(t);
        return v;
    }

    View map() {
        View v = new View(Kind.LIST, label(dev().model, "map"));
        v.refresh = () -> {
            v.rows.clear();
            v.rows.add(new Row("Open the full map", null, 0, () -> { close(); hud.toggle(Hud.Scene.MAP); }));
            if (city.phone.pin != null) v.rows.add(new Row("Clear waypoint", city.phone.pinName, 0, () -> { city.phone.pin = null; v.refresh.run(); }));
            for (DevCity.Place p : DevCity.PLACES) {
                if (CityRadar.icon(p) == null) continue;
                float[] at = p.doors.isEmpty() ? new float[]{p.cx(), p.cz()} : new float[]{p.doors.get(0).cells()[0][0] + 0.5f, p.doors.get(0).cells()[0][1] + 0.5f};
                String name = p.name;
                v.rows.add(new Row(name, String.format("%.0f m", Math.hypot(at[0] - g.player.x, at[1] - g.player.z)), 0, () -> {
                    city.phone.pin = new float[]{at[0], DevCity.FLOOR, at[1]}; city.phone.pinName = name;
                    city.notices.post("Waypoint set: " + name);
                    v.refresh.run();
                }));
            }
        };
        v.refresh.run();
        return v;
    }

    public static final String[] TOWN_TABS = {"Opportunities", "Missions", "Finances", "Character", "Legal", "Market", "Duty"};
    View town(int tab) {
        View v = new View(Kind.LIST, label(dev().model, "town"));
        v.text = "tabs"; v.tab = tab;
        v.refresh = () -> {
            v.rows.clear(); v.focus = 0;
            String t = TOWN_TABS[v.tab];
            Runnable open = switch (t) {
                case "Opportunities" -> city.services::opportunitiesView;
                case "Missions" -> city.services::journalView;
                case "Finances" -> city.services::financesView;
                case "Character" -> city.services::characterView;
                case "Legal" -> city.services::legalView;
                case "Market" -> city.services::marketPage;
                default -> city.services::dutyView;
            };
            // the tab's page, from the town's own read model, drawn here
            Dialog d = city.services.capture(open);
            if (d == null) { v.rows.add(new Row("Nothing here yet", null, 0, null)); return; }
            v.rows.add(new Row(d.text == null || d.text.isEmpty() ? t : d.text, null, 0, null));
            for (var c : d.choices) if (!c.label().equals("Back") && !c.label().equals("Close")) {
                String l = c.label(), sub = null;
                // small screen: what happened first, when underneath
                if (brick()) { var m = java.util.regex.Pattern.compile("^(\\w+ \\d+:\\d+) \\(Day \\d+\\)\\s+(.+)$", java.util.regex.Pattern.DOTALL).matcher(l); if (m.matches()) { sub = m.group(1); l = m.group(2); } l = l.replace('\n', ' '); }
                v.rows.add(new Row(l, sub, 0, c.action()));
            }
            if (v.rows.size() > 1) v.focus = 1;
        };
        v.refresh.run();
        return v;
    }

    View settings() {
        View v = new View(Kind.LIST, label(dev().model, "settings"));
        v.refresh = () -> {
            v.rows.clear();
            var d = dev();
            v.rows.add(new Row(d.model.title, "Device #" + d.id + "  -  " + d.photos.size() + "/" + Phone.PHOTO_SLOTS + " photos", 0, null));
            switch (d.model) {
                case BRICKLE -> {
                    v.rows.add(new Row("Wallpaper", Phone.wallName(d.model, d.wallpaper), 0, () -> { d.wallpaper = (d.wallpaper + 1) % Phone.walls(d.model).length; v.refresh.run(); }));
                    v.rows.add(new Row("Ringtone", Phone.RINGTONES[d.ringtone], 0, () -> { d.ringtone = (d.ringtone + 1) % Phone.RINGTONES.length; v.refresh.run(); hud.deviceSound("brickle.ring" + d.ringtone, .5f); }));
                    v.rows.add(new Row("Key tones", d.keyTones ? "On" : "Off", 0, () -> { d.keyTones = !d.keyTones; v.refresh.run(); }));
                    v.rows.add(new Row("Text size", d.largeTiles ? "Large" : "Normal", 0, () -> { d.largeTiles = !d.largeTiles; v.refresh.run(); }));
                }
                case PANE -> {
                    v.rows.add(new Row("Accent colour", "Change", 0, () -> { d.accent = next(Phone.ACCENTS, d.accent); v.refresh.run(); }));
                    v.rows.add(new Row("Tile size", d.largeTiles ? "Large" : "Standard", 0, () -> { d.largeTiles = !d.largeTiles; v.refresh.run(); }));
                }
                case KORE -> {
                    v.rows.add(new Row("Wallpaper", Phone.wallName(d.model, d.wallpaper), 0, () -> { d.wallpaper = (d.wallpaper + 1) % Phone.walls(d.model).length; v.refresh.run(); }));
                    v.rows.add(new Row("Appearance", d.dark ? "Dark" : "Light", 0, () -> { d.dark = !d.dark; v.refresh.run(); }));
                }
                case AURORA -> {
                    v.rows.add(new Row("Wallpaper", Phone.wallName(d.model, d.wallpaper), 0, () -> { d.wallpaper = (d.wallpaper + 1) % Phone.walls(d.model).length; v.refresh.run(); }));
                    v.rows.add(new Row("Accent palette", "Change", 0, () -> { d.accent = next(Phone.ACCENTS, d.accent); v.refresh.run(); }));
                    v.rows.add(new Row("Home arrangement", d.widgetBelow ? "Icons first" : "Widget first", 0, () -> { d.widgetBelow = !d.widgetBelow; v.refresh.run(); }));
                    v.rows.add(new Row("Navigation", d.gestures ? "Gestures" : "Buttons", 0, () -> { d.gestures = !d.gestures; v.refresh.run(); }));
                }
            }
            // these ain't a brand thing, every phone got a volume
            if (d.model != Phone.Model.BRICKLE) {
                v.rows.add(new Row("Ringtone", Phone.RINGTONES[d.ringtone], 0, () -> { d.ringtone = (d.ringtone + 1) % Phone.RINGTONES.length; v.refresh.run(); hud.deviceSound(city.phone.tone(true), .5f); }));
                v.rows.add(new Row("Text size", d.bigText ? "Large" : "Normal", 0, () -> { d.bigText = !d.bigText; v.refresh.run(); }));
            }
            v.rows.add(new Row("Alert", Phone.RINGTONES[d.alert], 0, () -> { d.alert = (d.alert + 1) % Phone.RINGTONES.length; v.refresh.run(); hud.deviceSound(city.phone.tone(false), .5f); }));
            v.rows.add(new Row("Vibrate", d.buzz ? "On" : "Off", 0, () -> { d.buzz = !d.buzz; v.refresh.run(); if (d.buzz) hud.deviceSound("phone.buzz", .5f); }));
            v.rows.add(new Row("Brightness", new String[]{"Low", "Medium", "High"}[d.bright], 0, () -> { d.bright = (d.bright + 1) % 3; v.refresh.run(); }));
            for (var other : city.phone.devices) if (other != d) v.rows.add(new Row("Switch to " + other.model.title, "Device #" + other.id, 0, () -> { city.phone.activate(other); home(); }));
        };
        v.refresh.run();
        return v;
    }
    static int next(int[] palette, int now) { for (int i = 0; i < palette.length; i++) if (palette[i] == now) return palette[(i + 1) % palette.length]; return palette[0]; }

    View drawer() {
        View v = new View(Kind.DRAWER, "Apps");
        for (String a : Phone.APPS) v.rows.add(new Row(label(dev().model, a), null, badge(a), () -> openApp(a)));
        return v;
    }
    View gallery() { return new View(Kind.GALLERY, "Gallery"); }
    View photoView(Phone.Photo p) { View v = new View(Kind.PHOTO, p.taken()); v.photo = p; return v; }

    /** A town page (a dialog from the services) shown inside the phone. */
    void page(Dialog d) {
        View v = new View(Kind.LIST, d.speaker);
        v.text = d.text == null ? "" : d.text;
        for (var c : d.choices) {
            boolean leave = c.label().equals("Back") || c.closes() && c.label().matches("Close|Hang up|Leave|Done");
            v.rows.add(new Row(c.label(), null, 0, leave ? () -> { if (c.action() != null && !c.label().equals("Back")) c.action().run(); if (c.label().equals("Hang up")) { city.phone.decline(); } pop(); } : c.action()));
        }
        if (v.rows.isEmpty()) v.rows.add(new Row("Back", null, 0, this::pop));
        push(v);
    }

    // ------------------------------------------------------------------ the camera
    float zoom = 1; boolean selfie; int lens;
    static final String[] LENS = {"No filter", "Mono", "Warm"};
    /** Selfie mode turns the device camera round to face the resident (the view swings to the front of the body). */
    void selfie(boolean on) {
        if (on == selfie) return;
        selfie = on;
        g.controller.camYaw += (float) Math.PI;
        if (on) { selfieDist = g.player.camDist; g.player.camDist = Math.max(1.6f, Math.min(g.player.camDist, 2.2f)); }
        else g.player.camDist = selfieDist;
    }
    private float selfieDist = 3;
    void leaveCamera() { selfie(false); rpg.render.Atmosphere.lens = lens = 0; zoom = 1; hud.cameraZoom = 1; }
    void capture() {
        Phone.Device d = dev();
        if (d.photos.size() >= Phone.PHOTO_SLOTS) { city.notices.critical("Gallery full (10/10). Delete a photo first."); return; }
        rpg.Main.capture = img -> {
            // what was on the little display is what you get
            if (brick()) { float[] q = flip().hole; int iw = img.getWidth(), ih = img.getHeight(), x = Math.round(q[0] * iw), y = Math.round(q[1] * ih); img = img.getSubimage(x, y, Math.min(iw - x, Math.round(q[2] * iw)), Math.min(ih - y, Math.round(q[3] * ih))); }
            String why = city.phone.store(img);
            if (why != null) city.notices.critical(why); else city.notices.post("Photo saved (" + dev().photos.size() + "/" + Phone.PHOTO_SLOTS + ")");
        };
        snd("UI_select", 0.6f);
    }

    // ------------------------------------------------------------------ drawing
    private Ui2D drawnWith;
    /** The device's logical size (its shell round the 360 x 640 screen) and the texture scale it is drawn at offscreen. */
    static final float DW = LW + 28, DH = LH + 80, TS = 1.6f;
    static final int PAD = 6, TEX_W = (int) Math.ceil(DW * TS) + PAD * 2, TEX_H = (int) Math.ceil(DH * TS) + PAD * 2;
    /** The offscreen device texture: the shell and the live screen drawn into it, then laid on the handset. */
    private int deviceTex, screenTex;
    static final int SCREEN_W = (int) (LW * TS), SCREEN_H = (int) (LH * TS);
    /** The handset's four corners on screen this frame (clockwise from top-left), for pointer hit-testing. */
    private float[] face;

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        if (drawnWith != null && drawnWith != ui) { releaseTextures(); }
        drawnWith = ui;
        // the phone gives way when the world intrudes: hurt, a fight, a pursuit, custody - calls and the
        // camera end safely
        if (city.phone.blocked() != null && closingAt < 0) {
            if (city.phone.call != null) city.phone.decline();
            if (top().kind == Kind.CAMERA) leaveCamera();
            close();
        }
        if (city.phone.call == null && top().kind == Kind.CALL) pop();
        if (top().kind == Kind.CAMERA) { g.player.phoneUp = 1; drawViewfinder(ui, w, h); return; }
        if (brick() && city.phone.call != null && closingAt < 0 && top().kind != Kind.CALL) push(callView());   // it takes the whole screen, there isn't much of it
        if (brick()) { if (!flip().draw(ui, w, h, openedAt, closingAt)) { done = true; g.player.phoneUp = 0; return; } if (closingAt < 0) flip().mouse(ui); return; }
        g.player.phoneFlip = false;
        double t = hud.now - openedAt;
        float k = closingAt >= 0 ? 1 - (float) Math.min(1, (hud.now - closingAt) / CLOSE) : (float) Math.min(1, t / OPEN);
        if (closingAt >= 0 && k <= 0) { done = true; g.player.phoneUp = 0; return; }
        // out of the pocket on a fast ease-out with a little overshoot, back in on an ease-in
        float e = closingAt >= 0 ? k * k : 1 - (float) Math.pow(1 - k, 3) + (float) Math.sin(k * Math.PI) * 0.04f;
        Phone.Device d = dev();
        g.player.phoneUp = Math.min(1, k * 1.15f); g.player.phoneShell = d.model.shell & 0xFFFFFF;
        // 1. the device, shell and live screen, into its texture
        // (the screen first, into its own 576 x 1024 texture - nothing drawn on it can spill onto the bezel - then the
        // shell with that screen set into it)
        if (deviceTex == 0) deviceTex = ui.targetTexture(TEX_W, TEX_H);
        if (screenTex == 0) screenTex = ui.targetTexture(SCREEN_W, SCREEN_H);
        ui.alpha = 1;
        ui.beginTarget(screenTex, 0xFF000000);
        drawScreen(ui, 0, 0, TS, d);
        ui.endTarget(screenTex);
        ui.beginTarget(deviceTex, 0x00000000);
        drawShell(ui, PAD, PAD, DW * TS, DH * TS, TS);
        ui.rectTex(screenTex, PAD + 14 * TS, PAD + 44 * TS, SCREEN_W, SCREEN_H, 0, 1, 1, 0, 0xFFFFFFFF);
        ui.endTarget(deviceTex);
        // 2. the handset held at the lower right: leaning back a little, turned slightly in, rising into the hand
        float ph = h * 0.64f, pw = ph * TEX_W / TEX_H;
        float cx = w - pw * 0.5f - w * 0.045f, cy = h - ph * 0.5f - h * 0.035f;
        cy += (1 - e) * ph * 1.05f;
        double idle = closingAt < 0 ? Math.sin(hud.now * 1.3) : 0;
        float roll = (float) Math.toRadians(-4.5f - (1 - e) * 16f + idle * 0.35f);
        cy += (float) Math.sin(hud.now * 2.1) * 1.5f * (closingAt < 0 ? 1 : 0);
        float lean = 0.045f;                                   // the top edge is further away: narrower
        float[][] corner = {{-pw / 2 * (1 - lean), -ph / 2 + ph * 0.012f}, {pw / 2 * (1 - lean), -ph / 2 + ph * 0.012f}, {pw / 2, ph / 2}, {-pw / 2, ph / 2}};
        float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
        face = new float[8];
        for (int i = 0; i < 4; i++) { float x = corner[i][0], y = corner[i][1]; face[i * 2] = cx + x * cr - y * sr; face[i * 2 + 1] = cy + x * sr + y * cr; }
        // the shadow it casts on the view, soft: widening, fading copies
        for (int i = 4; i >= 1; i--) ui.warp(deviceTex, shifted(face, 10 + i * 5, 14 + i * 5), (Math.max(4, 22 - i * 4) << 24), 1, true);
        // its thickness: the silhouette stacked toward the lower left in the edge colour
        int edge = mix(d.model.shell | 0xFF000000, 0xFF000000, 0.55f);
        for (int i = 7; i >= 1; i--) ui.warp(deviceTex, shifted(face, -i * 0.9f, i * 1.1f), edge, 1, true);
        // the face, with a true perspective mapping
        ui.warp(deviceTex, face, 0xFFFFFFFF, 12, true);
        // the keys, beside the handset
        String hint = top().kind == Kind.HOME ? "Arrows  Move     Enter  Open     Backspace  Put away" : "Arrows  Move     Enter  Select     Backspace  Back";
        ui.alpha = e;
        ui.right(ui.notify, hint, Math.min(face[0], face[6]) - 18, h - h * 0.035f - 18, 14, 0xE0FFFFFF);
        ui.alpha = 1;
        mouse(ui);
    }
    /** The four corners moved by (dx, dy). */
    private static float[] shifted(float[] f, float dx, float dy) { float[] o = f.clone(); for (int i = 0; i < 4; i++) { o[i * 2] += dx; o[i * 2 + 1] += dy; } return o; }
    void releaseTextures() {
        if (flip != null && drawnWith != null) flip.release(drawnWith);
        if (drawnWith != null) { for (int t : thumbs.values()) drawnWith.release(t); if (deviceTex != 0) drawnWith.release(deviceTex); if (screenTex != 0) drawnWith.release(screenTex); }
        thumbs.clear(); deviceTex = 0; screenTex = 0;
    }
    /** The pointer over the tilted handset: back into the device's own pixels, then onto the screen's rows. */
    void mouse(Ui2D ui) {
        if (face == null || !ui.click || ui.consumed) return;
        float[] uv = Ui2D.unwarp(face, ui.mx, ui.my);
        if (uv == null) return;
        float mx = ui.mx, my = ui.my;
        ui.mx = uv[0] * TEX_W; ui.my = uv[1] * TEX_H;
        try { tap(ui.mx-PAD-14*TS,ui.my-PAD-44*TS); } finally { ui.mx = mx; ui.my = my; }
        ui.consumed = true; ui.touched();
    }

    void drawShell(Ui2D ui, float x, float y, float w, float h, float s) {
        Phone.Device d = dev();
        int shell = d.model.shell;
        switch (d.model) {
            case BRICKLE -> { }
            case PANE -> {   // angular coloured shell, square corners, hardware Back / Home / Search keys
                ui.rect(x - 3, y - 3, w + 6, h + 6, 0xA0000000);
                ui.rect(x, y, w, h, shell);
                ui.rect(x + 4 * s, y + 4 * s, w - 8 * s, h - 8 * s, 0xFF0B0B0B);
                float by = y + h - 24 * s;
                ui.line(x + w * 0.22f - 7 * s, by, x + w * 0.22f + 7 * s, by, 2 * s, 0xFFB0B0B0);           // back arrow
                ui.tri(x + w * 0.22f - 9 * s, by, x + w * 0.22f - 3 * s, by - 5 * s, x + w * 0.22f - 3 * s, by + 5 * s, 0xFFB0B0B0);
                ui.border(x + w * 0.5f - 7 * s, by - 6 * s, 14 * s, 12 * s, 1.5f * s, 0xFFB0B0B0);                  // home tiles
                ui.ring(x + w * 0.78f, by, 6 * s, 1.5f * s, 0xFFB0B0B0);                                             // search
                ui.text(ui.body, "pane", x + 14 * s, y + 14 * s, 13 * s, 0xFF9AA0A8);
            }
            case KORE -> {   // rounded premium shell, thin bezel, a home bar
                ui.roundRect(x - 3, y - 3, w + 6, h + 6, 46 * s, 0xA0000000);
                ui.roundRect(x, y, w, h, 44 * s, shell);
                ui.roundRect(x + 5 * s, y + 5 * s, w - 10 * s, h - 10 * s, 40 * s, 0xFF050505);
                ui.roundRect(x + w / 2 - 44 * s, y + 16 * s, 88 * s, 22 * s, 11 * s, 0xFF000000);                   // the island
            }
            case AURORA -> { // slim rounded display, punch-hole camera, on-screen navigation keys
                ui.roundRect(x - 3, y - 3, w + 6, h + 6, 30 * s, 0xA0000000);
                ui.roundRect(x, y, w, h, 28 * s, shell);
                ui.roundRect(x + 4 * s, y + 4 * s, w - 8 * s, h - 8 * s, 25 * s, 0xFF050505);
                ui.disc(x + w / 2, y + 24 * s, 6 * s, 0xFF000000);
                float by = y + h - 22 * s;
                if (d.gestures) ui.roundRect(x + w / 2 - 40 * s, by - 2 * s, 80 * s, 4 * s, 2 * s, 0xFFB8BEC6);   // gesture handle
                else {
                    ui.border(x + w * 0.25f - 6 * s, by - 6 * s, 12 * s, 12 * s, 1.5f * s, 0xFF8A9098);
                    ui.ring(x + w * 0.5f, by, 7 * s, 1.5f * s, 0xFF8A9098);
                    ui.tri(x + w * 0.75f - 6 * s, by, x + w * 0.75f + 5 * s, by - 7 * s, x + w * 0.75f + 5 * s, by + 7 * s, 0xFF8A9098);
                }
            }
        }
    }

    void drawScreen(Ui2D ui, float x, float y, float s, Phone.Device d) {
        targets.clear();
        float W = LW * s, H = LH * s;
        int bg = switch (d.model) { case BRICKLE, PANE -> 0xFF000000; case KORE -> d.dark ? 0xFF000000 : 0xFFF2F2F7; case AURORA -> 0xFF101318; };
        boolean wallpaper = top().kind == Kind.HOME && d.model != Phone.Model.PANE;
        if (wallpaper) wallpaper(ui, x, y, W, H, d);
        else ui.rect(x, y, W, H, bg);
        boolean light = d.model == Phone.Model.KORE && !d.dark && !wallpaper;
        int fg = light ? 0xFF111111 : 0xFFF4F4F4, dim = light ? 0xFF6A6A70 : 0xFF9AA0A8;
        // status bar: the in-game clock, a fictional network, a decorative battery
        int m = (int) Math.floor(g.state.hourOfDay() * 60) % 1440;
        String clock = String.format("%02d:%02d", m / 60, m % 60);
        ui.text(ui.body, clock, x + 14 * s, y + 8 * s, 13 * s, fg);
        for (int i = 0; i < 4; i++) ui.rect(x + W - 64 * s + i * 5 * s, y + 18 * s - i * 3 * s, 3 * s, (4 + i * 3) * s, fg);
        ui.border(x + W - 36 * s, y + 9 * s, 20 * s, 10 * s, 1.2f * s, fg); ui.rect(x + W - 34 * s, y + 11 * s, 14 * s, 6 * s, fg);
        float top = y + 32 * s;
        View v = top();
        // a view slides in from the side (Pane: panorama; Kore: push; Aurora: sheet rising)
        float slide = (float) Math.max(0, 1 - (hud.now - viewAt) / 0.15);
        slide *= slide;
        float ox = d.model == Phone.Model.AURORA ? 0 : slide * 40 * s, oy = d.model == Phone.Model.AURORA ? slide * 40 * s : 0;
        switch (v.kind) {
            case HOME -> home(ui, x, top, W, H - 32 * s, s, d, fg);
            case GALLERY -> gallery(ui, x + ox, top + oy, W, s, d, fg, dim);
            case PHOTO -> photo(ui, x + ox, top + oy, W, s, v, fg, dim);
            case CALL -> call(ui, x, top, W, H - 32 * s, s, d, v, fg, dim);
            default -> list(ui, x + ox, top + oy, W, H - 32 * s, s, d, v, fg, dim, light);
        }
        if (d.model != Phone.Model.BRICKLE && d.bright < 2) ui.rect(x, y, W, H, (2 - d.bright) * 0x30 << 24);
        // incoming call banner over any view but the call itself
        var c = city.phone.call;
        if (c != null && c.state == Phone.CallState.RINGING && v.kind != Kind.CALL) {
            ui.roundRect(x + 8 * s, y + 34 * s, W - 16 * s, 46 * s, 10 * s, 0xF02A2E34);
            ui.text(ui.body, "Incoming call", x + 18 * s, y + 39 * s, 11 * s, 0xFF9AA0A8);
            ui.text(ui.body, c.name, x + 18 * s, y + 55 * s, fit(ui,ui.body,c.name,15*s,W-36*s), 0xFFF4F4F4);
        }
    }

    /** The make's wallpaper: a smooth wash top to bottom with two soft glows in it, all inside the screen. */
    void wallpaper(Ui2D ui, float x, float y, float W, float H, Phone.Device d) {
        int[][] walls = Phone.walls(d.model);
        int[] wp = walls[Math.floorMod(d.wallpaper, walls.length)];
        for (int i = 0; i < 32; i++) ui.rect(x, y + H * i / 32f, W, H / 32f + 1, mix(wp[0], wp[1], i / 31f));
        // glows: a soft light wash in each of the wallpaper's two accents, wide and faint, laid in thin strips so it is
        // cut cleanly at the glass's edge instead of shrunk to fit inside it (a small glow showed its rings as a blotch)
        float[][] glow = d.model == Phone.Model.AURORA ? new float[][]{{0.86f, 0.24f, 0.70f}, {0.10f, 0.80f, 0.62f}} : new float[][]{{0.18f, 0.22f, 0.72f}, {0.90f, 0.78f, 0.64f}};
        int strips = 48, rings = 9;
        for (int k = 0; k < 2; k++) {
            float cx = x + W * glow[k][0], cy = y + H * glow[k][1], r = W * glow[k][2];
            int c = mix(wp[2 + k] | 0xFF000000, 0xFFFFFFFF, 0.30f) & 0xFFFFFF;
            for (int i = 0; i < strips; i++) {
                float sy0 = y + H * i / strips, sh = H / strips + 0.5f, dy = sy0 + sh / 2 - cy;
                for (int ring = rings; ring >= 1; ring--) {
                    float rr = r * ring / rings;
                    if (Math.abs(dy) >= rr) continue;
                    float half = (float) Math.sqrt(rr * rr - dy * dy), a0 = Math.max(x, cx - half), a1 = Math.min(x + W, cx + half);
                    if (a1 > a0) ui.rect(a0, sy0, a1 - a0, sh, (7 << 24) | c);
                }
            }
        }
        // a faint vignette at the bottom so labels read over any wash
        for (int i = 0; i < 8; i++) ui.rect(x, y + H - H * 0.22f + H * 0.22f * i / 8f, W, H * 0.22f / 8f + 1, (i * 6) << 24);
    }

    /** A Kore icon: a rounded square lit from above (a lighter top, a soft rim) with its glyph, and a shadow beneath. */
    void koreIcon(Ui2D ui, String a, float ix, float iy, float icon, float s) {
        int c = appColour(a);
        ui.roundRect(ix + 1 * s, iy + 3 * s, icon, icon, 15 * s, 0x40000000);
        ui.roundRect(ix, iy, icon, icon, 15 * s, c);
        for (int i = 0; i < 6; i++) ui.roundRect(ix + 2 * s, iy + 2 * s + i * icon * 0.06f, icon - 4 * s, icon * 0.5f - i * icon * 0.06f, 13 * s, 0x0EFFFFFF);
        glyph(ui, a, ix + icon * 0.24f, iy + icon * 0.24f, icon * 0.52f, 0xFFFFFFFF);
    }

    /** An Aurora themed icon: a pastel disc in the app's hue, its glyph in the deep shade of the same hue. */
    void auroraIcon(Ui2D ui, String a, float ix, float iy, float icon, Phone.Device d) {
        int c = appColour(a);
        ui.disc(ix + icon / 2, iy + icon / 2 + 2, icon / 2, 0x40000000);
        ui.disc(ix + icon / 2, iy + icon / 2, icon / 2, mix(c, 0xFFFFFFFF, 0.62f));
        glyph(ui, a, ix + icon * 0.24f, iy + icon * 0.24f, icon * 0.52f, mix(c, 0xFF000000, 0.45f));
    }

    void home(Ui2D ui, float x, float y, float W, float H, float s, Phone.Device d, int fg) {
        View v = top();
        switch (d.model) {
            case BRICKLE -> { }
            case PANE -> {
                // live tiles, two columns, the first and fourth wide (large tiles: all wide)
                // the tiles' height fitted to the screen: two wide strips (all six when large) and the square pairs
                float pad = 8 * s, cw = (W - pad * 3) / 2;
                float rows = d.largeTiles ? 6 * 0.62f : 2 * 0.62f + 2, gaps = d.largeTiles ? 6 : 4;
                float th = Math.min(cw, (H - 54 * s - pad * (gaps + 1)) / rows);
                float yy = y + 8 * s;
                ui.text(ui.mission, "Start", x + pad, yy, 30 * s, fg); yy += 46 * s;
                int col = 0;
                for (int i = 0; i < Phone.APPS.length; i++) {
                    String a = Phone.APPS[i];
                    boolean wide = d.largeTiles || i == 0 || i == 3;
                    if (wide && col == 1) { col = 0; yy += th + pad; }
                    float tw = wide ? W - pad * 2 : cw, tx = x + pad + (wide ? 0 : col * (cw + pad)), tile = wide ? th * 0.62f : th;
                    int c = i == 3 ? appColour(a) : d.accent;
                    target(i,tx,yy,tw,tile);
                    ui.rect(tx, yy, tw, tile, c);
                    ui.rect(tx, yy, tw, tile*.48f, 0x0FFFFFFF);
                    ui.rect(tx, yy+tile-27*s, tw, 27*s, 0x26000000);
                    if (v.focus == i) ui.border(tx - 2, yy - 2, tw + 4, tile + 4, 3 * s, 0xFFFFFFFF);
                    glyph(ui, a, tx + 14 * s, yy + 12 * s, 26 * s, 0xFFFFFFFF);
                    ui.text(ui.body, label(d.model, a), tx + 10 * s, yy + tile - 22 * s, 13 * s, 0xFFFFFFFF);
                    // live data on the tile
                    String live = live(a);
                    if (live != null) {
                        float size=fit(ui,ui.mission,live,24*s,tw-58*s);
                        ui.text(ui.mission,live,tx+tw-ui.width(ui.mission,live,size)-10*s,yy+10*s,size,0xFFFFFFFF);
                    }
                    if (wide) yy += tile + pad; else if (++col == 2) { col = 0; yy += tile + pad; }
                }
            }
            case KORE -> {
                // a large clock, a 3 x 2 grid of rounded icons with badges, a dock line
                int m = (int) Math.floor(g.state.hourOfDay() * 60) % 1440;
                ui.centered(ui.location, String.format("%02d:%02d", m / 60, m % 60), x + W / 2, y + 18 * s, 54 * s, 0xFFFFFFFF);
                ui.flatCentered(ui.body, g.state.weekdayName(), x + W / 2, y + 82 * s, 15 * s, 0xD0FFFFFF);
                float icon = 62 * s, gapX = (W - icon * 3) / 4, gy = y + 150 * s;
                // the frosted panel the icons sit on (translucent: the wallpaper glows through it)
                ui.roundRect(x + 12 * s, gy - 18 * s, W - 24 * s, icon * 2 + 40 * s + 36 * s, 26 * s, 0x2EFFFFFF);
                ui.roundRect(x + 12 * s, gy - 18 * s, W - 24 * s, 1.5f * s, 1 * s, 0x40FFFFFF);
                for (int i = 0; i < Phone.APPS.length; i++) {
                    String a = Phone.APPS[i];
                    float ix = x + gapX + (i % 3) * (icon + gapX), iy = gy + (i / 3) * (icon + 40 * s);
                    if (v.focus == i) ui.roundRect(ix - 5 * s, iy - 5 * s, icon + 10 * s, icon + 10 * s, 18 * s, 0x70FFFFFF);
                    target(i,ix,iy,icon,icon+23*s);
                    koreIcon(ui, a, ix, iy, icon, s);
                    ui.flatCentered(ui.body, label(d.model, a), ix + icon / 2 + 1, iy + icon + 7 * s, 12 * s, 0x60000000);
                    ui.flatCentered(ui.body, label(d.model, a), ix + icon / 2, iy + icon + 6 * s, 12 * s, 0xFFFFFFFF);
                    int b = badge(a);
                    if (b > 0) {   // the red count pill on the icon's corner
                        String n = b > 99 ? "99+" : String.valueOf(b);
                        float bw = Math.max(20 * s, ui.width(ui.body, n, 12 * s) + 10 * s), bx = ix + icon - bw / 2 - 2 * s, byy = iy - 8 * s;
                        ui.roundRect(bx, byy, bw, 20 * s, 10 * s, 0xFFFF3B30);
                        ui.flatCentered(ui.body, n, bx + bw / 2, byy + 1 * s, 12 * s, 0xFFFFFFFF);
                    }
                }
                ui.roundRect(x + W / 2 - 60 * s, y + H - 14 * s, 120 * s, 5 * s, 3 * s, 0xD0FFFFFF);   // home bar
            }
            case AURORA -> {
                // a clock-and-balance widget, then six round icons; Down past the last row opens the app drawer
                float wy = d.widgetBelow ? y + 250 * s : y + 12 * s;
                ui.roundRect(x + 14 * s, wy, W - 28 * s, 120 * s, 22 * s, 0x50000000);
                int m = (int) Math.floor(g.state.hourOfDay() * 60) % 1440;
                ui.text(ui.location, String.format("%02d:%02d", m / 60, m % 60), x + 30 * s, wy + 10 * s, 44 * s, 0xFFFFFFFF);
                ui.text(ui.body, g.state.weekdayName(), x + 32 * s, wy + 64 * s, 14 * s, 0xD0FFFFFF);
                String bal = "Checking $" + String.format("%,d", city.money.checkingOf(city.me));
                ui.text(ui.body, bal, x + 32 * s, wy + 86 * s, 14 * s, 0xFF7FB3FF);
                float icon = 58 * s, gapX = (W - icon * 3) / 4, gy = d.widgetBelow ? y + 30 * s : y + 170 * s;
                for (int i = 0; i < Phone.APPS.length; i++) {
                    String a = Phone.APPS[i];
                    float ix = x + gapX + (i % 3) * (icon + gapX), iy = gy + (i / 3) * (icon + 42 * s);
                    if (v.focus == i) ui.disc(ix + icon / 2, iy + icon / 2, icon * 0.62f, (d.accent & 0xFFFFFF) | 0x80000000);
                    target(i,ix,iy,icon,icon+23*s);
                    auroraIcon(ui, a, ix, iy, icon, d);
                    ui.flatCentered(ui.body, label(d.model, a), ix + icon / 2, iy + icon + 6 * s, 12 * s, 0xFFFFFFFF);
                    int b = badge(a);
                    if (b > 0) {   // a pill that grows with the count, outlined against the icon
                        String n = b > 99 ? "99+" : String.valueOf(b);
                        float bw = Math.max(20 * s, ui.width(ui.body, n, 12 * s) + 10 * s), bx = ix + icon - bw / 2 - 2 * s, byy = iy - 6 * s;
                        ui.roundRect(bx - 2 * s, byy - 2 * s, bw + 4 * s, 24 * s, 12 * s, 0xFF101318);
                        ui.roundRect(bx, byy, bw, 20 * s, 10 * s, d.accent | 0xFF000000);
                        ui.flatCentered(ui.body, n, bx + bw / 2, byy + 1 * s, 12 * s, 0xFF000000);
                    }
                }
                // the search pill above the navigation keys, and the drawer's hint
                ui.roundRect(x + 18 * s, y + H - 92 * s, W - 36 * s, 40 * s, 20 * s, 0xE8F2F4F8);
                ui.disc(x + 40 * s, y + H - 72 * s, 7 * s, d.accent | 0xFF000000);
                ui.text(ui.body, "Search", x + 56 * s, y + H - 81 * s, 14 * s, 0xFF4A4F57);
                ui.flatCentered(ui.body, "^  All apps", x + W / 2, y + H - 40 * s, 12 * s, 0xB0FFFFFF);
            }
        }
    }
    /** A tile's live value (real committed data only). */
    String live(String app) {
        return switch (app) {
            case "messages" -> city.phone.unread() > 0 ? String.valueOf(city.phone.unread()) : null;
            case "camera" -> dev().photos.size() + "/10";
            case "town" -> "$" + String.format("%,d", city.money.checkingOf(city.me));
            default -> null;
        };
    }

    void list(Ui2D ui, float x, float y, float W, float H, float s, Phone.Device d, View v, int fg, int dim, boolean light) {
        float pad = 16 * s, yy = y + 6 * s;
        // the title: Pane's huge lowercase panorama heading, Kore's bold large title, Aurora's app bar
        switch (d.model) {
            case BRICKLE -> { }
            case PANE -> {
                String title = v.title.toLowerCase(java.util.Locale.ROOT);
                float size = 40*s * Math.min(1, (W-2*pad)/Math.max(1,ui.width(ui.location,title,40*s)));
                ui.text(ui.location, title, x+pad-4*s, yy-6*s+(40*s-size)*0.5f, size, fg);
                yy += 50*s;
            }
            case KORE -> { ui.text(ui.mission, v.title, x + pad, yy, fit(ui,ui.mission,v.title,28*s,W-2*pad), fg); yy += 42 * s; }
            case AURORA -> { ui.rect(x, y, W, 48 * s, (d.accent & 0xFFFFFF) | 0x40000000); ui.text(ui.menu, v.title, x + pad, yy + 6 * s, fit(ui,ui.menu,v.title,20*s,W-2*pad), fg); yy += 54 * s; }
        }
        if ("tabs".equals(v.text)) {
            // the town portal's tabs: a strip, Left / Right to move between them
            float tx = x + pad;
            for (int i = 0; i < TOWN_TABS.length; i++) {
                if (i < v.tab - 1) continue;
                String t = TOWN_TABS[i];
                float tw = ui.width(ui.body, t, 13 * s);
                if (tx + tw > x + W) break;
                ui.text(ui.body, t, tx, yy, 13 * s, i == v.tab ? d.accent | 0xFF000000 : dim);
                if (i == v.tab) ui.rect(tx, yy + 18 * s, tw, 2 * s, d.accent);
                tx += tw + 14 * s;
            }
            yy += 30 * s;
        } else if (v.face != 0 && v.kind == Kind.LIST && g.actor(v.face) != null) {
            // the person's own head, large, the page's facts beside it
            float ph = 104 * s, pw = 88 * s;
            ui.roundRect(x + pad, yy, pw, ph, 12 * s, light ? 0x1E000000 : 0x48FFFFFF);
            hud.gfx().portrait(g.actor(v.face), x + pad, yy, pw, ph, hud.now, 1, true);
            float th = v.text.isEmpty() ? 0 : ui.wrap(v.text, x + pad + pw + 12 * s, yy + 6 * s, W - pad * 2 - pw - 12 * s, 15 * s, fg);
            yy += Math.max(ph, th + 8 * s) + 10 * s;
        } else if (!v.text.isEmpty() && v.kind == Kind.LIST) {
            yy += ui.wrap(v.text, x + pad, yy, W - pad * 2, 12 * s, dim) + 8 * s;
        }
        float big = d.bigText ? 1.25f : 1;
        if (v.kind == Kind.TEXT) {
            yy += 4 * s;
            ui.wrap(v.text.isEmpty() ? "No messages." : v.text, x + pad, yy - v.scroll, W - pad * 2, 13 * s * big, fg);
            return;
        }
        boolean people = v.rows.stream().anyMatch(r -> r.face() != 0);
        float rowH = (people ? 64 : 50) * s * (d.bigText ? 1.15f : 1), bottom = y + H - 30 * s;
        // keep the focused row in view
        int visible = (int) Math.max(1, (bottom - yy) / rowH);
        int first = Math.max(0, Math.min(v.focus - visible + 1, v.rows.size() - visible));
        if (v.focus < first) first = v.focus;
        for (int i = first; i < v.rows.size() && yy + rowH <= bottom + 1; i++) {
            target(i,x,yy,W,rowH);
            Row r = v.rows.get(i);
            boolean on = i == v.focus;
            if (on) {
                switch (d.model) {
                    case BRICKLE -> { }
                    case PANE -> ui.rect(x + 6 * s, yy, 4 * s, rowH - 8 * s, d.accent);
                    case KORE -> ui.roundRect(x + 8 * s, yy - 2 * s, W - 16 * s, rowH - 4 * s, 10 * s, light ? 0x14000000 : 0x26FFFFFF);
                    case AURORA -> ui.roundRect(x + 8 * s, yy - 2 * s, W - 16 * s, rowH - 4 * s, 22 * s, (d.accent & 0xFFFFFF) | 0x38000000);
                }
            }
            float size = (d.model == Phone.Model.PANE ? 19 : 16) * s * (d.bigText ? 1.2f : 1);
            // a person's row carries their own head (the phone's contact pictures are the people themselves)
            float inset = 0;
            if (r.face() != 0 && g.actor(r.face()) != null) {
                float fs = rowH - 12 * s;
                ui.roundRect(x + pad + 2 * s, yy - 1 * s, fs, fs, fs * 0.5f, light ? 0x1E000000 : 0x48FFFFFF);
                hud.gfx().portrait(g.actor(r.face()), x + pad + 2 * s, yy - 1 * s, fs, fs, hud.now, 1, false);
                inset = fs + 10 * s;
            }
            // an information line too long for one row breaks onto the row's second line instead of being cut off
            if (r.action() == null && r.sub() == null && ui.width(ui.body, r.label(), size) > W - pad * 2 - 36 * s - inset) {
                String full = r.label();
                int cut = full.indexOf("   ");
                if (cut < 0) { cut = full.length(); while (cut > 0 && (cut = full.lastIndexOf(' ', cut - 1)) > 0 && ui.width(ui.body, full.substring(0, cut), size) > W - pad * 2 - 36 * s - inset) {} }
                if (cut > 0) r = new Row(full.substring(0, cut).trim(), full.substring(cut).trim(), r.badge(), null, r.face());
            }
            String label = r.label();
            while (label.length() > 4 && ui.width(ui.body, label, size) > W - pad * 2 - 36 * s - inset) label = label.substring(0, label.length() - 2);
            if (!label.equals(r.label())) label = label.trim() + "...";
            float lift = people ? 7 * s : 0;
            ui.text(d.model == Phone.Model.PANE ? ui.location : ui.body, label, x + pad + 4 * s + inset, yy + lift + (r.sub() == null ? 10 * s : 2 * s), size, r.action() == null && !on ? dim : fg);
            if (r.sub() != null) {
                String sub = r.sub();
                while (sub.length() > 4 && ui.width(ui.body, sub, 12 * s * big) > W - pad * 2 - 36 * s - inset) sub = sub.substring(0, sub.length() - 2);
                if (!sub.equals(r.sub())) sub = sub.trim() + "...";
                ui.text(ui.body, sub, x + pad + 4 * s + inset, yy + lift + 24 * s * (d.bigText ? 1.15f : 1), 12 * s * big, d.model == Phone.Model.PANE ? d.accent | 0xFF000000 : dim);
            }
            if (r.badge() > 0) { ui.disc(x + W - pad - 8 * s, yy + 20 * s, 10 * s, d.model == Phone.Model.KORE ? 0xFFFF3B30 : d.accent); ui.flatCentered(ui.body, String.valueOf(r.badge()), x + W - pad - 8 * s, yy + 12 * s, 12 * s, 0xFFFFFFFF); }
            else if (r.action() != null && d.model == Phone.Model.KORE) ui.text(ui.body, ">", x + W - pad - 8 * s, yy + 12 * s, 16 * s, dim);
            if (d.model == Phone.Model.KORE && !on) ui.rect(x + pad + 4 * s + inset, yy + rowH - 5 * s, W - pad * 2 - inset - 4*s, 1, light ? 0x18000000 : 0x18FFFFFF);
            yy += rowH;
        }
        if (v.rows.size() > visible) {
            float trackH = bottom - (y + 60 * s), th = trackH * visible / v.rows.size(), ty = y + 60 * s + trackH * first / v.rows.size();
            ui.rect(x + W - 4 * s, ty, 2 * s, th, dim);
        }
        // the camera app's gallery entry sits under its page
    }

    void gallery(Ui2D ui, float x, float y, float W, float s, Phone.Device d, int fg, int dim) {
        View v = top();
        ui.text(ui.mission, "Gallery", x + 16 * s, y + 6 * s, 26 * s, fg);
        ui.text(ui.body, d.photos.size() + " / " + Phone.PHOTO_SLOTS, x + W - 70 * s, y + 14 * s, 14 * s, dim);
        float cell = (W - 16 * s * 2 - 8 * s * 2) / 3, gy = y + 52 * s;
        for (int i = 0; i < Phone.PHOTO_SLOTS; i++) {
            float cx = x + 16 * s + (i % 3) * (cell + 8 * s), cy = gy + (i / 3) * (cell + 8 * s);
            if (i < d.photos.size()) {
                target(i,cx,cy,cell,cell);
                int tex = thumb(ui, d.photos.get(i));
                ui.rect(cx, cy, cell, cell, 0xFF202428);
                if (tex != 0) { var p = d.photos.get(i); float a = p.w() / (float) p.h(); float u = a > 1 ? (1 - 1 / a) / 2 : 0, vv = a < 1 ? (1 - a) / 2 : 0; ui.rectTex(tex, cx, cy, cell, cell, u, vv, 1 - u, 1 - vv, 0xFFFFFFFF); }
                if (i == v.focus) ui.border(cx - 2, cy - 2, cell + 4, cell + 4, 3 * s, d.accent | 0xFF000000);
                ui.text(ui.body, String.valueOf(i + 1), cx + 4 * s, cy + 2 * s, 11 * s, 0xE0FFFFFF);
            } else {
                ui.border(cx, cy, cell, cell, s, (dim & 0xFFFFFF) | 0x70000000);
                ui.flatCentered(ui.body, String.valueOf(i + 1), cx + cell / 2, cy + cell / 2 - 7 * s, 12 * s, dim);
            }
        }
        if (d.photos.isEmpty()) ui.flatCentered(ui.body, "No photos yet", x + W / 2, gy + cell * 4 + 30 * s, 13 * s, dim);
    }
    void photo(Ui2D ui, float x, float y, float W, float s, View v, int fg, int dim) {
        var p = v.photo;
        int tex = thumb(ui, p);
        float iw = W - 16 * s, ih = iw * p.h() / p.w();
        if (ih > 460 * s) { ih = 460 * s; iw = ih * p.w() / p.h(); }
        if (tex != 0) ui.rectTex(tex, x + (W - iw) / 2, y + 30 * s, iw, ih, 0, 0, 1, 1, 0xFFFFFFFF);
        ui.text(ui.body, "Taken " + p.taken(), x + 16 * s, y + 6 * s, 13 * s, dim);
        if (v.confirming) {
            ui.text(ui.body, "Delete this photo?", x + 16 * s, y + 40 * s + ih, 15 * s, 0xFFFF7A6A);
            ui.text(ui.body, "Enter  Delete     Backspace  Keep", x + 16 * s, y + 62 * s + ih, 13 * s, fg);
        } else ui.text(ui.body, "Enter  Delete photo", x + 16 * s, y + 40 * s + ih, 13 * s, dim);
    }
    int thumb(Ui2D ui, Phone.Photo p) {
        return thumbs.computeIfAbsent(p.id(), id -> {
            try { var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(p.jpeg())); return img == null ? 0 : ui.texture(img); }
            catch (java.io.IOException e) { return 0; }
        });
    }

    void call(Ui2D ui, float x, float y, float W, float H, float s, Phone.Device d, View v, int fg, int dim) {
        var c = city.phone.call;
        if (c == null) return;
        String state = switch (c.state) { case RINGING -> "Incoming call"; case DIALING -> "Calling..."; case CONNECTED -> "Connected  " + (int) (g.time - c.since) + "s"; };
        switch (d.model) {
            case BRICKLE -> { }
            case PANE -> {
                ui.rect(x, y, W, H, d.accent);
                ui.text(ui.location, state.toLowerCase(), x + 16 * s, y + 20 * s, 18 * s, 0xD0FFFFFF);
                ui.wrap(c.name, x + 16 * s, y + 50 * s, W - 32 * s, 40 * s, 0xFFFFFFFF);
            }
            case KORE -> {
                ui.rect(x, y, W, H, 0xFF1C1C1E);
                ui.disc(x + W / 2, y + 120 * s, 50 * s, 0xFF3A3A3C);
                ui.centered(ui.mission, c.name.substring(0, 1), x + W / 2, y + 98 * s, 40 * s, 0xFFFFFFFF);
                ui.centered(ui.body, c.name, x + W / 2, y + 190 * s, fit(ui,ui.body,c.name,24*s,W-30*s), 0xFFFFFFFF);
                ui.centered(ui.body, state, x + W / 2, y + 224 * s, 14 * s, 0xFF9A9AA0);
            }
            case AURORA -> {
                ui.rect(x, y, W, H, 0xFF0E1A16);
                ui.roundRect(x + 14 * s, y + 40 * s, W - 28 * s, 140 * s, 24 * s, 0xFF1C2A25);
                ui.text(ui.body, state, x + 30 * s, y + 56 * s, 14 * s, d.accent | 0xFF000000);
                ui.text(ui.body, c.name, x + 30 * s, y + 84 * s, fit(ui,ui.body,c.name,24*s,W-60*s), 0xFFFFFFFF);
            }
        }
        float by = y + H - 110 * s;
        if (c.state == Phone.CallState.RINGING) {
            String[] opts = {"Answer", "Decline"}; int[] cols = {0xFF34C759, 0xFFFF3B30};
            for (int i = 0; i < 2; i++) {
                float bx = x + W * (i == 0 ? 0.28f : 0.72f);
                float half=d.model==Phone.Model.PANE ? 60*s : 30*s;
                target(i,bx-half,by-10*s,2*half,60*s);
                if (d.model == Phone.Model.PANE) { ui.rect(bx - 60 * s, by - 10 * s, 120 * s, 60 * s, cols[i]); if (v.focus == i) ui.border(bx - 62 * s, by - 12 * s, 124 * s, 64 * s, 3 * s, 0xFFFFFFFF); ui.centered(ui.body, opts[i].toLowerCase(), bx, by + 10 * s, 16 * s, 0xFFFFFFFF); }
                else { ui.disc(bx, by + 20 * s, 30 * s, cols[i]); if (v.focus == i) ui.ring(bx, by + 20 * s, 35 * s, 3 * s, 0xFFFFFFFF); ui.centered(ui.body, opts[i], bx, by + 58 * s, 13 * s, 0xFFFFFFFF); }
            }
        } else {
            float bx = x + W / 2;
            float half=d.model==Phone.Model.PANE ? 80*s : 30*s;
            target(0,bx-half,by-10*s,2*half,60*s);
            if (d.model == Phone.Model.PANE) { ui.rect(bx - 80 * s, by - 10 * s, 160 * s, 60 * s, 0xFFE51400); ui.border(bx - 82 * s, by - 12 * s, 164 * s, 64 * s, 3 * s, 0xFFFFFFFF); ui.centered(ui.body, "end call", bx, by + 10 * s, 16 * s, 0xFFFFFFFF); }
            else { ui.disc(bx, by + 20 * s, 30 * s, 0xFFFF3B30); ui.ring(bx, by + 20 * s, 35 * s, 3 * s, 0xFFFFFFFF); ui.centered(ui.body, "End", bx, by + 58 * s, 13 * s, 0xFFFFFFFF); }
        }
    }

    /** The viewfinder: the world fills the view; only the camera's own controls show (never captured). */
    void drawViewfinder(Ui2D ui, int w, int h) {
        Phone.Device d = dev();
        g.player.phoneUp = 1; g.player.phoneShell = d.model.shell & 0xFFFFFF;
        hud.cameraZoom = zoom; rpg.render.Atmosphere.lens = lens;
        if (brick()) { flip().viewfinder(ui, w, h, zoom, selfie); if (rpg.Main.capture != null) shotAt = g.time; return; }
        int c = 0xC0FFFFFF; float m = 60, L = 40;
        ui.line(m, m, m + L, m, 3, c); ui.line(m, m, m, m + L, 3, c);
        ui.line(w - m, m, w - m - L, m, 3, c); ui.line(w - m, m, w - m, m + L, 3, c);
        ui.line(m, h - m, m + L, h - m, 3, c); ui.line(m, h - m, m, h - m - L, 3, c);
        ui.line(w - m, h - m, w - m - L, h - m, 3, c); ui.line(w - m, h - m, w - m, h - m - L, 3, c);
        float cx = w / 2f, by = h - 110;
        switch (d.model) {
            case BRICKLE -> { }
            case PANE -> { ui.rect(cx - 36, by - 36, 72, 72, 0xFFFFFFFF); ui.rect(cx - 30, by - 30, 60, 60, 0xFF000000); ui.rect(cx - 24, by - 24, 48, 48, 0xFFFFFFFF); }
            case KORE -> { ui.disc(cx, by, 38, 0xFFFFFFFF); ui.disc(cx, by, 33, 0xFF000000); ui.disc(cx, by, 29, 0xFFFFFFFF); ui.flatCentered(ui.body, "PHOTO", cx, by - 70, 16, 0xFFFFD60A); }
            case AURORA -> { ui.disc(cx, by, 36, 0xFFFFFFFF); ui.disc(cx, by, 30, d.accent); ui.flatCentered(ui.body, "Photo    Portrait    Night", cx, by - 70, 15, 0xE0FFFFFF); }
        }
        ui.text(ui.body, String.format("%.1fx", zoom), cx + 70, by - 10, 18, 0xFFFFFFFF);
        ui.text(ui.body, d.photos.size() + "/10", cx - 120, by - 10, 18, d.photos.size() >= 10 ? 0xFFFF7A6A : 0xFFFFFFFF);
        ui.text(ui.body, selfie ? "Selfie" : "Rear", cx - 120, by + 14, 15, 0xD0FFFFFF); ui.text(ui.body, LENS[lens], cx + 70, by + 14, 15, 0xD0FFFFFF);
        ui.centered(ui.body, "Enter  Capture     Up / Down  Zoom     Left  Selfie     Right  Filter     Backspace  Back", cx, h - 40, 15, 0xD0FFFFFF);
        if (rpg.Main.capture == null && g.time - shotAt < 0.15) ui.rect(0, 0, w, h, 0x80FFFFFF);
        if (rpg.Main.capture != null) shotAt = g.time;
        hud.cameraZoom = zoom;
    }
    private double shotAt = -9;

    // ------------------------------------------------------------------ the mouse
    private record Target(int index,float x,float y,float w,float h) {}
    private final List<Target> targets=new ArrayList<>();
    private void target(int index,float x,float y,float w,float h) {
        targets.add(new Target(index,x,y,w,h));
    }
    static float fit(Ui2D ui,Ui2D.Face face,String text,float size,float width) {
        return size*Math.min(1,width/Math.max(1,ui.width(face,text,size)));
    }
    private void tap(float x,float y) {
        if(x<0 || y<0 || x>=SCREEN_W || y>=SCREEN_H || closingAt>=0) return;
        if(city.phone.call!=null && city.phone.call.state==Phone.CallState.RINGING &&
                top().kind!=Kind.CALL && y>=34*TS && y<80*TS) return;
        for(Target t:targets) {
            if(x<t.x || x>=t.x+t.w || y<t.y || y>=t.y+t.h) continue;
            top().focus=t.index;
            nav(0,0,true,false);
            return;
        }
    }

    // ------------------------------------------------------------------ glyphs (original, simple line icons)
    static void glyph(Ui2D ui, String app, float x, float y, float sz, int c) {
        float t = Math.max(1.5f, sz * 0.08f), cx = x + sz / 2, cy = y + sz / 2;
        switch (app) {
            case "contacts" -> { ui.ring(cx, y + sz * 0.32f, sz * 0.2f, t, c); ui.line(x + sz * 0.15f, y + sz * 0.95f, cx, y + sz * 0.6f, t, c); ui.line(cx, y + sz * 0.6f, x + sz * 0.85f, y + sz * 0.95f, t, c); }
            case "messages" -> { ui.border(x + sz * 0.08f, y + sz * 0.15f, sz * 0.84f, sz * 0.55f, t, c); ui.tri(x + sz * 0.25f, y + sz * 0.7f, x + sz * 0.45f, y + sz * 0.7f, x + sz * 0.25f, y + sz * 0.9f, c); }
            case "map" -> { ui.ring(cx, y + sz * 0.38f, sz * 0.24f, t, c); ui.tri(cx - sz * 0.2f, y + sz * 0.5f, cx + sz * 0.2f, y + sz * 0.5f, cx, y + sz * 0.95f, c); ui.disc(cx, y + sz * 0.38f, sz * 0.08f, c); }
            case "town" -> { ui.rect(x + sz * 0.1f, y + sz * 0.45f, sz * 0.8f, t, c); ui.tri(x + sz * 0.05f, y + sz * 0.42f, x + sz * 0.95f, y + sz * 0.42f, cx, y + sz * 0.08f, c); for (int i = 0; i < 4; i++) ui.rect(x + sz * (0.18f + i * 0.2f), y + sz * 0.5f, t, sz * 0.36f, c); ui.rect(x + sz * 0.08f, y + sz * 0.88f, sz * 0.84f, t, c); }
            case "camera" -> { ui.border(x + sz * 0.05f, y + sz * 0.28f, sz * 0.9f, sz * 0.6f, t, c); ui.ring(cx, y + sz * 0.58f, sz * 0.18f, t, c); ui.rect(x + sz * 0.3f, y + sz * 0.16f, sz * 0.3f, sz * 0.12f, c); }
            default -> { ui.ring(cx, cy, sz * 0.26f, t * 1.4f, c); for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4; ui.line(cx + (float) Math.cos(a) * sz * 0.3f, cy + (float) Math.sin(a) * sz * 0.3f, cx + (float) Math.cos(a) * sz * 0.45f, cy + (float) Math.sin(a) * sz * 0.45f, t * 1.4f, c); } }
        }
    }
    static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), gg = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), bb = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | gg << 8 | bb;
    }
}
