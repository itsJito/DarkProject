package dark;

import dark.item.Guns;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.render.GunModels;
import rpg.ui.Style;

/**
 * Model quality pass: every gun is built bare and fully fitted and measured (it has a body, its parts add to it where
 * the class takes them, a suppressor lengthens it, an optic rises above it, handguns stay smaller than long guns, the
 * three models of a class are told apart by their silhouettes), then the whole catalogue is laid out on contact sheets
 * and the held poses are photographed in the world, side on, for review.
 */
final class CityModelChecks {
    private CityModelChecks() {}

    static void run(CityAcceptance t, City c, Rpg g) {
        t.section("Model quality");
        Map<String, int[]> bare = new LinkedHashMap<>(), kitted = new LinkedHashMap<>();
        Map<String, String> silhouettes = new HashMap<>();
        boolean bodies = true, partsShow = true, suppressorsLonger = true, opticsHigher = true, distinct = true;
        StringBuilder why = new StringBuilder();
        for (Guns.Model m : Guns.MODELS.values()) {
            var b = GunModels.build(Guns.spec(m, Map.of())).vox();
            int[] mb = measure(b);
            bare.put(m.id(), mb);
            if (mb[0] < 40) { bodies = false; why.append(' ').append(m.id()).append(" has ").append(mb[0]).append(" voxels"); }
            Map<String, String> all = kit(m);
            int[] mk = measure(GunModels.build(Guns.spec(m, all)).vox());
            kitted.put(m.id(), mk);
            if (!all.isEmpty() && mk[0] <= mb[0]) { partsShow = false; why.append(' ').append(m.id()).append(" parts invisible"); }
            if (all.containsKey("muzzle")) {
                int[] ms = measure(GunModels.build(Guns.spec(m, Map.of("muzzle", "suppressor"))).vox());
                if (ms[1] <= mb[1]) { suppressorsLonger = false; why.append(' ').append(m.id()).append(" suppressor adds no length"); }
            }
            if (all.containsKey("optic")) {
                int[] mo = measure(GunModels.build(Guns.spec(m, Map.of("optic", all.get("optic")))).vox());
                if (mo[2] <= mb[2] && mo[0] <= mb[0]) { opticsHigher = false; why.append(' ').append(m.id()).append(" optic not visible"); }
            }
            String sil = silhouette(b);
            String clash = silhouettes.put(m.cls().name() + ":" + sil, m.id());
            if (clash != null) { distinct = false; why.append(' ').append(m.id()).append(" looks like ").append(clash); }
        }
        int handMax = 0, longMin = Integer.MAX_VALUE;
        for (Guns.Model m : Guns.MODELS.values()) {
            int len = bare.get(m.id())[1];
            if (m.look().handgun()) handMax = Math.max(handMax, len); else if (m.cls() != Guns.GunClass.SMG) longMin = Math.min(longMin, len);
        }
        t.need("every gun model is built with a full body" + why, bodies);
        t.need("fitted parts show on every model that takes them", partsShow);
        t.need("a suppressor makes the gun longer on every class that takes one", suppressorsLonger);
        t.need("an optic sits visibly on every class that takes one", opticsHigher);
        t.need("the three models in each class have their own silhouettes", distinct);
        t.need("every handgun is shorter than every rifle, shotgun and machine gun (" + handMax + " vs " + longMin + ")", handMax < longMin);

        // the contact sheets: nine classes across, three tiers down; bare, then everything fitted with each finish
        if (t.shots != null) {
            dark.ui.GunstoreScreen screen = new dark.ui.GunstoreScreen(g);
            String[] finishes = {"factory", "silver", "woodland"};
            for (int sheet = 0; sheet < 2; sheet++) {
                final int s = sheet;
                t.shotUi(sheet == 0 ? "city-50a-guns-bare" : "city-50b-guns-fitted", ui -> {
                    int cols = 3, rows = 9;
                    float cw = (t.win.width - 80) / (float) cols, ch = (t.win.height - 110) / (float) rows;
                    ui.text(s == 0 ? "MODEL SHEET - FACTORY GUNS" : "MODEL SHEET - EVERY PART THE CLASS TAKES, ROW FINISHES: FACTORY / SILVER / WOODLAND", 40, 24, 22, Style.TEXT);
                    int i = 0;
                    for (Guns.Model m : Guns.MODELS.values()) {
                        int col = i % 3, row = i / 3;
                        float x = 40 + col * cw, y = 70 + row * ch;
                        Map<String, String> mods = s == 0 ? Map.of() : with(kit(m), "finish", finishes[col]);
                        screen.gunPreview(ui, m, mods, x + 4, y + 2, cw - 8, ch - 6);
                        ui.text(m.name() + "  /  " + m.cls().label, x + 10, y + 6, 12, Style.DIM);
                        i++;
                    }
                });
            }
            // held in the world, side on: a Tier II gun of every class, at rest and aimed
            dark.world.DevCity.Place yardPlace = null;
            for (var pl : dark.world.DevCity.PLACES) if (pl.points.containsKey("yard")) yardPlace = pl;
            float[] p = yardPlace.point("yard");
            t.at(p[0], p[1], p[2], 0);
            ItemStack before = g.player.eq.get(ItemDef.Slot.MAIN);
            int k = 0;
            for (Guns.Model m : Guns.MODELS.values()) {
                if (k++ % 3 != 1) continue;
                g.player.eq.set(ItemDef.Slot.MAIN, new ItemStack(rpg.item.Items.find(m.id()), 1));
                g.player.sheathed = false;
                for (int aim = 0; aim < 2; aim++) {
                    g.controller.in.offDown = aim == 1;
                    var pc = g.controller;
                    pc.camYaw = 0; pc.camPitch = 0; pc.shoulder = 1; g.player.camDist = 3.4f;
                    for (int f = 0; f < 40; f++) t.game.tick(1 / 60f);
                    // the body has turned to the aim; the camera swings round to its right side, framing the figure
                    pc.camYaw = rpg.actor.Actor.wrap(g.player.yaw - (float) (Math.PI / 2)); pc.camPitch = -0.15f; pc.shoulder = 0; g.player.camDist = 2.2f;
                    pc.syncCamera();
                    t.shot("city-51-held-" + m.cls().name().toLowerCase() + (aim == 1 ? "-aimed" : ""));
                }
            }
            g.controller.in.offDown = false;
            g.player.eq.set(ItemDef.Slot.MAIN, before);
            g.player.camDist = 3.4f;
            t.frames(4);
        }
    }

    /** Every part the model's class takes, one per slot. */
    static Map<String, String> kit(Guns.Model m) {
        Map<String, String> mods = new HashMap<>();
        for (String slot : Guns.slots(m)) {
            var parts = Guns.parts(m, slot);
            // the showiest part of each slot: a scope over a dot, a suppressor over a compensator
            Guns.Part pick = parts.get(0);
            for (Guns.Part p : parts) if (p.id().equals("scope") || p.id().equals("suppressor") || p.id().equals("long_barrel") || p.id().equals("ext_mag")) pick = p;
            mods.put(slot, pick.id());
        }
        return mods;
    }
    static Map<String, String> with(Map<String, String> m, String k, String v) { Map<String, String> n = new HashMap<>(m); n.put(k, v); return n; }

    /** Voxel count, length along the barrel (y), height (z) of the filled region. */
    static int[] measure(astratto.voxel.VoxModel v) {
        int n = 0, y0 = Integer.MAX_VALUE, y1 = -1, z0 = Integer.MAX_VALUE, z1 = -1;
        for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) if (v.get(x, y, z) != 0) {
            n++; y0 = Math.min(y0, y); y1 = Math.max(y1, y); z0 = Math.min(z0, z); z1 = Math.max(z1, z);
        }
        return new int[]{n, y1 - y0 + 1, z1 - z0 + 1};
    }
    /** The side silhouette, as a string of filled columns, for telling models apart. */
    static String silhouette(astratto.voxel.VoxModel v) {
        StringBuilder b = new StringBuilder();
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) {
            boolean f = false;
            for (int x = 0; x < v.sx && !f; x++) f = v.get(x, y, z) != 0;
            b.append(f ? '1' : '0');
        }
        return b.toString();
    }
}
