package dark.ui;

import astratto.bridge.AstrattoNative;
import dark.City;
import dark.world.DevCity;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.system.MemoryUtil;
import rpg.Rpg;
import rpg.ui.Fragment;
import rpg.ui.Hud;
import rpg.ui.Style;
import rpg.ui.Ui2D;
import rpg.world.Blocks;

/**
 * The minimap and the full map. One flat top-down picture of the town baked from the world's blocks in
 * a restrained palette - dark asphalt, lighter pavements, pale building roofs, muted parks and water - with the radar
 * icons over it for the places the resident knows: shops, the clinic, the gunstore, homes for rent and the home they
 * hold. The minimap sits bottom left, round, turning with the camera, north marked on its rim, the tracked task's
 * waypoint and the police in pursuit (only when seen) on it. The full map is the same picture in the map screen, north
 * up, with a legend.
 */
public final class CityRadar {
    private final Rpg g;
    private final City city;
    private final Hud hud;
    private int tex;
    private ByteBuffer px;
    private final int S = DevCity.S;

    public CityRadar(Rpg g, City city, Hud hud) { this.g = g; this.city = city; this.hud = hud; }

    /** The clock for anything that blinks. Somebody asked for less motion, it don't run. */
    private double now() { return hud.settings.values.reducedMotion ? 0 : hud.now; }
    /** The baked picture's texture (built on first use, again after the world's map columns change). */
    int texture() {
        if (tex == 0 || !g.mapColumns.isEmpty()) {
            if (px == null) px = MemoryUtil.memAlloc(S * S * 4);
            boolean all = tex == 0;
            if (all) { for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) column(x, z); }
            else for (int k : g.mapColumns) { int x = k >> 16, z = (short) (k & 0xFFFF); if (x >= 0 && z >= 0 && x < S && z < S) column(x, z); }
            g.mapColumns.clear();
            px.position(0).limit(S * S * 4);
            if (tex == 0) tex = hud.gfx().renderer().texture(AstrattoNative.TEX_2D, S, S, 1, 0, px);
            else hud.gfx().renderer().textureUpdate(tex, px);
        }
        return tex;
    }

    private void column(int x, int z) {
        int top = 0, ty = 0;
        for (int y = DevCity.H - 1; y >= 0; y--) { int b = g.vox.block(x, y, z); if (b != 0) { top = b; ty = y; break; } }
        int c;
        boolean raised = ty > DevCity.FLOOR + 1;
        if (top == Blocks.WATER) c = 0x2E4F6E;
        else if (top == Blocks.ASPHALT) c = 0x2B2E33;
        else if (top == Blocks.SIDEWALK || top == Blocks.CONCRETE && !raised) c = 0x4A4E54;
        else if (top == Blocks.GRASS || top == Blocks.DIRT) c = 0x34463A;
        else if (top == Blocks.SAND) c = 0x6A6250;
        else if (raised) c = 0x8C9096;   // roofs: buildings read as pale blocks
        else c = 0x3C4046;
        int at = (z * S + x) * 4;
        px.put(at, (byte) (c >> 16)).put(at + 1, (byte) (c >> 8)).put(at + 2, (byte) c).put(at + 3, (byte) 255);
    }

    /** Draws a blip: a radar icon from the atlas. */
    static void icon(Ui2D ui, String icon, float x, float y, float size) { ui.img(icon, x, y, size, Style.fade(0xFFFFFFFF, ui.alpha)); }
    /** A place's radar icon, or null when it shows none. */
    static String icon(DevCity.Place p) {
        if (p == DevCity.placeOrNull("bank")) return "radar_cash";
        return switch (p.use) {
            case STORE, SUPPLIER -> "radar_cash";
            case DINER -> "radar_diner";
            case RESTAURANT -> "radar_burgershop";
            case GUNSTORE -> "radar_gunstore";
            case CLOTHING -> "radar_clothing";
            case HOSPITAL -> "radar_hostpital";
            case POLICE -> "radar_police";
            case APARTMENTS -> "apartmentbuilding";
            case CLUBHOUSE -> "radar_dateDrink";
            default -> null;
        };
    }
    static String label(DevCity.Place p) {
        return switch (p.use) {
            case STORE, SUPPLIER -> "Store";
            case DINER -> "Diner";
            case RESTAURANT -> "Restaurant";
            case GUNSTORE -> "Gunstore";
            case CLOTHING -> "Clothing and salon";
            case HOSPITAL -> "Hospital";
            case POLICE -> p.id.equals("townpolice") ? "DevTown Police" : "DevCity Police";
            case APARTMENTS -> "Apartments";
            case CLUBHOUSE -> "Bar";
            default -> p.name;
        };
    }

    /** The blips: radar icon, world x, z. The home the resident holds shows as theirs (the safehouse marked as such). */
    List<Object[]> blips() {
        List<Object[]> l = new ArrayList<>();
        for (DevCity.Place p : DevCity.PLACES) {
            String ic = icon(p);
            if (ic == null) continue;
            float[] at = p.doors.isEmpty() ? new float[]{p.cx(), p.cz()} : new float[]{p.doors.get(0).cells()[0][0] + 0.5f, p.doors.get(0).cells()[0][1] + 0.5f};
            l.add(new Object[]{ic, at[0], at[1], label(p)});
        }
        for (var d : city.loadout.dropped.values()) l.add(new Object[]{"radar_gunDropped", d.x(), d.z(), "Your " + d.name() + " (last dropped here)"});
        for (var unit : city.leases.units.values()) {
            DevCity.Place p = DevCity.placeOrNull(unit.id);
            if (p == null) continue;
            boolean mine = unit.tenant == city.me || unit.owned(city.me);
            if (mine) {
                boolean safe = unit.id.equals(city.leases.safehouse);
                l.add(new Object[]{safe ? "radar_propertySafehouse" : unit.residential ? "radar_propertyOwned" : "radar_propertyBusiness", p.cx(), p.cz(), safe ? "Your safehouse" : unit.residential ? "Your home" : "Your business"});
            }
            // titles on the market, and titles someone else now holds
            else if (unit.forSale() && unit.owner == 0) l.add(new Object[]{"radar_propertyUnowned", p.cx(), p.cz(), unit.name + " (for sale, $" + String.format("%,d", unit.price) + ")"});
            else if (unit.owner != 0) l.add(new Object[]{"radar_propertyOther", p.cx(), p.cz(), unit.name + " (owned by " + g.nameOf(unit.owner) + ")"});
        }
        return l;
    }

    // ------------------------------------------------------------------ the minimap
    public final class Minimap extends Fragment {
        static final float R = 92, SCALE = 3.4f;   // radius on screen; screen pixels per metre
        public Minimap() { super("city.minimap"); }
        @Override protected boolean active() { return hud.scene == Hud.Scene.WORLD; }
        @Override public float width() { return R * 2 + 8; }
        @Override public float height() { return R * 2 + 8; }
        @Override public void draw(Ui2D ui, float x, float y) {
            if (hud.dialog != null) return;
            float cx = x + R + 4, cy = y + R + 4;
            float yaw = g.controller.camYaw;
            float co = (float) Math.cos(yaw), si = (float) Math.sin(yaw);
            ui.disc(cx, cy, R + 4, 0xE0000000);
            // the picture: a fan of triangles over the disc, its texture coordinates turned with the camera
            int t = texture();
            float px0 = g.player.x, pz0 = g.player.z;
            int N = 48;
            for (int i = 0; i < N; i++) {
                double a0 = i * Math.PI * 2 / N, a1 = (i + 1) * Math.PI * 2 / N;
                float sx0 = cx + (float) Math.cos(a0) * R, sy0 = cy + (float) Math.sin(a0) * R, sx1 = cx + (float) Math.cos(a1) * R, sy1 = cy + (float) Math.sin(a1) * R;
                float[] u0 = uv(cx, cy, sx0, sy0, px0, pz0, co, si), u1 = uv(cx, cy, sx1, sy1, px0, pz0, co, si), uc = uv(cx, cy, cx, cy, px0, pz0, co, si);
                ui.quad(t, new float[]{cx, cy, sx0, sy0, sx1, sy1, sx1, sy1}, new float[]{uc[0], uc[1], u0[0], u0[1], u1[0], u1[1], u1[0], u1[1]}, Style.fade(0xFFFFFFFF, ui.alpha), 0);
            }
            // the perimeters the player can know of, each with its own pattern (never hidden plans or officer positions)
            boolean chase = city.enforcement.activelyPursued();
            for (var pm : city.enforcement.knownPerimeters()) perimeter(ui, pm, chase, cx, cy, co, si);
            float[] pa = city.enforcement.pursuitArea();
            if (pa != null) { float[] c = toScreen(pa[0], pa[1], cx, cy, co, si); zone(ui, "PURSUIT", c[0], c[1], pa[2] * SCALE, cx, cy, R - 1, now()); }
            // blips, clamped to the rim when beyond it
            // places beyond the rim are left off (a pile of far-off icons on the rim says nothing); your own property and
            // the waypoint stay clamped to the rim so they can always be found
            for (Object[] b : blips()) blip(ui, (String) b[0], (float) b[1], (float) b[2], cx, cy, co, si, ((String) b[0]).startsWith("radar_property"));
            for (float[] m : city.story.marks()) waypoint(ui, m[0], m[1], cx, cy, co, si, false);
            float[] wp = city.tasks.waypoint();
            boolean custom = wp == null && city.phone.pin != null;
            if (wp == null) wp = city.phone.pin;
            if (wp != null) waypoint(ui, wp[0], wp[2], cx, cy, co, si, custom);
            // police seen pursuing: red/blue flashing dots (only officers in sight - never hidden positions)
            if (city.enforcement.hud()[1] == dark.law.Enforcement.Phase.FILLED.ordinal()) for (var n : g.npcs) {
                if (!n.alive || !n.loaded || !city.enforcement.isOfficer(n.id) || n.distTo(g.player) > 60 || !g.vox.sight(g.player.x, g.player.eyeY(), g.player.z, n.x, n.eyeY(), n.z)) continue;
                float[] s = toScreen(n.x, n.z, cx, cy, co, si);
                if (Math.hypot(s[0] - cx, s[1] - cy) > R - 4) continue;
                boolean flash = (now() * 4 % 2) < 1;
                ui.disc(s[0], s[1], 4.5f, flash ? 0xFFE0483C : 0xFF4A7CE8);
            }
            // the player: an arrow pointing where they face (the map turns with the camera)
            float dir = g.player.yaw - yaw;
            float ax = (float) -Math.sin(dir), ay = (float) -Math.cos(dir);
            float bx = -ay, by = ax;
            ui.tri(cx + ax * 13, cy + ay * 13, cx - ax * 8 + bx * 9, cy - ay * 8 + by * 9, cx - ax * 8 - bx * 9, cy - ay * 8 - by * 9, 0xFF000000);
            ui.tri(cx + ax * 10, cy + ay * 10, cx - ax * 6 + bx * 6.5f, cy - ay * 6 + by * 6.5f, cx - ax * 6 - bx * 6.5f, cy - ay * 6 - by * 6.5f, 0xFFF4F4F2);
            // north on the rim
            float[] n = rotate(0, -1, co, si);
            ui.img("radar_north", cx + n[0] * R - 11, cy + n[1] * R - 11, 22, Style.fade(0xFFFFFFFF, ui.alpha));
            ui.ring(cx, cy, R + 1, 2, Style.fade(0x80FFFFFF, ui.alpha));
        }
        private void perimeter(Ui2D ui, dark.law.Enforcement.Perimeter pm, boolean chase, float cx, float cy, float co, float si) {
            float[] c = toScreen(pm.x, pm.z, cx, cy, co, si);
            zone(ui, chase && pm.type.equals("CONTAINMENT") ? "PURSUIT" : pm.type, c[0], c[1], pm.r * SCALE, cx, cy, R - 1, now());
        }
        private float[] uv(float cx, float cy, float sx, float sy, float px0, float pz0, float co, float si) {
            float dx = (sx - cx) / SCALE, dy = (sy - cy) / SCALE;
            // screen right/down to world: the camera looks along yaw (forward = -z at yaw 0)
            float wx = px0 + dx * co + dy * si, wz = pz0 - dx * si + dy * co;
            return new float[]{wx / S, wz / S};
        }
        private float[] toScreen(float wx, float wz, float cx, float cy, float co, float si) {
            float dx = wx - g.player.x, dz = wz - g.player.z;
            float sx = dx * co - dz * si, sy = dx * si + dz * co;
            return new float[]{cx + sx * SCALE, cy + sy * SCALE};
        }
        private float[] rotate(float wx, float wz, float co, float si) { return new float[]{wx * co - wz * si, wx * si + wz * co}; }
        private void blip(Ui2D ui, String icon, float wx, float wz, float cx, float cy, float co, float si, boolean clamp) {
            float[] s = toScreen(wx, wz, cx, cy, co, si);
            float d = (float) Math.hypot(s[0] - cx, s[1] - cy);
            if (d > R - 9) { if (!clamp) return; s[0] = cx + (s[0] - cx) * (R - 9) / d; s[1] = cy + (s[1] - cy) * (R - 9) / d; }
            icon(ui, icon, s[0] - 10, s[1] - 10, 20);
        }
        private void waypoint(Ui2D ui, float wx, float wz, float cx, float cy, float co, float si, boolean custom) {
            float[] s = toScreen(wx, wz, cx, cy, co, si);
            float d = (float) Math.hypot(s[0] - cx, s[1] - cy);
            if (d > R - 7) { s[0] = cx + (s[0] - cx) * (R - 7) / d; s[1] = cy + (s[1] - cy) * (R - 7) / d; }
            // the player's own waypoint (set on the map or the phone) has its icon, drawn at its native size; a task's is the gold dot
            if (custom) { icon(ui, "Customwaypoint", Math.round(s[0]) - 8, Math.round(s[1]) - 8, 16); return; }
            ui.disc(s[0], s[1], 7, 0xFF000000);
            ui.disc(s[0], s[1], 5.5f, 0xFFF2D34A);
        }
    }

    // ------------------------------------------------------------------ the full map (the map screen)
    public final class MapView extends Fragment {
        public MapView() { super("city.map"); }
        @Override public float width() { return Math.max(880, Math.min(hud.w - 64, 1600)) - 32; }
        @Override public float height() { return Math.max(500, Math.min(hud.h - 150, 900)) - 76; }
        @Override public void draw(Ui2D ui, float x, float y) {
            float lw = 250, side = Math.min(width() - lw - 20, height());
            float sc = side / (DevCity.CITY1 - DevCity.CITY0 + 120f);
            float ox = x, oy = y;
            float wx0 = DevCity.CITY0 - 60, wz0 = DevCity.CITY0 - 60, span = side / sc;
            // an opaque sheet under the whole view: the world never shows through the map
            ui.rect(x - 16, y - 8, width() + 32, height() + 16, 0xFF0E1013);
            ui.rect(ox, oy, side, side, 0xFF1A1C20);
            ui.rectTex(texture(), ox, oy, side, side, wx0 / S, wz0 / S, (wx0 + span) / S, (wz0 + span) / S, 0xFFFFFFFF);
            ui.border(ox, oy, side, side, 1, 0x40FFFFFF);
            // the same heat areas as the minimap: grey for an investigation, red for heat, red and blue in a pursuit
            boolean chase = city.enforcement.activelyPursued();
            for (var pm : city.enforcement.knownPerimeters())
                zone(ui, chase && pm.type.equals("CONTAINMENT") ? "PURSUIT" : pm.type, ox + (pm.x - wx0) * sc, oy + (pm.z - wz0) * sc, pm.r * sc, 0, 0, 0, now());
            float[] pa = city.enforcement.pursuitArea();
            if (pa != null) zone(ui, "PURSUIT", ox + (pa[0] - wx0) * sc, oy + (pa[1] - wz0) * sc, pa[2] * sc, 0, 0, 0, now());
            String hoverLabel = null;
            for (Object[] b : blips()) {
                float bx = ox + ((float) b[1] - wx0) * sc, by = oy + ((float) b[2] - wz0) * sc;
                if (bx < ox || by < oy || bx > ox + side || by > oy + side) continue;
                icon(ui, (String) b[0], bx - 12, by - 12, 24);
                if (ui.hover(bx - 12, by - 12, 24, 24)) hoverLabel = (String) b[3];
            }
            for (float[] m : city.story.marks()) { float bx = ox + (m[0] - wx0) * sc, by = oy + (m[1] - wz0) * sc; ui.disc(bx, by, 8, 0xFF000000); ui.disc(bx, by, 6, 0xFFF2D34A); }
            float[] wp = city.tasks.waypoint();
            boolean custom = wp == null && city.phone.pin != null;
            if (wp == null) wp = city.phone.pin;
            if (wp != null) {
                float bx = ox + (wp[0] - wx0) * sc, by = oy + (wp[2] - wz0) * sc;
                if (custom) icon(ui, "Customwaypoint", Math.round(bx) - 16, Math.round(by) - 16, 32);
                else { ui.disc(bx, by, 8, 0xFF000000); ui.disc(bx, by, 6, 0xFFF2D34A); }
            }
            float pxs = ox + (g.player.x - wx0) * sc, pzs = oy + (g.player.z - wz0) * sc;
            float ax = (float) -Math.sin(g.player.yaw), ay = (float) -Math.cos(g.player.yaw), bx = -ay, by = ax;
            ui.tri(pxs + ax * 11, pzs + ay * 11, pxs - ax * 7 + bx * 7, pzs - ay * 7 + by * 7, pxs - ax * 7 - bx * 7, pzs - ay * 7 - by * 7, 0xFF000000);
            ui.tri(pxs + ax * 9, pzs + ay * 9, pxs - ax * 5 + bx * 5.5f, pzs - ay * 5 + by * 5.5f, pxs - ax * 5 - bx * 5.5f, pzs - ay * 5 - by * 5.5f, 0xFFF4F4F2);
            // district names over the map, in the location face
            for (int d = 0; d < dark.law.Enforcement.DISTRICTS.length; d++) {
                float[] c = dark.law.Enforcement.districtCentre(d);
                ui.centered(ui.location, dark.law.Enforcement.DISTRICTS[d].toUpperCase(), ox + (c[0] - wx0) * sc, oy + (c[1] - wz0) * sc - 8, 15, 0x90FFFFFF);
            }
            if (hoverLabel != null) ui.text(hoverLabel, ui.mx + 14, ui.my + 8, 14, Style.TEXT);
            // the legend
            float lx = ox + side + 20, ly = oy;
            ui.text(ui.body, "LEGEND", lx, ly, 14, Style.ACCENT); ly += 26;
            java.util.Set<String> seen = new java.util.LinkedHashSet<>();
            for (Object[] b : blips()) {
                String key = b[0] + "|" + b[3];
                if (!seen.add(key)) continue;
                icon(ui, (String) b[0], lx, ly - 2, 22);
                ui.text((String) b[3], lx + 30, ly + 2, 14, Style.TEXT);
                ly += 28;
                if (ly > oy + side - 60) break;
            }
            ui.disc(lx + 11, ly + 9, 6, 0xFFF2D34A); ui.text("Tracked task", lx + 30, ly + 2, 14, Style.TEXT); ly += 28;
            java.util.Set<String> types = new java.util.LinkedHashSet<>();
            for (var pm : city.enforcement.knownPerimeters()) types.add(chase && pm.type.equals("CONTAINMENT") ? "PURSUIT" : zoneKind(pm.type));
            if (pa != null) types.add("PURSUIT");
            for (String ty : types) {
                int col = zoneColour(ty, now());
                ui.disc(lx + 11, ly + 9, 9, (col & 0xFFFFFF) | 0x60000000); ui.ring(lx + 11, ly + 9, 9, 2, col | 0xFF000000);
                ui.text(zoneName(ty), lx + 30, ly + 2, 14, Style.TEXT); ly += 28;
            }
            ui.text(ui.location, dark.law.Enforcement.districtName(dark.law.Enforcement.district(g.player.x, g.player.z)), lx, oy + side - 24, 18, Style.DIM);
        }
    }

    // ------------------------------------------------------------------ police zones on the minimap and the map
    /** The three looks a zone can have: an investigation (grey), heat (red) or an active pursuit (red and blue). */
    static String zoneKind(String type) {
        return switch (type) { case "SCENE", "INVESTIGATION" -> "INVESTIGATION"; case "PURSUIT" -> "PURSUIT"; default -> "HEAT"; };
    }
    /** A zone's colour (rgb): grey while the police investigate, red heat, and red and blue alternating in a pursuit. */
    static int zoneColour(String type, double now) {
        return switch (zoneKind(type)) {
            case "INVESTIGATION" -> 0x9AA0A8;
            case "PURSUIT" -> now * 2.5 % 1 < 0.5 ? 0xE5322B : 0x2F6BFF;
            default -> 0xE03A30;
        };
    }
    static String zoneName(String type) {
        return switch (zoneKind(type)) { case "INVESTIGATION" -> "Police investigating"; case "PURSUIT" -> "Police pursuit"; default -> "Heat"; };
    }

    /**
     * One police zone: the area washed semi-transparent in its colour, stronger towards a crisp edge, so the heat reads at a
     * glance on any part of the map. A pursuit's zone flashes red and blue. With clipR > 0 it is drawn only inside the
     * disc of that radius round (clipX, clipY), as on the minimap.
     */
    static void zone(Ui2D ui, String type, float px, float py, float pr, float clipX, float clipY, float clipR, double now) {
        if (pr < 2) return;
        int rgb = zoneColour(type, now); String kind = zoneKind(type);
        // a light wash inside, stronger towards the rim: overlapping areas (a spree's several) stay readable over the
        // streets instead of adding up to a solid sheet, and the edge of the search still stands out
        int fill = 0x26 << 24 | rgb, band = 0x2C << 24 | rgb, edge = 0xE6 << 24 | rgb, shadow = 0x80 << 24;
        int n = 72;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            float[] o0 = clip(px + (float) Math.cos(a0) * pr, py + (float) Math.sin(a0) * pr, clipX, clipY, clipR);
            float[] o1 = clip(px + (float) Math.cos(a1) * pr, py + (float) Math.sin(a1) * pr, clipX, clipY, clipR);
            float[] c = clip(px, py, clipX, clipY, clipR);
            ui.tri(c[0], c[1], o0[0], o0[1], o1[0], o1[1], fill);
            float ri = pr * 0.8f;
            float[] i0 = clip(px + (float) Math.cos(a0) * ri, py + (float) Math.sin(a0) * ri, clipX, clipY, clipR);
            float[] i1 = clip(px + (float) Math.cos(a1) * ri, py + (float) Math.sin(a1) * ri, clipX, clipY, clipR);
            ui.tri(i0[0], i0[1], o0[0], o0[1], o1[0], o1[1], band);
            ui.tri(i0[0], i0[1], o1[0], o1[1], i1[0], i1[1], band);
        }
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            if (kind.equals("INVESTIGATION") && i % 4 > 1) continue;   // David: dashes while they're lookin', solid when it's hot, red and blue pieces when they're comin'. Works with no color at all
            float x0 = px + (float) Math.cos(a0) * pr, y0 = py + (float) Math.sin(a0) * pr, x1 = px + (float) Math.cos(a1) * pr, y1 = py + (float) Math.sin(a1) * pr;
            if (clipR > 0 && (Math.hypot(x0 - clipX, y0 - clipY) > clipR - 2 || Math.hypot(x1 - clipX, y1 - clipY) > clipR - 2)) continue;
            ui.line(x0 + 1, y0 + 1, x1 + 1, y1 + 1, 3f, shadow);
            ui.line(x0, y0, x1, y1, 2f, kind.equals("PURSUIT") ? 0xE6 << 24 | ((i / 6 & 1) == 0 ? 0xE5322B : 0x2F6BFF) : edge);
        }
    }
    /** A point pulled in to the clip disc's rim when outside it (no clipping when clipR is 0). */
    private static float[] clip(float x, float y, float cx, float cy, float r) {
        if (r <= 0) return new float[]{x, y};
        float dx = x - cx, dy = y - cy, d = (float) Math.hypot(dx, dy);
        return d <= r ? new float[]{x, y} : new float[]{cx + dx * r / d, cy + dy * r / d};
    }
}
