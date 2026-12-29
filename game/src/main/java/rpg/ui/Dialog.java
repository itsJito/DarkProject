package rpg.ui;

import java.util.ArrayList;
import java.util.List;

/** A dialogue box in the chat area (OSRS-style): who speaks, what they say, and the replies on offer. */
public final class Dialog {
    public record Choice(String label, Runnable action, boolean closes) {}

    public final String speaker, text;
    public final List<Choice> choices = new ArrayList<>();
    /** The NPC spoken to (0 none): the box closes if they die or the player walks off. */
    public long npc;
    public rpg.ai.Npc.EmploymentState employment;
    /** The game menu uses the pause presentation while retaining ordinary numbered-choice handling. */
    public boolean pauseMenu;
    /** Somebody arguin' about a price. Draws itself. */
    public dark.ui.HaggleBoard haggle;
    /** Spoken in a standoff (the police halting someone wanted): the speaker is squared up to the player, not free to chat, and the replies still stand. */
    public boolean standoff;
    /** An encounter's own words: once answered, the speaker's everyday talk is not opened after it. */
    public boolean event;
    /**
     * what a box closed without a reply
     * means - Escape, or walking off: a halting officer's fine put off is that answer, not a question left hanging.
     */
    public Runnable dismissed;
    /** Small print for the card: label, value. Nobody says this part out loud. */
    public String[][] sheet = {};
    public int focusedChoice, choiceOffset, textOffset;
    /** An item held out to the player (gamefixes): the box becomes the offer card, Accept or Decline. */
    public rpg.item.ItemStack offer;

    public Dialog(String speaker, String text) { this.speaker = speaker; this.text = text; }
    /**
     * Whether a reply can still be given (gamefixes: paying a guard who had halted you did nothing): an NPC's box stands
     * while they can talk and their work has not changed under it; a halting officer is in a fight stance and cannot
     * chat, but the replies to his challenge stand while he lives.
     */
    public boolean stands(rpg.Rpg g) {
        if (!(g.actor(npc) instanceof rpg.ai.Npc speaker)) return true;
        // an encounter's question is put from where its speaker stands (a highwayman calling from the road): it stands
        // while both live and are in earshot
        if (event) return g.player.alive && speaker.alive && speaker.distTo(g.player) < 30;
        // a conversation lasts while the two are within speaking distance: a few steps, and on the same level
        if(!g.player.alive || !speaker.alive || !speaker.loaded || speaker.distTo(g.player)>4.5f || Math.abs(speaker.y-g.player.y)>2.2f
                || !g.vox.sight(g.player.x,g.player.eyeY(),g.player.z,speaker.x,speaker.eyeY(),speaker.z))return false;
        return standoff || speaker.canTalk(g) && !speaker.shunning(g, g.player) && (employment == null || employment == speaker.employmentState());
    }
    public Dialog closeChoice(String label,Runnable action) { choices.add(new Choice(label,action,true));return this; }
    public Dialog choice(String label, Runnable action) { choices.add(new Choice(label, action, false)); return this; }
}
