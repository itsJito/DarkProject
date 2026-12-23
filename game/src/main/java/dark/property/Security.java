package dark.property;

import dark.City;
import dark.Data;
import dark.ai.Residents;
import dark.law.Enforcement;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Ids;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.objects.Furniture;

/**
 * Building security: alarms, CCTV cameras, footage computers and alarm panels as physical devices.
 *
 * <p>A camera is a wall-mounted piece with an authored field of view; while it is operational (installed, enabled on its
 * panel, not damaged) and an offence happens where it can see the person responsible, it records a bounded observation -
 * what could be seen of them (build, head, clothing, a visible weapon), when, where and how clearly - on its building's
 * footage computer. Nothing hidden is recorded: no name, no pockets, no relationships. A record is a local copy: the
 * building's staff reviewing it, or the police investigation's "Review recordings" task, collects it into the Law's
 * evidence (a camera source, counted once). A record deleted at the computer before that is gone for future review (a
 * tombstone stays); one already delivered or collected stays known whatever happens to the local copy.
 *
 * <p>An alarm, while enabled, raises an alert on a configured offence inside its building: the bell rings, and the
 * police learn that something happened there - a location and a category, never who. Disabling a device stops new
 * observations or alerts; it never takes back what was already delivered. A damaged camera stays damaged until a funded
 * repair restores it. Using a panel or the computer without authority is interference, an offence of its own that only
 * someone who sees it can report: no stars come from pressing a key.
 */
public final class Security {
    public enum DeviceState { OPERATIONAL, DISABLED, DAMAGED }
    public enum RecState { AVAILABLE, DELIVERED, ACQUIRED, DELETED, EXPIRED }

    /** One camera: its piece, its building, the eye's position and the way it looks, and its label on the recordings. */
    public static final class Camera {
        public Furniture f; public final Building b; public final int number; public final String watches;
        public final float ex, ey, ez, lx, lz;
        Camera(Furniture f, Building b, int number, String watches, float ex, float ey, float ez, float lx, float lz) {
            this.f = f; this.b = b; this.number = number; this.watches = watches; this.ex = ex; this.ey = ey; this.ez = ez; this.lx = lx; this.lz = lz;
        }
        public String label() { return "CAM " + number + " - " + Security.area(watches); }
    }
    /** One recorded observation: what the camera could see of a person at an incident (2.5.5). */
    public static final class Record {
        public final long id, camera, incident, subject; public final int cameraNumber; public final String cameraLabel, kind;
        public final double minutes;
        public final String build, head, clothing, weapon, clothingKey, appearanceKey;
        public final float confidence;
        public RecState state = RecState.AVAILABLE;
        /** Whether a live recipient received it at the time (deleting the local copy cannot take that back). */
        public boolean delivered;
        Record(long id, long camera, int cameraNumber, String cameraLabel, long incident, long subject, String kind, double minutes,
               String build, String head, String clothing, String weapon, String clothingKey, String appearanceKey, float confidence) {
            this.id = id; this.camera = camera; this.cameraNumber = cameraNumber; this.cameraLabel = cameraLabel; this.incident = incident; this.subject = subject;
            this.kind = kind; this.minutes = minutes; this.build = build; this.head = head; this.clothing = clothing; this.weapon = weapon;
            this.clothingKey = clothingKey; this.appearanceKey = appearanceKey; this.confidence = confidence;
        }
        /** Still on the tape: it can be reviewed, collected or deleted. */
        public boolean local() { return state == RecState.AVAILABLE || state == RecState.DELIVERED || state == RecState.ACQUIRED; }
        /** Collection still has something to take (not deleted, expired or already taken). */
        public boolean collectable() { return state == RecState.AVAILABLE || state == RecState.DELIVERED; }
    }
    /** One building's security: its installed capabilities and their state, its devices, its tape. */
    public static final class Building {
        public final String place, name, level, live; public final boolean hasAlarm, hasCctv;
        public boolean alarmOn = true, cctvOn = true;
        public double alertUntil = -1; public String alertKind = ""; public long alertIncident;
        public Furniture panel, recorder;
        public final List<Camera> cameras = new ArrayList<>();
        public final List<Record> records = new ArrayList<>();
        /** The tape's revision: a review and a deletion that race are settled by whichever commits first. */
        public int revision;
        /** A staff review of the tape due (game seconds), for an incident. */
        public double reviewAt = -1; public long reviewIncident;
        /** The repair under way: the game minute it completes (-1 none). */
        public double repairAt = -1;
        /** An entry not yet keyed in: when the alarm goes off unless it is disabled first (-1 none), and who came in. */
        public double entryAt = -1; public long entryBy;
        /**
         * Someone with no business at the panel or the tape has been at it: the incident of the tampering, what was done
         * in the place while it was down (the alarm or cameras that should have caught it), and the doors left forced. The
         * first of the staff in finds it, puts it right and calls it in.
         */
        public boolean tampered; public long tamperIncident; public double tamperedAt;
        public final List<Long> whileDown = new ArrayList<>();
        public final List<rpg.objects.Door> forced = new ArrayList<>();
        /** Who of the staff is on their way to the panel to see to it (0: nobody yet). */
        public long checkingBy;
        Building(String place, String name, String level, boolean hasAlarm, boolean hasCctv, String live) {
            this.place = place; this.name = name; this.level = level; this.hasAlarm = hasAlarm; this.hasCctv = hasCctv; this.live = live;
        }
        public boolean alert(double now) { return alertUntil > now; }
    }

    // ------------------------------------------------------------------ installation (with the fixtures: stable ids)
    /** Every installed building, by place id (built with the world's fixtures). */
    public static final Map<String, Building> INSTALLED = new LinkedHashMap<>();
    /**
     * The devices' ids: inside the fixture range (Ids.fixture), so a load keeps them as the world's own pieces. (They
     * once started past its end, and every load swept the cameras, computers and panels out of the world.)
     */
    static final long FIRST_ID = Ids.CITY_FIXTURES + 400_000;

    /** Mounts each configured building's cameras, footage computer and panel, where the data and the walls allow. */
    public static void install(Rpg g) {
        INSTALLED.clear();
        long id = FIRST_ID;
        Map<String, Object> cfg = Data.obj("security");
        for (Map<String, Object> e : Data.list(cfg, "buildings")) {
            DevCity.Place p = DevCity.placeOrNull(Data.str(e, "place", ""));
            if (p == null) continue;
            Building b = new Building(p.id, p.name, Data.str(e, "level", "basic"), Data.bool(e, "alarm", false), Data.bool(e, "cctv", false), Data.str(e, "live", ""));
            long owner = ownerOf(p);
            int floor = DevCity.FLOOR;
            if (b.hasCctv) {
                int n = 1;
                for (Object w : Data.raw(e, "watch")) {
                    String point = String.valueOf(w);
                    if (!p.has(point)) continue;
                    int[] mount = mountFor(g, p, p.point(point), floor);
                    if (mount == null) { System.out.println("[Security] no wall for a camera on " + p.id + "/" + point); continue; }
                    Furniture f = new Furniture(id++, Furniture.Kind.CCTV_CAMERA, mount[0], mount[1], mount[0], mount[1], mount[3], mount[2], owner, true, floor);
                    f.name = "Security camera"; add(g, f, p.id + "/Security camera " + n);
                    float ey = floor + Math.min(Math.max(mount[3], 2.6f), 3.4f) - 0.45f;
                    float ex = mount[0] + 0.5f, ez = mount[1] + 0.5f;   // the lens sits at the cell's middle
                    float[] target = p.point(point);
                    float lx = target[0] - ex, lz = target[2] - ez, l = (float) Math.hypot(lx, lz);
                    b.cameras.add(new Camera(f, b, n, point, ex, ey, ez, lx / l, lz / l));
                    n++;
                }
                int[] rec = recorderCell(g, p, Data.str(e, "recorder", ""), floor);
                if (rec != null) {
                    Furniture f = new Furniture(id++, Furniture.Kind.FOOTAGE_COMPUTER, rec[0], rec[1], rec[0], rec[1], 1, rec[2], owner, false, floor);
                    f.name = "Footage computer"; add(g, f, p.id + "/Footage computer"); f.place(g, true);
                    b.recorder = f;
                }
            }
            int[] pan = panelMount(g, p, floor);
            if (pan != null) {
                Furniture f = new Furniture(id++, Furniture.Kind.ALARM_PANEL, pan[0], pan[1], pan[0], pan[1], 2, pan[2], owner, true, floor);
                f.name = b.hasAlarm && b.hasCctv ? "Security panel" : b.hasAlarm ? "Alarm panel" : "CCTV panel";
                add(g, f, p.id + "/" + f.name);
                b.panel = f;
            }
            INSTALLED.put(p.id, b);
        }
        int cams = 0; for (Building b : INSTALLED.values()) cams += b.cameras.size();
        System.out.printf("[Load] Security: %d buildings, %d cameras%n", INSTALLED.size(), cams);
    }
    private static void add(Rpg g, Furniture f, String key) {
        g.objects.add(f); g.objects.furniture.add(f);
        dark.world.CityFixtures.FURNITURE.put(key, f);
    }
    /** Who owns a building's devices (damaging them is an offence against them): the person in charge there. */
    static long ownerOf(DevCity.Place p) {
        for (Map<String, Object> r : Data.list(Data.root(), "residents")) {
            String key = Data.str(r, "key", "");
            if (Data.str(r, "post", "").startsWith(p.id + ":")) { long id = Residents.IDS.getOrDefault(key, 0L); if (id != 0) return id; }
        }
        return Residents.IDS.getOrDefault(p.use == DevCity.Use.POLICE ? "sergeant" : "manager", 0L);
    }

    /**
     * Where a camera covering a point goes: an inner wall cell high up (the wall solid behind it, the room open in front)
     * that sees the point, neither too near nor across the room, facing as squarely as it can. {x, z, facing, height}.
     */
    static int[] mountFor(Rpg g, DevCity.Place p, float[] target, int floor) {
        int[] best = null; float bestScore = -1e9f;
        int[][] walls = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};   // facing 0..3: the wall at +z, +x, -z, -x
        for (int x = p.x0 + 1; x <= p.x1 - 1; x++) for (int z = p.z0 + 1; z <= p.z1 - 1; z++) {
            int h = headroom(g, x, z, floor);
            if (h < 3) continue;
            int y = floor + Math.min(h, 3) - 1;
            for (int f = 0; f < 4; f++) {
                int wx = walls[f][0], wz = walls[f][1];
                if (!g.vox.solid(x + wx, y, z + wz) || g.vox.solid(x - wx, y, z - wz)) continue;
                if (rpg.world.Blocks.glass(g.vox.block(x + wx, y, z + wz))) continue;   // not on a window
                float ex = x + 0.5f, ez = z + 0.5f, ey = floor + Math.min(Math.max(h, 2.6f), 3.4f) - 0.45f;
                float dx = target[0] - ex, dz = target[2] - ez, d = (float) Math.hypot(dx, dz);
                if (d < 2.5f || d > 13) continue;
                if (!g.vox.sight(ex - wx * 0.35f, ey, ez - wz * 0.35f, target[0], floor + 1.2f, target[2])) continue;
                float cos = (-wx * dx - wz * dz) / d;   // the room side is -wall
                if (cos < 0.25f) continue;
                float score = cos * 3 - Math.abs(d - 6.5f) * 0.25f + (corner(g, x, y, z, wx, wz) ? 1.2f : 0);
                if (score > bestScore) { bestScore = score; best = new int[]{x, z, f, h}; }
            }
        }
        return best;
    }
    private static boolean corner(Rpg g, int x, int y, int z, int wx, int wz) {
        return wx == 0 ? g.vox.solid(x + 1, y, z) || g.vox.solid(x - 1, y, z) : g.vox.solid(x, y, z + 1) || g.vox.solid(x, y, z - 1);
    }
    private static int headroom(Rpg g, int x, int z, int floor) {
        if (!g.vox.solid(x, floor - 1, z)) return 0;
        int h = 0; while (h < 6 && !g.vox.solid(x, floor + h, z)) h++;
        return h;
    }
    /** The footage computer's cell: a free floor cell against a wall (a corner if one is free) nearest its point, clear of doors. */
    static int[] recorderCell(Rpg g, DevCity.Place p, String point, int floor) {
        float[] near = p.has(point) ? p.point(point) : new float[]{p.cx(), floor, p.cz()};
        int[] best = null; float bestScore = -1e9f;
        int[][] walls = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};
        for (int x = p.x0 + 1; x <= p.x1 - 1; x++) for (int z = p.z0 + 1; z <= p.z1 - 1; z++) {
            if (headroom(g, x, z, floor) < 2 || g.objects.furnitureAt(x, floor, z) != null || nearDoor(p, x, z, floor, 2.5f)) continue;
            int wallsAround = 0, wallFacing = -1, open = 0;
            for (int f = 0; f < 4; f++) {
                if (g.vox.solid(x + walls[f][0], floor, z + walls[f][1])) { wallsAround++; if (wallFacing < 0) wallFacing = f; }
                else if (g.vox.solid(x + walls[f][0], floor - 1, z + walls[f][1]) && g.objects.furnitureAt(x + walls[f][0], floor, z + walls[f][1]) == null) open++;
            }
            if (wallsAround == 0 || open == 0 || wallsAround >= 3) continue;
            // never the only way past: both sides along the wall stay open, or it is a corner
            float d = (float) Math.hypot(x + 0.5f - near[0], z + 0.5f - near[2]);
            if (d < 1.2f) continue;
            float score = -d + (wallsAround == 2 ? 2.5f : 0);
            if (score > bestScore) { bestScore = score; best = new int[]{x, z, wallFacing}; }
        }
        return best;
    }
    /** The panel's mount: on the inside wall beside the front door, at hand height. {x, z, facing}. */
    static int[] panelMount(Rpg g, DevCity.Place p, int floor) {
        DevCity.DoorSpec door = null;
        for (DevCity.DoorSpec d : p.doors) if (d.floor() == floor && !d.locked()) { door = d; break; }
        if (door == null && !p.doors.isEmpty()) door = p.doors.get(0);
        if (door == null) return null;
        int[][] walls = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};
        int[] best = null; float bestD = 1e9f;
        // the nearest solid, non-glass inside wall to the door: beside it if the wall allows, else wherever is nearest
        // (an all-glass storefront puts the keypad on the side or back wall)
        for (int[] c : door.cells()) for (int x = p.x0; x <= p.x1; x++) for (int z = p.z0; z <= p.z1; z++) {
            if (!p.inside(x + 0.5, z + 0.5) || g.vox.solid(x, floor + 1, z) || g.vox.solid(x, floor, z)) continue;
            boolean doorCell = false; for (int[] dc : door.cells()) if (dc[0] == x && dc[1] == z) doorCell = true;
            if (doorCell) continue;
            for (int f = 0; f < 4; f++) {
                int wx = walls[f][0], wz = walls[f][1];
                if (!g.vox.solid(x + wx, floor + 1, z + wz) || rpg.world.Blocks.glass(g.vox.block(x + wx, floor + 1, z + wz))) continue;
                if (g.objects.furnitureAt(x, floor, z) != null) continue;
                float d = (float) Math.hypot(x - c[0], z - c[1]);
                if (d < 1 || d >= bestD) continue;
                bestD = d; best = new int[]{x, z, f};
            }
        }
        return best;
    }
    private static boolean nearDoor(DevCity.Place p, int x, int z, int floor, float r) {
        for (DevCity.DoorSpec d : p.doors) for (int[] c : d.cells()) if (Math.hypot(c[0] - x, c[1] - z) < r) return true;
        return false;
    }
    /** A camera's point in words (what the recordings call it). */
    static String area(String point) {
        return switch (point) {
            case "register", "counter" -> "COUNTER"; case "aisle" -> "SALES FLOOR"; case "desk" -> "FRONT DESK"; case "booking" -> "BOOKING";
            case "evidence" -> "EVIDENCE"; case "common" -> "COMMON ROOM"; case "reception" -> "RECEPTION"; case "stock" -> "STOCKROOM";
            default -> point.toUpperCase();
        };
    }

    // ------------------------------------------------------------------ the running system
    private final Rpg g;
    private final City city;
    public final Map<String, Building> buildings = INSTALLED;
    public final int maxRecords, retentionMinutes, repairMinutes; public final long repairCost;
    public final float range, halfFov, alertSeconds, reviewSeconds;
    public final List<String> alarmKinds = new ArrayList<>();
    /** The entry delay: how long someone who comes into an armed building has to key the alarm off. */
    public final float entrySeconds;
    /** Break-ins found and called in by the staff (tampering discovered), for the checks. */
    public int discovered;
    long seq = 1;
    private Building interfering;
    double bellAt;
    public long captured, collected, deleted, expired, alerts, repaired, live, spent;
    public final List<String> log = new ArrayList<>();

    public Security(Rpg g, City city) {
        this.g = g; this.city = city;
        Map<String, Object> c = Data.obj("security");
        maxRecords = (int) Data.lng(c, "maxRecords", 64); retentionMinutes = (int) Data.lng(c, "retentionMinutes", 1440);
        range = (float) Data.num(c, "cameraRange", 16); halfFov = (float) Math.toRadians(Data.num(c, "cameraFov", 110) / 2);
        alertSeconds = (float) Data.num(c, "alertSeconds", 45); reviewSeconds = (float) Data.num(c, "reviewSeconds", 90);
        repairMinutes = (int) Data.lng(c, "repairMinutes", 240); repairCost = Data.lng(c, "repairCost", 120);
        for (Object k : Data.raw(c, "alarmKinds")) alarmKinds.add(String.valueOf(k));
        entrySeconds = (float) Data.num(c, "entrySeconds", 30);
    }

    /** The building a device belongs to. */
    public Building of(Furniture f) {
        for (Building b : buildings.values()) { if (b.panel == f || b.recorder == f) return b; for (Camera c : b.cameras) if (c.f == f) return b; }
        return null;
    }
    public Camera camera(Furniture f) { for (Building b : buildings.values()) for (Camera c : b.cameras) if (c.f == f) return c; return null; }
    public DeviceState state(Camera c) {
        if (g.wreckage != null && g.wreckage.damaged(c.f) || !c.f.placed) return DeviceState.DAMAGED;
        return c.b.cctvOn ? DeviceState.OPERATIONAL : DeviceState.DISABLED;
    }
    /** Whether a camera can see a person now: operational, in range and its field of view, and nothing in between. */
    public boolean sees(Camera c, Actor a) {
        if (a == g.player && g.notarget()) return false;
        if (state(c) != DeviceState.OPERATIONAL) return false;
        float dx = a.x - c.ex, dz = a.z - c.ez, d = (float) Math.hypot(dx, dz);
        if (d > range || d < 0.3f) return false;
        float cos = (dx * c.lx + dz * c.lz) / d;
        if (cos < Math.cos(halfFov)) return false;
        return g.vox.sight(c.ex, c.ey, c.ez, a.x, a.chestY(), a.z) || g.vox.sight(c.ex, c.ey, c.ez, a.x, a.eyeY(), a.z);
    }

    /**
     * An offence happened (Enforcement.incident): every operational camera that sees the person responsible records them
     * on its building's tape. Nothing is reported here: the incident's record keeps which tapes hold it first, then
     * {@link #after} delivers live feeds and raises alarms. Returns the records made.
     */
    public List<Record> incident(long incident, String kind, Actor culprit, float x, float z) {
        List<Record> made = new ArrayList<>();
        if (culprit == null) return made;
        for (Building b : buildings.values()) {
            for (Camera c : b.cameras) {
                if (!sees(c, culprit)) continue;
                boolean already = false;   // one clip per camera per incident (a rampage is one incident, one clip)
                for (Record r : b.records) if (r.camera == c.f.id && r.incident == incident) already = true;
                if (!already) made.add(capture(c, incident, kind, culprit));
            }
            // the staff review the tape soon after anything happens on it (a security duty)
            boolean onTape = made.stream().anyMatch(r -> b.records.contains(r));
            if (onTape && b.reviewAt < 0) { b.reviewAt = g.time + reviewSeconds; b.reviewIncident = incident; }
        }
        return made;
    }
    /** After the incident is on record: live feeds reach their recipients, and an enabled alarm where it happened goes off. */
    public void after(long incident, String kind, float x, float z, List<Record> made) {
        for (Record r : made) deliver(r);
        for (Building b : buildings.values()) {
            // tampering with a panel does not set off the alarm it is tampering with (its incident is kept for the staff)
            if (b == interfering) { if (b.tamperIncident == 0) b.tamperIncident = incident; continue; }
            DevCity.Place p = DevCity.placeOrNull(b.place);
            if (b.tampered && p != null && p.inside(x, z) && !b.whileDown.contains(incident)) b.whileDown.add(incident);
            if (p != null && p.inside(x, z) && b.hasAlarm && b.alarmOn && alarmKinds.contains(kind)) raise(b, incident, kind);
        }
    }
    Record capture(Camera c, long incident, String kind, Actor a) {
        float d = (float) Math.hypot(a.x - c.ex, a.z - c.ez);
        float light = g.vox == null ? 1 : Math.max(0.35f, g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.y + 1), (int) Math.floor(a.z)));
        boolean lit = DevCity.placeAt(a.x, a.z) != null;   // interiors are lit at every hour
        float conf = Math.max(0.2f, Math.min(0.85f, (0.85f - d / range * 0.35f) * (lit ? 1 : light)));
        var w = a.main();
        String weapon = w != null && !a.sheathed && w.family != rpg.item.ItemDef.Family.NONE && w.family != rpg.item.ItemDef.Family.TOOL ? w.name : null;
        String[] attire = rpg.law.Evidence.attire(a), head = rpg.law.Evidence.head(a);
        Record r = new Record(seq++, c.f.id, c.number, c.label(), incident, a.id, kind, g.state.minutes, rpg.law.Evidence.build(a), d < 11 ? head[0] : "too far to make out",
                attire[0], weapon, attire[1], Enforcement.appearanceOf(a), conf);
        Building b = c.b;
        b.records.add(r); b.revision++;
        captured++;
        trim(b);
        g.state.commit("CameraRecorded", a.id, c.f.id, DevCity.CITY, incident, c.label() + " " + kind);
        log(c.b.name + " " + c.label() + " recorded " + kind.toLowerCase() + " (incident " + incident + ")");
        return r;
    }
    /** Live delivery: a configured recipient on shift receives the observation now (it cannot be recalled later). */
    void deliver(Record r) {
        Building b = buildingOf(r);
        if (b == null || b.live.isEmpty() || r.state != RecState.AVAILABLE) return;
        if (!(g.actor(Residents.IDS.getOrDefault(b.live, 0L)) instanceof Npc rcpt) || !rcpt.alive || rcpt.routine == null || !rcpt.routine.onShift(g.state.hourOfDay())) return;
        r.delivered = true; r.state = RecState.DELIVERED; live++;
        city.enforcement.reportWith(r.incident, "live:" + r.camera, r.subject, attrs(r), r.confidence * 0.85f, 0.85f);
        log("live feed from " + r.cameraLabel + " reached " + rcpt.name);
    }
    static Map<String, String> attrs(Record r) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("appearance", r.appearanceKey); m.put("clothing", r.clothingKey);
        if (r.weapon != null) m.put("weapon", r.weapon);
        return m;
    }
    /** The tape keeps the newest records: past the limit the oldest local copy goes first (deterministic). */
    void trim(Building b) {
        int local = 0; for (Record r : b.records) if (r.local()) local++;
        for (Record r : b.records) { if (local <= maxRecords) break; if (r.local()) { r.state = RecState.EXPIRED; local--; expired++; } }
        // tombstones beyond twice the limit are dropped (acquired evidence lives in the Law's store, not here)
        while (b.records.size() > maxRecords * 2) b.records.remove(0);
    }
    void raise(Building b, long incident, String kind) {
        boolean fresh = !b.alert(g.time);
        b.alertUntil = g.time + alertSeconds; b.alertKind = kind; b.alertIncident = incident;
        if (!fresh) return;
        alerts++;
        g.state.commit("AlarmRaised", 0, b.panel == null ? 0 : b.panel.id, DevCity.CITY, incident, b.name + " " + kind);
        log(b.name + " alarm raised (" + kind.toLowerCase() + ")");
        // the police learn where and what kind of thing - not who (2.5.5)
        city.enforcement.reportWith(incident, "alarm:" + b.place, 0, Map.of(), 0.3f, 0.9f);
        // the alarm company's call is urgent: the nearest free officer runs to it
        DevCity.Place at = DevCity.placeOrNull(b.place);
        if (at != null) { float[] door = city.enforcement.entrance(at); city.enforcement.respond(incident, door[0], door[1], "the alarm at the " + b.name); }
        // the staff and anyone inside hear it
        DevCity.Place p = DevCity.placeOrNull(b.place);
        for (Npc n : g.npcs) if (n.alive && n.loaded && p != null && p.inside(n.x, n.z) && !n.watch()) {
            if (n.routine != null && b.place.equals(n.routine.postPlace)) g.ai.say(n, "The alarm's going off!");
            n.nextThink = 0;
        }
    }
    /** Collects one record into the Law's evidence (a review or the investigation's task): false if nothing is left to take. */
    public boolean collect(Record r, String by) {
        if (r == null || !r.collectable()) return false;
        r.state = RecState.ACQUIRED;
        Building b = buildingOf(r);
        if (b != null) b.revision++;
        collected++;
        city.enforcement.reportWith(r.incident, "camera:" + r.camera, r.subject, attrs(r), r.confidence, 0.9f);
        g.state.commit("FootageCollected", 0, r.camera, DevCity.CITY, r.incident, by);
        log("footage " + r.id + " (" + r.cameraLabel + ") collected by " + by);
        return true;
    }
    public Record record(long id) { for (Building b : buildings.values()) for (Record r : b.records) if (r.id == id) return r; return null; }
    public List<Record> recordsOf(long incident) { List<Record> l = new ArrayList<>(); for (Building b : buildings.values()) for (Record r : b.records) if (r.incident == incident) l.add(r); return l; }
    Building buildingOf(Record r) { for (Building b : buildings.values()) if (b.records.contains(r)) return b; return null; }

    /**
     * The player deletes a local record at the computer (2.5.5): the revision they saw must still stand (a review that
     * committed first wins). Removes it from future review; a delivered or collected copy stays known. Null when done.
     */
    public String delete(Actor a, Building b, long recordId, int seenRevision) {
        if (b.recorder == null || !b.recorder.placed) return "The computer is gone.";
        if (g.wreckage != null && g.wreckage.damaged(b.recorder)) return "The computer is smashed.";
        if (b.revision != seenRevision) return "The tape changed while you looked. Check it again.";
        Record r = null; for (Record x : b.records) if (x.id == recordId) r = x;
        if (r == null || !r.local()) return "That recording is no longer on the tape.";
        r.state = RecState.DELETED; b.revision++;
        deleted++;
        g.state.commit("FootageDeleted", a.id, r.camera, DevCity.CITY, r.incident, r.cameraLabel);
        log("footage " + r.id + " deleted at " + b.name);
        interfere(a, b, "deleted footage");
        return null;
    }
    /** A panel change (2.5.6): only the capability the panel has, confirmed through here. Null when done. */
    public String set(Actor a, Building b, String what, boolean on) {
        if (b.panel == null || !b.panel.placed || g.wreckage != null && g.wreckage.damaged(b.panel)) return "The panel is broken.";
        switch (what) {
            case "alarm" -> { if (!b.hasAlarm) return "No alarm is installed here."; if (b.alarmOn == on) return null; b.alarmOn = on; if (!on) { b.alertUntil = -1; b.entryAt = -1; } }
            case "cctv" -> { if (!b.hasCctv) return "No cameras are installed here."; if (b.cctvOn == on) return null; b.cctvOn = on; }
            case "silence" -> { if (!b.alert(g.time)) return "There is no alert to silence."; b.alertUntil = -1; }
            default -> { return "Unknown control."; }
        }
        b.revision++;
        b.panel.reach(a, g.time, Actor.Reach.SWITCH, 0, 1.413f, 0.44f);
        g.state.commit("SecurityChanged", a.id, b.panel.id, DevCity.CITY, 0, b.name + " " + what + (what.equals("silence") ? "" : on ? " on" : " off"));
        log(b.name + " " + what + (what.equals("silence") ? " silenced" : on ? " enabled" : " disabled") + " by " + a.name);
        interfere(a, b, what.equals("silence") ? "silenced the alarm" : (on ? "enabled " : "disabled ") + (what.equals("cctv") ? "the cameras" : "the alarm"));
        return null;
    }
    /**
     * Someone has come into a building through a door (a picked lock, a forced one): with its alarm armed and nobody of
     * its own there, the entry delay starts - the panel chirps, and unless the alarm is keyed off before it runs out it goes
     * off as a break-in. Staff, the police, and an alarm already sounding start nothing.
     */
    public void entered(Actor a, Building b, rpg.objects.Door through) {
        if (through != null && !b.forced.contains(through)) b.forced.add(through);
        if (!b.hasAlarm || !b.alarmOn || authorized(a, b) || b.alert(g.time) || b.entryAt >= 0) return;
        b.entryAt = g.time + entrySeconds; b.entryBy = a.id;
        if (b.panel != null && g.sfx != null && g.sfx.has("security.entry")) g.sfx.play("security.entry", b.panel.x, b.panel.floor + 1.5f, b.panel.z, 0.6f, 1f, 14);
        log(b.name + " entry delay started by " + a.name);
    }
    /** The building a point is in (one with security installed), or null. */
    public Building at(float x, float z) {
        for (Building b : buildings.values()) { DevCity.Place p = DevCity.placeOrNull(b.place); if (p != null && p.inside(x, z)) return b; }
        return null;
    }
    /** Where someone stands to use a wall device (a panel, the footage computer): in front of it, square to it. */
    public static float[] standAt(Furniture f, float off) {
        float cos = (float) Math.cos(f.yaw()), sin = (float) Math.sin(f.yaw());
        // Facing points into the supporting wall. The keypad is recessed into
        // the open cell, while the recorder occupies its whole desk cell.
        float offset = (f.kind == Furniture.Kind.ALARM_PANEL ? .44f : 0) - off;
        return new float[]{f.x + offset * sin, f.z + offset * cos, (float) Math.atan2(-sin, -cos)};
    }

    /** Whether someone works there with the authority to use its security (staff, or the police at a police building). */
    public boolean authorized(Actor a, Building b) {
        if (a instanceof Npc n) return n.routine != null && b.place.equals(n.routine.postPlace) || n.watch();
        DevCity.Place p = DevCity.placeOrNull(b.place);
        var m = city.roles.member(a.id);
        for (var rec : m.records) {
            if (rec.suspended) continue;
            if (b.place.equals(rec.org)) return true;
            if (p != null && p.use == DevCity.Use.POLICE && rec.role == dark.role.Roles.Role.LAW_ENFORCEMENT) return true;
            if (p != null && p.use == DevCity.Use.HOSPITAL && rec.role == dark.role.Roles.Role.MEDICAL_RESPONDER) return true;
        }
        return false;
    }
    /** Unauthorized interference is an offence of its own, known only if someone sees it (Law.crime's witnesses). */
    void interfere(Actor a, Building b, String what) {
        if (authorized(a, b)) return;
        if (!b.tampered) { b.tampered = true; b.tamperIncident = 0; b.tamperedAt = g.state.minutes; b.whileDown.clear(); }
        Furniture at = b.panel != null ? b.panel : b.recorder;
        interfering = b;
        try { g.law.crime(a, "TRESPASS", at == null ? 0 : at.owner, 0, at, 0); } finally { interfering = null; }
        log("unauthorized: " + a.name + " " + what + " at " + b.name);
    }

    public void update(float dt) {
        double now = g.time, minutes = g.state.minutes, hour = g.state.hourOfDay();
        for (Building b : buildings.values()) {
            // the entry delay ran out with the alarm still armed: a break-in, rung as one
            if (b.entryAt >= 0 && now >= b.entryAt) {
                b.entryAt = -1;
                if (b.alarmOn && g.actor(b.entryBy) instanceof Actor in && in.alive) {
                    Furniture at = b.panel != null ? b.panel : b.recorder;
                    g.law.crime(in, "TRESPASS", at == null ? 0 : at.owner, 0, at, 0);
                    log(b.name + " entry delay ran out: alarm");
                }
            }
            if (b.tampered) discover(b, hour);
            // the bell, rung at the panel while the alert stands
            if (b.alert(now) && b.panel != null && now >= bellAt) {
                if (g.sfx != null && g.sfx.has("security.alarm")) g.sfx.play("security.alarm", b.panel.x, b.panel.floor + 1.6f, b.panel.z, 0.9f, 1f, 48);
            }
            // retention: older than a day, the tape has gone round
            for (Record r : b.records) if (r.local() && minutes - r.minutes > retentionMinutes) { r.state = RecState.EXPIRED; expired++; b.revision++; }
            // the staff review: someone who works there, on shift, inside and not running from it
            if (b.reviewAt >= 0 && now >= b.reviewAt) {
                Npc staff = staffOn(b, hour);
                if (staff != null) {
                    int n = 0;
                    // everything new on the tape is pulled and handed over, not only the clip that prompted the look
                    for (Record r : new ArrayList<>(b.records)) if (collect(r, staff.name)) n++;
                    if (n > 0) g.ai.say(staff, "I'll pull that tape for the police.");
                    b.reviewAt = -1;
                } else b.reviewAt = now + 30;   // nobody there yet: looked at when someone is
            }
            // repairs: a damaged camera is booked for the maintenance crew, paid for, then restored
            for (Camera c : b.cameras) {
                if (state(c) != DeviceState.DAMAGED) continue;
                if (b.repairAt < 0) { b.repairAt = minutes + repairMinutes; log(b.name + " booked a repair for " + c.label()); }
                else if (minutes >= b.repairAt) {
                    String acct = fund(b);
                    if (acct.startsWith("ext:") || city.ledger.balance(acct) >= repairCost) {
                        city.ledger.transfer(acct, "ext:maintenance", repairCost, "security camera repair at " + b.name, city.ledger.newEvent());
                        spent += repairCost;
                        g.wreckage.restore(c.f);
                        repaired++;
                        g.state.commit("CameraRepaired", 0, c.f.id, DevCity.CITY, 0, b.name + " " + c.label());
                        log(b.name + " " + c.label() + " repaired");
                        b.repairAt = -1;
                    } else b.repairAt = minutes + 60;   // waiting on the money
                }
            }
        }
        if (now >= bellAt) bellAt = now + 3.9;   // the bell recording is four seconds: rung again just before it fades
    }
    /**
     * The first of the staff in finds what was done: they go to the panel, see it switched off (or the tape gone), put
     * the alarm and the cameras back on, lock any door left picked, and call it in - the tampering and everything done
     * in the place while it was down, so the police come and the investigation works from what is left.
     */
    void discover(Building b, double hour) {
        Npc staff = g.actor(b.checkingBy) instanceof Npc n && n.alive && !g.law.inCustody(n) ? n : null;
        if (staff == null) {
            b.checkingBy = 0;
            staff = staffOn(b, hour);
            if (staff == null || staff.duty != null || staff.fightTarget != 0) return;
            // a beat after they come in, not the frame they cross the door
            if (g.state.minutes - b.tamperedAt < 1) return;
            b.checkingBy = staff.id;
        }
        Furniture panel = b.panel != null && b.panel.placed ? b.panel : b.recorder;
        if (panel == null) { b.tampered = false; return; }
        float[] at = standAt(panel, 0.7f);
        if (staff.distTo(at[0], at[1]) > 0.9f) {
            if (staff.duty == null || staff.duty.kind != rpg.ai.Duty.Kind.EVENT || !"checking the alarm panel".equals(staff.duty.why)) {
                if (staff.duty != null && staff.duty.kind != rpg.ai.Duty.Kind.EVENT) return;   // busy with something that matters more
                staff.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, at[0], at[1], at[2], false, g.time + 60, "checking the alarm panel"); staff.duty.within = 0.45f;
                staff.nextThink = 0;
                g.ai.say(staff, b.hasAlarm && !b.alarmOn ? "Why isn't the alarm set?" : !b.cctvOn ? "Who turned the cameras off?" : "Somebody's been at the panel.");
            }
            return;
        }
        // at the panel: everything back on, by someone allowed to (no offence of their own)
        if (b.hasAlarm && !b.alarmOn) set(staff, b, "alarm", true);
        if (b.hasCctv && !b.cctvOn) set(staff, b, "cctv", true);
        for (rpg.objects.Door d : b.forced) if (!d.removed && !d.open && d.lockLevel > 0) d.locked = true;
        if (city.roles.tight(staff.id)) { g.ai.say(staff, "Somebody talked. When I find out who..."); b.whileDown.clear(); b.tamperIncident = 0; b.tampered = false; staff.duty = null; return; }
        g.ai.say(staff, b.whileDown.isEmpty() ? "Somebody's been at the alarm panel. I'm calling it in." : "Somebody switched the alarm off and robbed us. I'm calling the police.");
        List<Long> report = new ArrayList<>(b.whileDown);
        if (b.tamperIncident != 0 && !report.contains(b.tamperIncident)) report.add(0, b.tamperIncident);
        for (long inc : report) city.enforcement.reportWith(inc, "staff:" + b.place, 0, Map.of(), 0.45f, 0.9f);
        // an officer comes out to take the report; the tape is pulled for whatever it still holds
        DevCity.Place p = DevCity.placeOrNull(b.place);
        if (p != null && !report.isEmpty()) { float[] door = city.enforcement.entrance(p); city.enforcement.respond(report.get(report.size() - 1), door[0], door[1], "a break-in reported at the " + b.name); }
        if (b.reviewAt < 0 && !report.isEmpty()) { b.reviewAt = g.time + reviewSeconds; b.reviewIncident = report.get(0); }
        g.state.commit("BreakInDiscovered", staff.id, panel.id, DevCity.CITY, b.tamperIncident, b.name + " (" + report.size() + " incident(s))");
        log(b.name + " tampering found by " + staff.name + "; " + report.size() + " incident(s) reported");
        discovered++;
        b.tampered = false; b.whileDown.clear(); b.forced.clear(); b.checkingBy = 0;
        staff.duty = null;
    }

    /** Who pays for a building's repairs: the business's account, or the county for its public buildings. */
    String fund(Building b) {
        DevCity.Place p = DevCity.placeOrNull(b.place);
        if (p != null && (p.use == DevCity.Use.POLICE || p.use == DevCity.Use.HOSPITAL)) return "ext:county";
        return "biz:" + b.place;
    }
    Npc staffOn(Building b, double hour) {
        DevCity.Place p = DevCity.placeOrNull(b.place);
        for (Npc n : g.npcs) {
            if (!n.alive || n.routine == null || !b.place.equals(n.routine.postPlace) || !n.routine.onShift(hour)) continue;
            if (p != null && !p.inside(n.x, n.z)) continue;
            if (n.arrestedUntil > g.state.minutes || g.ai.threatFor(n) != null) continue;
            return n;
        }
        return null;
    }
    void log(String s) { log.add(String.format("[%.0f] %s", g.state.minutes, s)); while (log.size() > 120) log.remove(0); }

    // ------------------------------------------------------------------ KLASP direct actions on the devices (2.5.6)
    /** Hangs the panels' and computers' services on their pieces (and a camera's inspection on each camera). */
    public void bind() {
        for (Building b : buildings.values()) {
            // the devices are the world's pieces: after a load the world holds its own instances (or none), so each is
            // looked up again by its id (a camera left pointing at a piece no longer in the world could not be seen,
            // used or shot)
            b.panel = live(b.panel); b.recorder = live(b.recorder);
            for (Camera c : b.cameras) c.f = live(c.f);
            // who owns the devices (damaging them wrongs the business): known once the residents exist
            DevCity.Place p = DevCity.placeOrNull(b.place);
            long owner = p == null ? 0 : ownerOf(p);
            if (b.panel != null) b.panel.owner = owner;
            if (b.recorder != null) b.recorder.owner = owner;
            for (Camera c : b.cameras) c.f.owner = owner;
            if (b.panel != null) b.panel.service = new Device(b, "panel");
            if (b.recorder != null) b.recorder.service = new Device(b, "recorder");
            for (Camera c : b.cameras) c.f.service = new Device(b, "camera");
        }
    }
    /** The world's piece with this device's id; the device put back in the world if the world no longer has it. */
    private Furniture live(Furniture f) {
        if (f == null) return null;
        var w = g.objects.get(f.id);
        if (w instanceof Furniture o && !o.removed) return o;
        f.removed = false;
        g.objects.add(f); if (!g.objects.furniture.contains(f)) g.objects.furniture.add(f);
        return f;
    }
    final class Device implements Furniture.Service {
        final Building b; final String kind;
        Device(Building b, String kind) { this.b = b; this.kind = kind; }
        @Override public boolean alone(Furniture f, String action) { return true; }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            boolean broken = g.wreckage != null && g.wreckage.damaged(f);
            return switch (kind) {
                case "panel" -> List.of(Option.when(!broken, "security", "Use", 9, "The panel is smashed.", g.cfg.interactRange));
                case "recorder" -> List.of(Option.when(!broken, "footage", "Review", 9, "The computer is smashed.", g.cfg.interactRange));
                default -> List.of();
            };
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (a != g.player || g.ui == null) return null;
            switch (action) {
                case "security" -> { city.smart.work(f, () -> g.ui.openScreen(new dark.ui.SecurityScreens.Panel(g, b))); return Result.ok("panel"); }
                case "footage" -> { city.smart.work(f, () -> g.ui.openScreen(new dark.ui.SecurityScreens.Recorder(g, b))); return Result.ok("recorder"); }
                default -> { return null; }
            }
        }
    }

    // ------------------------------------------------------------------ the world remembers
    public Map<String, Object> save() {
        Map<String, Object> m = new HashMap<>();
        m.put("seq", seq);
        Map<String, Object> bs = new LinkedHashMap<>();
        for (Building b : buildings.values()) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("alarm", b.alarmOn); o.put("cctv", b.cctvOn); o.put("revision", b.revision);
            o.put("repairAt", b.repairAt); o.put("reviewIncident", b.reviewIncident); o.put("review", b.reviewAt >= 0);
            if (b.tampered) { o.put("tampered", true); o.put("tamperIncident", b.tamperIncident); o.put("tamperedAt", b.tamperedAt); o.put("whileDown", new ArrayList<>(b.whileDown));
                List<Long> doors = new ArrayList<>(); for (rpg.objects.Door d : b.forced) doors.add(d.id); o.put("forced", doors); }
            List<Object> rs = new ArrayList<>();
            for (Record r : b.records) rs.add(new ArrayList<>(List.of(r.id, r.camera, r.cameraNumber, r.cameraLabel, r.incident, r.subject, r.kind, r.minutes, r.build, r.head, r.clothing,
                    r.weapon == null ? "" : r.weapon, r.clothingKey, r.appearanceKey, (double) r.confidence, r.state.name(), r.delivered)));
            o.put("records", rs);
            bs.put(b.place, o);
        }
        m.put("buildings", bs);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        seq = ((Number) m.getOrDefault("seq", 1)).longValue();
        Map<String, Object> bs = (Map<String, Object>) m.getOrDefault("buildings", Map.of());
        for (Building b : buildings.values()) {
            Map<String, Object> o = (Map<String, Object>) bs.get(b.place);
            b.records.clear(); b.alertUntil = -1; b.reviewAt = -1;
            if (o == null) continue;
            b.alarmOn = (Boolean) o.getOrDefault("alarm", true); b.cctvOn = (Boolean) o.getOrDefault("cctv", true);
            b.revision = ((Number) o.getOrDefault("revision", 0)).intValue();
            b.repairAt = ((Number) o.getOrDefault("repairAt", -1.0)).doubleValue();
            b.tampered = Boolean.TRUE.equals(o.get("tampered")); b.checkingBy = 0; b.entryAt = -1;
            b.tamperIncident = ((Number) o.getOrDefault("tamperIncident", 0)).longValue();
            b.tamperedAt = ((Number) o.getOrDefault("tamperedAt", 0.0)).doubleValue();
            b.whileDown.clear(); for (Object x : (List<?>) o.getOrDefault("whileDown", List.of())) b.whileDown.add(((Number) x).longValue());
            b.forced.clear(); for (Object x : (List<?>) o.getOrDefault("forced", List.of())) if (g.objects.get(((Number) x).longValue()) instanceof rpg.objects.Door d) b.forced.add(d);
            b.reviewIncident = ((Number) o.getOrDefault("reviewIncident", 0)).longValue();
            if (Boolean.TRUE.equals(o.get("review"))) b.reviewAt = g.time + reviewSeconds;
            for (Object x : (List<Object>) o.getOrDefault("records", List.of())) {
                List<Object> l = (List<Object>) x;
                Record r = new Record(n(l, 0), n(l, 1), (int) n(l, 2), String.valueOf(l.get(3)), n(l, 4), n(l, 5), String.valueOf(l.get(6)), ((Number) l.get(7)).doubleValue(),
                        String.valueOf(l.get(8)), String.valueOf(l.get(9)), String.valueOf(l.get(10)), String.valueOf(l.get(11)).isEmpty() ? null : String.valueOf(l.get(11)),
                        String.valueOf(l.get(12)), String.valueOf(l.get(13)), ((Number) l.get(14)).floatValue());
                r.state = RecState.valueOf(String.valueOf(l.get(15)));
                r.delivered = Boolean.TRUE.equals(l.get(16));
                b.records.add(r);
            }
        }
    }
    private static long n(List<Object> l, int i) { return ((Number) l.get(i)).longValue(); }
}
