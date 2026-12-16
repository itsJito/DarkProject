package rpg;

/** (DarkProject) The window loop's drawing and screenshots, for the DevCity acceptance run (dark.CityAcceptance). */
public final class MainAccess {
    private MainAccess() {}
    public static void pause(astratto.platform.Window win, Rpg g) { g.ui.dialog(Main.menu(win, g)); g.ui.sound("pausemenu_open", 0.6f); }
    public static void drawGame(Rpg g, rpg.render.Gfx gfx, rpg.ui.Ui2D ui, rpg.ui.Hud hud, int w, int h, float dt) { Main.drawGame(g, gfx, ui, hud, w, h, dt, false); }
    public static void shot(rpg.render.Gfx gfx, int w, int h, java.io.File out) { Main.shot(gfx, w, h, out); }
}
