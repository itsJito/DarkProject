package dark.law;

import dark.world.CityFixtures;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.objects.Door;

/**
 * The cell block's daily routine (GDD 6.4: guards, common space, a separate prison routine). The cell doors are the
 * facility's, not the prisoner's: from unlock in the morning until lights-out they stand open, so an inmate can walk to
 * the mess, the workshop, the bunk, the other inmates - and to the facility's designed way out. At lights-out the guards
 * call everyone in; an inmate still out after the grace period is walked back to their cell, and the doors lock until
 * morning. With no player held, a facility's doors stay shut and locked as built.
 */
public final class CellBlock {
    /** Lights-out and morning unlock, in hours of the world clock. */
    public static final double LIGHTS_OUT = 23, UNLOCK = 6;
    /** Seconds of active play an inmate has to get back to their cell once lights-out is called. */
    public static final float GRACE = 25;

    private final Rpg g;
    private final CityLaw law;
    /** The state the doors were last set to (null until the first update), and the call-in countdown (-1 when none). */
    private Boolean locked;
    private float callIn = -1;

    CellBlock(Rpg g, CityLaw law) { this.g = g; this.law = law; }

    public static boolean lightsOut(double hour) { return hour >= LIGHTS_OUT || hour < UNLOCK; }
    public boolean lightsOut() { return lightsOut(g.state.hourOfDay()); }
    /** Hours of the world clock until the cell doors next open. */
    public double hoursToUnlock() { double h = g.state.hourOfDay(); return h < UNLOCK ? UNLOCK - h : 24 - h + UNLOCK; }

    void update(float dt) {
        boolean held = law.state == CityLaw.State.INCARCERATED;
        String place = law.facility.equals("prison") ? "prison" : "police";
        boolean lock = !held || lightsOut();
        if (held && lock && locked != null && !locked && callIn < 0) {
            callIn = GRACE;
            Npc guard = guard();
            if (guard != null && g.ai != null) g.ai.say(guard, "Lights out! Everyone back in their cells.");
            law.city.notices.post("Lights out. Get back to your cell.");
        }
        if (callIn >= 0) {
            if (!held) callIn = -1;
            else if (inOwnCell()) callIn = -1;
            else if ((callIn -= dt) <= 0) { callIn = -1; Custody.placeInCell(g, law, law.cell); law.city.notices.post("The guard walks you back to your cell."); }
            if (callIn >= 0) return;   // the doors stay open until everyone is in
        }
        if (locked != null && locked == lock) return;
        boolean opened = locked != null && locked && !lock;
        locked = lock;
        int cells = place.equals("prison") ? 4 : 3;
        for (String p : new String[]{"police", "prison"})
            for (int i = 1; i <= (p.equals("prison") ? 4 : 3); i++) {
                Door d = CityFixtures.DOORS.get(p + "/Cell " + i + " door");
                if (d == null) continue;
                boolean open = held && !lock && p.equals(place) && i <= cells;
                if (!open && npcHeld(p, i)) continue;   // an NPC prisoner's door is the inherited jail's business
                d.relock = false; d.autoOpened = false;
                d.setLocked(g, !open);
                if (open) d.setOpen(g, true, g.player, g.state.newRequestId());
                else { d.open = false; d.apply(g); }
            }
        if (opened && held) law.city.notices.post("The cell doors are open.");
    }

    /** Re-reads the doors next update (after a load, a booking or a release). */
    void refresh() { locked = null; callIn = -1; }

    boolean inOwnCell() {
        var p = DevCity.place(law.facility.equals("prison") ? "prison" : "police");
        float[] c = p.point("cell" + law.cell);
        return Math.abs(g.player.x - c[0]) < 2.2f && Math.abs(g.player.z - c[2]) < 2.2f;
    }
    private boolean npcHeld(String place, int cell) { return law.city.arrests.npcHeld(place, cell); }
    private Npc guard() {
        var place = law.facilityPlace();
        for (Npc n : g.npcs) if (n.alive && (n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN) && place.inside(n.x, n.z)) return n;
        return null;
    }
}
