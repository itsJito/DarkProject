package dark.phone;

import dark.City;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * The resident's smartphone: physical devices owned like any possession, one of them active, each with its own
 * preferences and its own ten photographs; the resident's contacts, message threads and call history follow the
 * resident, not the device. Three fictional models share the same six applications and the same town services - none
 * knows more than another. Every message and call comes from something that happened in the world.
 */
public final class Phone {
    /** The three devices: name, base price, shell and accent colours. */
    public enum Model {
        BRICKLE("Brickle", 100, 0xFF50565E, 0xFF2F78BE),
        PANE("Pane Phone", 150, 0xFF1F6FD1, 0xFF1F6FD1),
        KORE("Kore ePhone", 1200, 0xFFE8E6E1, 0xFF0A84FF),
        AURORA("Aurora Phone", 650, 0xFF20252C, 0xFF3DDC97);
        public final String title; public final long price; public final int shell, accent;
        Model(String title, long price, int shell, int accent) { this.title = title; this.price = price; this.shell = shell; this.accent = accent; }
    }
    /** Exactly six applications, by stable id; each brand labels them its own way. */
    public static final String[] APPS = {"contacts", "messages", "map", "town", "camera", "settings"};
    public static final int PHOTO_SLOTS = 10;
    /** Accent palettes a device's Settings offers (Pane and Aurora), wallpapers (Kore and Aurora) and ringtones. */
    public static final int[] ACCENTS = {0xFF1F6FD1, 0xFFE51400, 0xFF60A917, 0xFFF0A30A, 0xFFAA00FF, 0xFF00ABA9, 0xFFD80073, 0xFF3DDC97};
    /**
     * Each make's own wallpapers (top colour, bottom colour, and two glows laid over them): Kore's soft premium washes,
     * Aurora's deeper material tones. Each named, so the settings say what it is.
     */
    public static final int[][] KORE_WALLS = {{0xFF2B2F6B, 0xFFE0788A, 0xFFFFB38A, 0xFF7B6CF0}, {0xFF0B3C5D, 0xFF3FA7C9, 0xFF8FE3E8, 0xFF2D6CDF}, {0xFF1A1A1F, 0xFF3A3A44, 0xFF8A8AA0, 0xFF50506A}};
    public static final int[][] BRICKLE_WALLS = {{0xFF0E2E52, 0xFF5E9BD2, 0xFFBFE2FF, 0xFF3F86C8}, {0xFF23262B, 0xFF8D96A1, 0xFFE8EDF2, 0xFF5B646F}, {0xFF4A0F12, 0xFFD8602E, 0xFFFFD08A, 0xFFB0282A}};
    public static final String[] BRICKLE_WALL_NAMES = {"Azure", "Steel", "Ember"};
    public static final String[] KORE_WALL_NAMES = {"Dusk", "Lagoon", "Graphite"};
    public static final int[][] AURORA_WALLS = {{0xFF0C2E2A, 0xFF1E6B55, 0xFF5FD3A6, 0xFF2A9D8F}, {0xFF2A1B3D, 0xFF5B3A8C, 0xFFE09BFF, 0xFF8C5BD6}, {0xFF2E1A0E, 0xFF8A4B1E, 0xFFFFC27A, 0xFFE07A3A}};
    public static final String[] AURORA_WALL_NAMES = {"Fern", "Orchid", "Ember"};
    public static int[][] walls(Model m) { return m == Model.BRICKLE ? BRICKLE_WALLS : m == Model.AURORA ? AURORA_WALLS : KORE_WALLS; }
    public static String wallName(Model m, int i) { String[] n = m == Model.BRICKLE ? BRICKLE_WALL_NAMES : m == Model.AURORA ? AURORA_WALL_NAMES : KORE_WALL_NAMES; return n[Math.floorMod(i, n.length)]; }
    public static final String[] RINGTONES = {"Classic", "Pulse", "Chime"};

    /** One photograph: a world frame, JPEG bytes kept inside the save (never a loose file). */
    public record Photo(long id, String taken, int w, int h, byte[] jpeg) {}
    /** One physical device: its model, its own preferences and its own photographs. */
    public static final class Device {
        public final long id; public final Model model;
        public int accent, wallpaper, ringtone; public boolean dark = true, largeTiles;
        /** Aurora: the widget under the icons instead of over them; gesture navigation instead of the three keys. */
        public boolean widgetBelow, gestures;
        /** Brickle: whether the buttons beep. */
        public boolean keyTones = true;
        /** How bright the screen is, 0 to 2. */
        public int bright = 2;
        /** What a text sounds like, and whether it just buzzes for everything. */
        public int alert; public boolean buzz;
        /** Bigger letters, for the smartphones. Brickle had this first, look at that. */
        public boolean bigText;
        public final List<Photo> photos = new ArrayList<>();
        Device(long id, Model model) { this.id = id; this.model = model; accent = model.accent; }
    }
    public static final class Msg {
        public final String from, body, at; public boolean read;
        Msg(String from, String body, String at, boolean read) { this.from = from; this.body = body; this.at = at; this.read = read; }
    }
    public enum CallState { RINGING, DIALING, CONNECTED }
    /** A call in progress (incoming ringing, outgoing dialing, connected). */
    public static final class Call {
        public final long who; public final String name; public final boolean incoming; public CallState state; public double since;
        final Runnable onConnect;
        Call(long who, String name, boolean incoming, CallState state, double since, Runnable onConnect) { this.who = who; this.name = name; this.incoming = incoming; this.state = state; this.since = since; this.onConnect = onConnect; }
    }

    private final Rpg g;
    private final City city;
    public final List<Device> devices = new ArrayList<>();
    public long active;
    public boolean granted;
    public final Map<String, List<Msg>> threads = new LinkedHashMap<>();
    public final List<String> callLog = new ArrayList<>();
    /**
     * The carrier's own records of the resident's calls: who, when (game minutes), which way. Kept whatever the handset's
     * log shows (deleting a call from the phone does not delete it at the carrier); the police can request them for a case.
     */
    public record Carrier(long who, double minutes, boolean incoming) {}
    public final List<Carrier> carrier = new ArrayList<>();
    public Call call;
    /** A waypoint set from the Map app (null: none); cleared on arrival. */
    public float[] pin; public String pinName;
    private long nextId = 1;
    /** Message keys already delivered, so a retried event never sends the same message twice. */
    private final java.util.Set<String> delivered = new java.util.LinkedHashSet<>();

    public final Emergency emergency;
    public Phone(Rpg g, City city) { this.g = g; this.city = city; emergency = new Emergency(city); }

    public void dialEmergency(Emergency.Service service, java.util.function.Consumer<String> reply) {
        if (call!=null || blocked()!=null) return;
        if (service==Emergency.Service.POLICE && city.roles.tight(city.me)) { city.notices.critical("You don't call the police."); return; }
        float x=g.player.x, y=g.player.y, z=g.player.z;
        call=new Call(0,service.label,false,CallState.DIALING,g.time,() -> reply.accept(emergency.dispatch(service,x,y,z)));
        callLog.add(0,"Emergency Services - "+service.label+"  "+g.state.clockText());
    }

    /** The free starter phone, once per resident (a creation grant, not a purchase). */
    public void grantStarter() {
        if (granted) return;
        granted = true;
        Device d = new Device(nextId++, Model.BRICKLE);
        devices.add(d); active = d.id;
        g.state.commit("PhoneGranted", city.me, 0, null, 0, Model.BRICKLE.title);
    }
    /** What this handset does when somebody wants you. */
    public String tone(boolean ring) {
        Device d = device();
        if (d == null) return ring ? "phone_ring" : "textmessage1";
        if (d.buzz) return "phone.buzz";
        int k = Math.floorMod(ring ? d.ringtone : d.alert, 3); boolean b = d.model == Model.BRICKLE;
        if (ring) return b ? "brickle.ring" + k : k == 0 ? "phone_ring" : "smart.ring" + k;
        return k > 0 ? "smart.sms" + k : b ? "brickle.sms" : "textmessage1";
    }
    public Device device() { for (Device d : devices) if (d.id == active) return d; return devices.isEmpty() ? null : devices.get(0); }

    /** Why the phone can't come out now (null: it can). */
    public String blocked() {
        if (device() == null) return "You don't have a phone";
        if (!g.player.alive) return "You're down";
        if (city.law.state == dark.law.CityLaw.State.INCARCERATED || g.law.inCustody(g.player)) return "Not in custody";
        int[] stars = city.enforcement.hud();
        if (stars[1] == dark.law.Enforcement.Phase.FILLED.ordinal()) return "Not during a pursuit";
        if (g.time - g.player.cs.lastHurt < 4 || city.firearms.firedWithin(4)) return "Not in a fight";
        return null;
    }

    // ------------------------------------------------------------------ devices: buying and switching
    /** A new device bought at the general store's electronics counter; the old one stays owned (never discarded). */
    public String buy(Model m) {
        var out = city.money.retail(city.me, "biz:store", m.price, m.title, city.ledger.newEvent());
        if (!out.ok()) return out.message();
        receive(m, "PhoneBought");
        return null;
    }

    public void grant(Model model) {
        activate(receive(model, "PhoneGranted"));
    }

    private Device receive(Model model, String event) {
        Device device = new Device(nextId++, model);
        devices.add(device);
        g.state.commit(event, city.me, 0, null, 0, model.title + " #" + device.id);
        return device;
    }
    /** Makes another owned device the active one (contacts and messages follow the resident; photos stay on each device). */
    public void activate(Device d) {
        if (!devices.contains(d) || d.id == active) return;
        active = d.id;
        g.state.commit("PhoneActivated", city.me, 0, null, 0, d.model.title + " #" + d.id);
    }

    // ------------------------------------------------------------------ messages
    /** A resident's name by their routine key (a sender), or the fallback. */
    public String residentName(String key, String fallback) {
        for (Npc n : g.npcs) if (n.routine != null && key.equals(n.routine.key)) return n.name;
        return fallback;
    }
    /** A message delivered by something that happened (deduplicated by key when given). */
    public void message(String key, String from, String body) {
        if (key != null && !delivered.add(key)) return;
        threads.computeIfAbsent(from, k -> new ArrayList<>()).add(new Msg(from, body, g.state.clockText(), false));
        if (city.hud != null) city.notices.post("Message from " + from, tone(false));
        g.state.commit("MessageReceived", 0, city.me, null, 0, from + ": " + body);
    }
    public int unread() { int n = 0; for (var t : threads.values()) for (Msg m : t) if (!m.read) n++; return n; }
    public int unread(String thread) { int n = 0; for (Msg m : threads.getOrDefault(thread, List.of())) if (!m.read) n++; return n; }
    public void markRead(String thread) { for (Msg m : threads.getOrDefault(thread, List.of())) m.read = true; }

    // ------------------------------------------------------------------ calls
    /** An outgoing call to a known contact: it rings a moment, then connects (or the contact can't pick up). */
    public void dial(Npc n, Runnable onConnect) {
        call = new Call(n.id, n.name, false, CallState.DIALING, g.time, onConnect);
        callLog.add(0, "Outgoing  " + n.name + "  " + g.state.clockText());
        carrier.add(new Carrier(n.id, g.state.minutes, false));
        if (carrier.size() > 400) carrier.remove(0);
    }
    /** An incoming call from someone with something to say (the HUD banners it; the phone needn't be open). */
    private double ringAt = -99;
    static final double RING_EVERY = 2.2;
    public void ring(long who, String name, Runnable onAccept) {
        if (call != null) return;
        call = new Call(who, name, true, CallState.RINGING, g.time, onAccept);
        if (city.hud != null) city.notices.post("Incoming call: " + name, tone(true));
        ringAt = g.time;
    }
    public void accept() {
        if (call == null || call.state != CallState.RINGING) return;
        call.state = CallState.CONNECTED; call.since = g.time;
        callLog.add(0, "Incoming  " + call.name + "  " + g.state.clockText());
        if (call.who != 0) { carrier.add(new Carrier(call.who, g.state.minutes, true)); if (carrier.size() > 400) carrier.remove(0); }
        if (call.onConnect != null) call.onConnect.run();
    }
    public void decline() {
        if (call == null) return;
        if (call.state == CallState.RINGING) callLog.add(0, "Declined  " + call.name + "  " + g.state.clockText());
        call = null;
    }
    public void update(float dt) {
        emergency.update();
        if (pin != null && Math.hypot(pin[0] - g.player.x, pin[2] - g.player.z) < 6) { city.notices.post("Arrived: " + pinName); pin = null; }
        if (call == null) return;
        if (call.state == CallState.DIALING && g.time - call.since > 1.6) {
            var a = g.actor(call.who);
            if (call.who!=0 && (!(a instanceof Npc n) || !n.alive)) { callLog.add(0, "No answer  " + call.name); city.notices.post(call.name + " doesn't pick up."); call = null; return; }
            call.state = CallState.CONNECTED; call.since = g.time;
            if (call.onConnect != null) call.onConnect.run();
        } else if (call.state == CallState.RINGING && g.time - ringAt > RING_EVERY && g.time - call.since <= 20) {
            // it keeps ringing until it is answered, declined or missed
            ringAt = g.time;
            if (g.sfx != null && g.sfx.has("ui." + tone(true))) g.sfx.ui(tone(true), 0.55f);
        } else if (call.state == CallState.RINGING && g.time - call.since > 20) {
            callLog.add(0, "Missed  " + call.name + "  " + g.state.clockText());
            city.notices.post("Missed call: " + call.name);
            call = null;
        }
    }

    // ------------------------------------------------------------------ photographs
    /** Stores a captured world frame on the active device (refused when its ten slots are full: never overwrites). */
    public String store(java.awt.image.BufferedImage frame) {
        Device d = device();
        if (d == null) return "No phone";
        if (d.photos.size() >= PHOTO_SLOTS) return "Gallery full (10/10). Delete a photo first.";
        boolean portrait = frame.getHeight() > frame.getWidth();
        int w = portrait ? 540 : 960, h = portrait ? 960 : 540;
        if (d.model == Model.BRICKLE) { w = 352; h = Math.round(352f * frame.getHeight() / frame.getWidth()); }   // a third of a megapixel, and proud of it
        var img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var gr = img.createGraphics();
        gr.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        // fill the frame (cropped to the photo's aspect), never stretched
        float sc = Math.max(w / (float) frame.getWidth(), h / (float) frame.getHeight());
        int dw = Math.round(frame.getWidth() * sc), dh = Math.round(frame.getHeight() * sc);
        gr.drawImage(frame, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
        gr.dispose();
        byte[] bytes = jpeg(img, 0.8f);
        for (float q = 0.7f; bytes.length > 512 * 1024 && q > 0.3f; q -= 0.1f) bytes = jpeg(img, q);
        if (bytes.length > 512 * 1024) return "Photo too large to keep.";
        d.photos.add(new Photo(nextId++, g.state.clockText(), w, h, bytes));
        g.state.commit("PhotoTaken", city.me, 0, null, 0, d.model.title + " " + d.photos.size() + "/" + PHOTO_SLOTS);
        return null;
    }
    public void delete(Device d, Photo p) { if (d.photos.remove(p)) g.state.commit("PhotoDeleted", city.me, 0, null, 0, d.model.title); }
    static byte[] jpeg(java.awt.image.BufferedImage img, float quality) {
        try {
            var out = new java.io.ByteArrayOutputStream();
            var writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
            var param = writer.getDefaultWriteParam();
            param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT); param.setCompressionQuality(quality);
            try (var ios = javax.imageio.ImageIO.createImageOutputStream(out)) { writer.setOutput(ios); writer.write(null, new javax.imageio.IIOImage(img, null, null), param); }
            writer.dispose();
            return out.toByteArray();
        } catch (java.io.IOException e) { return new byte[0]; }
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("granted", granted); m.put("active", active); m.put("next", nextId);
        List<Object> ds = new ArrayList<>();
        for (Device d : devices) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", d.id); x.put("model", d.model.name()); x.put("accent", d.accent); x.put("wallpaper", d.wallpaper); x.put("ringtone", d.ringtone); x.put("dark", d.dark); x.put("large", d.largeTiles); x.put("widgetBelow", d.widgetBelow); x.put("gestures", d.gestures); x.put("keyTones", d.keyTones); x.put("bright", d.bright); x.put("alert", d.alert); x.put("buzz", d.buzz); x.put("bigText", d.bigText);
            List<Object> ps = new ArrayList<>();
            for (Photo p : d.photos) ps.add(Map.of("id", p.id(), "taken", p.taken(), "w", p.w(), "h", p.h(), "jpeg", Base64.getEncoder().encodeToString(p.jpeg())));
            x.put("photos", ps);
            ds.add(x);
        }
        m.put("devices", ds);
        Map<String, Object> ts = new LinkedHashMap<>();
        threads.forEach((k, v) -> { List<Object> l = new ArrayList<>(); for (Msg msg : v) l.add(List.of(msg.from, msg.body, msg.at, msg.read)); ts.put(k, l); });
        m.put("threads", ts);
        m.put("emergency", emergency.save());
        m.put("calls", new ArrayList<>(callLog.subList(0, Math.min(30, callLog.size()))));
        m.put("delivered", new ArrayList<>(delivered));
        List<Object> cr = new ArrayList<>(); for (Carrier c : carrier) cr.add(List.of(c.who(), c.minutes(), c.incoming()));
        m.put("carrier", cr);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        emergency.load((List<?>)m.getOrDefault("emergency",List.of()));
        devices.clear(); threads.clear(); callLog.clear(); delivered.clear(); call = null;
        granted = Boolean.TRUE.equals(m.get("granted"));
        active = ((Number) m.getOrDefault("active", 0)).longValue();
        nextId = ((Number) m.getOrDefault("next", 1)).longValue();
        for (Object o : (List<Object>) m.getOrDefault("devices", List.of())) {
            var x = (Map<String, Object>) o;
            Device d = new Device(((Number) x.get("id")).longValue(), Model.valueOf((String) x.get("model")));
            d.accent = ((Number) x.getOrDefault("accent", d.model.accent)).intValue(); d.wallpaper = ((Number) x.getOrDefault("wallpaper", 0)).intValue();
            d.ringtone = ((Number) x.getOrDefault("ringtone", 0)).intValue(); d.dark = !Boolean.FALSE.equals(x.get("dark")); d.largeTiles = Boolean.TRUE.equals(x.get("large"));
            d.widgetBelow = Boolean.TRUE.equals(x.get("widgetBelow")); d.gestures = Boolean.TRUE.equals(x.get("gestures")); d.keyTones = !Boolean.FALSE.equals(x.get("keyTones")); d.bright = Math.max(0, Math.min(2, ((Number) x.getOrDefault("bright", 2)).intValue())); d.alert = ((Number) x.getOrDefault("alert", 0)).intValue(); d.buzz = Boolean.TRUE.equals(x.get("buzz")); d.bigText = Boolean.TRUE.equals(x.get("bigText"));
            for (Object po : (List<Object>) x.getOrDefault("photos", List.of())) {
                var p = (Map<String, Object>) po;
                try { d.photos.add(new Photo(((Number) p.get("id")).longValue(), (String) p.get("taken"), ((Number) p.get("w")).intValue(), ((Number) p.get("h")).intValue(), Base64.getDecoder().decode((String) p.get("jpeg")))); }
                catch (RuntimeException bad) { city.notices.post("A damaged photo on your " + d.model.title + " was set aside."); }
            }
            devices.add(d);
        }
        for (var e : ((Map<String, Object>) m.getOrDefault("threads", Map.of())).entrySet()) {
            List<Msg> l = new ArrayList<>();
            for (Object o : (List<Object>) e.getValue()) { var r = (List<Object>) o; l.add(new Msg((String) r.get(0), (String) r.get(1), (String) r.get(2), Boolean.TRUE.equals(r.get(3)))); }
            threads.put(e.getKey(), l);
        }
        for (Object o : (List<Object>) m.getOrDefault("calls", List.of())) callLog.add(String.valueOf(o));
        for (Object o : (List<Object>) m.getOrDefault("delivered", List.of())) delivered.add(String.valueOf(o));
        carrier.clear();
        for (Object o : (List<Object>) m.getOrDefault("carrier", List.of())) { var r = (List<Object>) o; carrier.add(new Carrier(((Number) r.get(0)).longValue(), ((Number) r.get(1)).doubleValue(), Boolean.TRUE.equals(r.get(2)))); }
        // a save from before phones: one logged starter grant (migration)
        if (!granted && devices.isEmpty()) grantStarter();
    }
}
