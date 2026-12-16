package rpg.ui;

/**
 * (DarkProject) A full-screen interface opened over the world (a shop's screen, the wardrobe): it draws itself across the
 * whole view, takes the mouse and keyboard while open, and closes on Escape unless it has something to step back from.
 */
public interface Screen {
    /** Draws the screen over the whole view (w x h); dt is the interface's frame time. */
    void draw(Ui2D ui, int w, int h, float dt);
    /** Escape: true if the screen stepped back by itself (closed a sub-panel); false lets it close. */
    default boolean escape() { return false; }
    /** Whether it should close by itself now (its shopkeeper gone, the player moved away). */
    default boolean closed() { return false; }
    /**
     * Directional keyboard navigation while the screen is open (arrow keys, Confirm, Back): true if the screen used the
     * keys (they then go nowhere else). The default ignores them.
     */
    default boolean nav(int dx, int dy, boolean confirm, boolean back) { return false; }
    /** Whether the world's HUD should hide while this screen is open (a camera viewfinder). */
    default boolean hidesWorldHud() { return false; }
    /** A world-active screen (a live camera, a call in progress): the world keeps its own time and the body moves and looks. */
    default boolean worldActive() { return false; }
    /** Called once as it closes (however it closes): undo any preview. */
    default void onClose() {}
}
