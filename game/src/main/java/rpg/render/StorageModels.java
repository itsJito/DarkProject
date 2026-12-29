package rpg.render;

import java.util.List;
import static rpg.render.Furnishings.*;
import static rpg.render.SmartModels.Leaf;

/** David: four boxes to keep your shit in. Front's -Z, back's up on the wall. state 1 = it's got somethin' in it, and you can see that when it's open. */
public final class StorageModels {
    private StorageModels() {}
    private static final int IRON = 0x2B3036, STEEL = 0x8D979E, OLIVE = 0x56603F, OLIVE_DARK = 0x3C442D, BLUE = 0x3F5A6E, BLUE_DARK = 0x2C4050, SAGE = 0x8FA595, SAGE_DARK = 0x6B8072, HIDE = 0x6A3E22, LINEN = 0xCDBF9F;
    private static Props.Layer paint(Meshes.Boxes b) { return new Props.Layer(b, .46f, .12f, 0); }
    private static Props.Layer shine(Meshes.Boxes b) { return new Props.Layer(b, .24f, .85f, 0); }

    static Props.Layer[] of(String kind, boolean full) {
        return switch (kind) { case "lockbox" -> lockbox(full); case "footlocker" -> footlocker(full); case "trunk" -> trunk(full); case "cabinet" -> cabinet(full); default -> null; };
    }
    static List<Leaf> leaves(String kind) {
        return switch (kind) {
            case "lockbox" -> List.of(new Leaf("lockbox", 0, .72f, .31f, 0, 1.4f, StorageModels::lockboxLid));
            case "footlocker" -> List.of(new Leaf("footlocker", 0, .37f, .46f, 0, 1.4f, StorageModels::footlockerLid));
            case "trunk" -> List.of(new Leaf("trunk", 0, .5f, .47f, 0, 1.32f, StorageModels::trunkLid));
            case "cabinet" -> List.of(new Leaf("cabinet:l", -.45f, 0, -.07f, 1, 1.85f, () -> cabinetLeaf(1)), new Leaf("cabinet:r", .45f, 0, -.07f, -1, 1.85f, () -> cabinetLeaf(-1)));
            default -> List.of();
        };
    }
    /** Four walls and a floor with nothin' inside, so the lid's got somethin' to open. */
    private static void tub(Meshes.Boxes b, float z, float y0, float w, float h, float d, float t, int col) {
        for (int s : new int[]{-1, 1}) { b.rgb(s * (w / 2 - t / 2), y0 + h / 2, z, t, h, d, col); b.rgb(0, y0 + h / 2, z + s * (d / 2 - t / 2), w - 2 * t, h, t, shade(col, s < 0 ? 1.06f : .9f)); }
        b.rgb(0, y0 + t / 2, z, w - 2 * t, t, d - 2 * t, shade(col, .8f));
    }

    // ------------------------------------------------------------------ lockbox, up on a lil' stand so you ain't crawlin' for it
    private static Props.Layer[] lockbox(boolean full) {
        Meshes.Boxes w = new Meshes.Boxes(), p = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes(); float z = .14f;
        for (int s : new int[]{-1, 1}) for (int q : new int[]{-1, 1}) w.rgb(s * .25f, .24f, z + q * .18f, .045f, .48f, .045f, WALNUT_DARK);
        w.rgb(0, .5f, z, .62f, .04f, .48f, WALNUT); w.rgb(0, .45f, z - .19f, .5f, .06f, .025f, WALNUT_DARK); w.rgb(0, .16f, z, .5f, .025f, .36f, WALNUT);
        for (int i = 0; i < 4; i++) c.rgb(-.16f + i * .012f, .185f + i * .036f, z, .24f - i * .012f, .034f, .3f - i * .02f, new int[]{0x8C3F38, 0x34465A, 0xB99058, 0x47604A}[i]);
        tub(p, z, .52f, .44f, .2f, .34f, .016f, BLUE);
        for (int s : new int[]{-1, 1}) for (int q : new int[]{-1, 1}) m.rgb(s * .213f, .62f, z + q * .163f, .022f, .2f, .022f, STEEL);
        m.rgb(0, .665f, z - .176f, .07f, .08f, .012f, STEEL); m.rgb(0, .66f, z - .184f, .012f, .034f, .006f, IRON);
        c.rgb(0, .54f, z, .4f, .006f, .3f, 0x5A2730);
        if (full) { c.rgb(-.09f, .57f, z + .02f, .16f, .05f, .2f, 0xE8E2CE); c.rgb(-.09f, .6f, z + .02f, .165f, .008f, .03f, 0xA8322C); c.rgb(.1f, .58f, z - .04f, .12f, .07f, .1f, 0x34465A); m.rgb(.1f, .575f, z + .09f, .1f, .05f, .07f, GILT); }
        return new Props.Layer[]{wood(w), paint(p), shine(m), cloth(c)};
    }
    private static Props.Layer[] lockboxLid() {
        Meshes.Boxes p = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes();
        p.rgb(0, .022f, -.17f, .45f, .044f, .35f, BLUE); p.rgb(0, .047f, -.17f, .39f, .008f, .29f, shade(BLUE, 1.14f)); c.rgb(0, -.002f, -.17f, .4f, .006f, .3f, 0x5A2730);
        for (int s : new int[]{-1, 1}) m.rgb(s * .075f, .062f, -.17f, .016f, .03f, .02f, STEEL);
        m.rgb(0, .08f, -.17f, .17f, .016f, .022f, STEEL); m.rgb(0, .012f, -.349f, .05f, .05f, .01f, STEEL);
        return new Props.Layer[]{paint(p), shine(m), cloth(c)};
    }

    // ------------------------------------------------------------------ footlocker
    private static Props.Layer[] footlocker(boolean full) {
        Meshes.Boxes p = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes(); float z = .23f, w = .88f, d = .46f, h = .33f;
        tub(p, z, .04f, w, h, d, .022f, OLIVE);
        for (int s : new int[]{-1, 1}) p.rgb(s * .3f, .02f, z, .06f, .04f, d - .06f, OLIVE_DARK);
        for (int s : new int[]{-1, 1}) for (int q : new int[]{-1, 1}) { m.rgb(s * (w / 2 - .012f), .04f + h / 2, z + q * (d / 2 - .012f), .034f, h, .034f, STEEL); m.rgb(s * (w / 2 - .04f), .062f, z + q * (d / 2 - .03f), .09f, .05f, .07f, STEEL); }
        for (int q : new int[]{-1, 1}) m.rgb(0, .052f, z + q * (d / 2 + .001f), w - .1f, .02f, .008f, STEEL);
        for (int s : new int[]{-1, 1}) { m.rgb(s * .25f, .315f, z - d / 2 - .008f, .06f, .075f, .014f, STEEL); m.rgb(s * .25f, .3f, z - d / 2 - .018f, .034f, .05f, .012f, IRON); m.rgb(s * (w / 2 + .012f), .24f, z, .02f, .024f, .15f, IRON); for (int q : new int[]{-1, 1}) m.rgb(s * (w / 2 + .006f), .25f, z + q * .075f, .016f, .05f, .03f, STEEL); }
        m.rgb(0, .325f, z - d / 2 - .01f, .075f, .085f, .016f, BRASS); m.rgb(0, .315f, z - d / 2 - .02f, .014f, .03f, .006f, IRON);
        for (int i = 0; i < 5; i++) c.rgb(-.13f + i * .03f, .17f, z - d / 2 - .002f, .018f, .05f, .003f, LINEN);
        c.rgb(0, .07f, z, w - .05f, .012f, d - .05f, shade(OLIVE, .62f));
        if (full) { c.rgb(-.24f, .15f, z, .3f, .15f, .34f, 0x34465A); c.rgb(-.24f, .235f, z, .29f, .03f, .33f, 0xD8D0BC); c.rgb(.08f, .13f, z + .04f, .26f, .11f, .26f, 0x8C3F38); c.rgb(.3f, .16f, z - .02f, .14f, .16f, .3f, 0xB08A5A); m.rgb(.09f, .21f, z - .11f, .2f, .05f, .07f, STEEL); }
        return new Props.Layer[]{paint(p), shine(m), cloth(c)};
    }
    private static Props.Layer[] footlockerLid() {
        Meshes.Boxes p = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes(); float w = .9f, d = .48f;
        p.rgb(0, .035f, -.23f, w, .07f, d, OLIVE); p.rgb(0, .073f, -.23f, w - .09f, .008f, d - .09f, shade(OLIVE, 1.12f)); c.rgb(0, -.003f, -.23f, w - .05f, .006f, d - .05f, shade(OLIVE, .62f));
        for (int s : new int[]{-1, 1}) { m.rgb(s * (w / 2 - .02f), .037f, -.23f, .046f, .078f, d + .006f, STEEL); m.rgb(s * .25f, .02f, -.474f, .05f, .04f, .012f, STEEL); p.rgb(s * .2f, .08f, -.23f, .03f, .012f, d - .02f, OLIVE_DARK); }
        for (int i = 0; i < 3; i++) c.rgb(-.05f + i * .05f, .079f, -.23f, .03f, .004f, .1f, LINEN);
        m.rgb(0, .01f, -.474f, .06f, .04f, .012f, BRASS);
        return new Props.Layer[]{paint(p), shine(m), cloth(c)};
    }

    // ------------------------------------------------------------------ trunk
    private static Props.Layer[] trunk(boolean full) {
        Meshes.Boxes wd = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes(); float z = .19f, w = .94f, d = .56f, h = .44f, y = .06f;
        tub(wd, z, y, w, h, d, .03f, OAK);
        for (int k = 1; k < 4; k++) for (int q : new int[]{-1, 1}) wd.rgb(0, y + k * h / 4, z + q * (d / 2 + .001f), w - .02f, .008f, .004f, shade(OAK, .55f));
        for (int q : new int[]{-1, 1}) { wd.rgb(0, y + .025f, z + q * (d / 2 + .004f), w + .012f, .05f, .012f, WALNUT_DARK); wd.rgb(0, y + h - .02f, z + q * (d / 2 + .004f), w + .012f, .04f, .012f, WALNUT_DARK); for (int s : new int[]{-1, 1}) wd.rgb(s * (w / 2 - .09f), .03f, z + q * (d / 2 - .07f), .1f, .06f, .09f, WALNUT_DARK); }
        for (int s : new int[]{-1, 1}) { wd.rgb(s * (w / 2 + .004f), y + h - .02f, z, .012f, .04f, d, WALNUT_DARK); c.rgb(s * .28f, y + h / 2, z - d / 2 - .012f, .07f, h, .012f, HIDE); m.rgb(s * .28f, y + h * .62f, z - d / 2 - .022f, .085f, .06f, .01f, BRASS); c.rgb(s * .28f, y + h * .62f, z - d / 2 - .026f, .05f, .03f, .008f, shade(HIDE, .7f));
            c.rgb(s * (w / 2 + .022f), y + h * .6f, z, .022f, .035f, .18f, HIDE); for (int q : new int[]{-1, 1}) { m.rgb(s * (w / 2 + .014f), y + h * .62f, z + q * .1f, .024f, .055f, .035f, BRASS); m.rgb(s * (w / 2 - .02f), y + .05f, z + q * (d / 2 - .02f), .062f, .1f, .062f, BRASS); } }
        m.rgb(0, y + h - .07f, z - d / 2 - .014f, .11f, .13f, .016f, BRASS); m.rgb(0, y + h - .085f, z - d / 2 - .024f, .016f, .036f, .006f, IRON);
        c.rgb(0, y + .036f, z, w - .07f, .012f, d - .07f, 0x7D2F2A);
        if (full) { c.rgb(-.25f, y + .2f, z, .34f, .3f, .42f, 0x7F98A8); c.rgb(-.25f, y + .36f, z, .33f, .03f, .41f, 0xE3DCCB); c.rgb(.13f, y + .16f, z + .05f, .34f, .22f, .32f, 0xB08A5A); c.rgb(.13f, y + .275f, z + .05f, .05f, .008f, .32f, 0xD9CBA8); c.rgb(.36f, y + .2f, z - .06f, .1f, .3f, .28f, 0x47604A); m.rgb(.12f, y + .32f, z + .02f, .16f, .08f, .11f, GILT); }
        return new Props.Layer[]{wood(wd), metal(m), cloth(c)};
    }
    private static Props.Layer[] trunkLid() {
        Meshes.Boxes wd = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes(); float w = .95f, d = .57f, z = -.28f;
        float[] rise = {.05f, .09f, .115f, .13f}, deep = {1, .86f, .66f, .42f};
        for (int i = 0; i < 4; i++) { float lo = i == 0 ? 0 : rise[i - 1], t = rise[i] - lo; wd.rgb(0, lo + t / 2, z, w - i * .002f, t, d * deep[i], shade(OAK, 1 + i * .05f)); for (int s : new int[]{-1, 1}) { c.rgb(s * .28f, lo + t / 2 + .006f, z, .07f, t + .004f, d * deep[i] + .02f, HIDE); m.rgb(s * (w / 2 - .012f), lo + t / 2 + .003f, z, .036f, t, d * deep[i] + .012f, BRASS); } }
        wd.rgb(0, .02f, z - d / 2 - .002f, w + .01f, .04f, .014f, WALNUT_DARK); m.rgb(0, .01f, z - d / 2 - .012f, .07f, .07f, .014f, BRASS);
        c.rgb(0, -.003f, z, w - .07f, .006f, d - .07f, 0x7D2F2A);
        return new Props.Layer[]{wood(wd), metal(m), cloth(c)};
    }

    // ------------------------------------------------------------------ cabinet, two metres of it
    private static Props.Layer[] cabinet(boolean full) {
        Meshes.Boxes p = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes(); float w = .94f, h = 1.88f, d = .54f, z = .2f;
        for (int s : new int[]{-1, 1}) p.rgb(s * (w / 2 - .012f), h / 2 + .03f, z, .024f, h - .06f, d, SAGE);
        p.rgb(0, h - .015f, z, w + .01f, .03f, d + .02f, SAGE_DARK); p.rgb(0, .09f, z, w - .02f, .03f, d, SAGE); p.rgb(0, .04f, z + .02f, w - .06f, .08f, d - .06f, IRON); p.rgb(0, h / 2 + .03f, z + d / 2 - .01f, w - .04f, h - .08f, .02f, shade(SAGE, .74f));
        float[] shelf = {.105f, .53f, .95f, 1.37f}; for (int i = 1; i < 4; i++) { p.rgb(0, shelf[i], z + .01f, w - .05f, .02f, d - .05f, shade(SAGE, 1.1f)); m.rgb(0, shelf[i], z - d / 2 + .03f, w - .05f, .03f, .012f, STEEL); }
        if (full) {
            c.rgb(-.2f, .27f, z, .42f, .3f, .38f, 0xB08A5A); c.rgb(-.2f, .423f, z, .06f, .006f, .38f, 0xD9CBA8); c.rgb(.24f, .22f, z, .3f, .2f, .34f, 0x34465A);
            for (int i = 0; i < 4; i++) c.rgb(-.22f, .575f + i * .07f, z, .36f, .064f, .34f, new int[]{0x7F98A8, 0xE3DCCB, 0x8C3F38, 0xD8D0BC}[i]);
            c.rgb(.22f, .65f, z, .34f, .22f, .36f, 0xC09A66); for (int i = 0; i < 3; i++) m.rgb(-.3f + i * .15f, 1.04f, z - .06f, .11f, .15f, .11f, new int[]{0xA8322C, 0x5C6140, 0x3C678C}[i]);
            c.rgb(.26f, 1.06f, z, .28f, .2f, .3f, 0x47604A); c.rgb(-.16f, 1.5f, z, .46f, .24f, .36f, 0x8A6B46); c.rgb(.27f, 1.44f, z, .26f, .12f, .32f, 0x2B2B30);
        }
        return new Props.Layer[]{paint(p), shine(m), cloth(c)};
    }
    private static Props.Layer[] cabinetLeaf(int run) {
        Meshes.Boxes p = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes(); float w = .446f, h = 1.74f, mid = .975f, x = run * w / 2;
        p.rgb(x, mid, 0, w, h, .022f, SAGE); p.rgb(x, mid, -.013f, w - .07f, h - .08f, .006f, shade(SAGE, 1.1f)); p.rgb(x, mid, -.017f, w - .1f, h - .11f, .005f, SAGE);
        for (int g : new int[]{0, 1}) for (int i = 0; i < 5; i++) { float y = g == 0 ? mid + h / 2 - .15f - i * .032f : mid - h / 2 + .15f + i * .032f; p.rgb(x, y, -.022f, w * .5f, .01f, .01f, IRON); p.rgb(x, y + .011f, -.025f, w * .5f, .01f, .012f, shade(SAGE, 1.16f)); }
        if (run > 0) { m.rgb(w - .055f, mid, -.026f, .05f, .2f, .016f, STEEL); m.rgb(w - .055f, mid + .02f, -.046f, .018f, .13f, .026f, IRON); m.rgb(w - .055f, mid - .075f, -.038f, .024f, .024f, .01f, BRASS); c.rgb(x, mid + .42f, -.022f, .18f, .08f, .006f, 0xE9E4D2); c.rgb(x, mid + .425f, -.026f, .13f, .012f, .003f, IRON); }
        for (float y : new float[]{mid - .66f, mid, mid + .66f}) m.rgb(0, y, 0, .02f, .1f, .032f, STEEL);
        return new Props.Layer[]{paint(p), shine(m), cloth(c)};
    }
}
