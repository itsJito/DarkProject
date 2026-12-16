package dark.law;

import dark.world.DevCity;
import rpg.Rpg;

/**
 * Custody places (GDD 6.4). County Jail: the DevCity Police Department's cell block (it also holds the DevTown
 * department's prisoners) - three barred cells along the west wall, the common area with the mess table, the guard's post,
 * the maintenance hatch. State Prison: the DevTown compound - four cells behind bars, the mess, the workshop and the laundry
 * cart by the loading door. Each keeps a prisoner inside the block and moves them back if they turn up where they should not.
 */
public final class Custody {
    private Custody() {}

    /** The inherited jail record for a department (both departments' prisoners use the DevCity station's cells). */
    public static rpg.world.Jails.Cell cell(String jurisdiction) {
        if (!DevCity.CITY.equals(jurisdiction) && !DevCity.TOWN.equals(jurisdiction)) return null;
        return cellAt(1);
    }
    /** One of the jail's cells as the inherited jail record: its walls, gate, bunk and the release point. */
    public static rpg.world.Jails.Cell cellAt(int i) {
        var p = DevCity.placeOrNull("police");
        if (p == null) return null;
        float[] c = p.point("cell" + i), gate = p.point("cellGate" + i), rel = p.point("release");
        int wallX = p.x0 + 1, z = (int) Math.floor(c[2]) - 2;
        return new rpg.world.Jails.Cell(DevCity.CITY, wallX, (int) Math.floor(gate[2]), wallX + 3, z + 3, (int) Math.floor(gate[0]), c[0], c[2], rel[0], rel[2],
                new rpg.world.Places.Piece("SLAB", wallX, z, wallX + 1, z, 1, 2, 0L), DevCity.FLOOR, new int[]{wallX, z, wallX + 4, z + 3});
    }
    /** Puts the prisoner into a cell of their facility (standing, facing its bars). */
    public static void placeInCell(Rpg g, CityLaw law, int i) {
        boolean prison = law.facility.equals("prison");
        var p = DevCity.place(prison ? "prison" : "police");
        float[] c = p.point("cell" + Math.max(1, Math.min(prison ? 4 : 3, i)));
        g.teleport(g.player, c[0], DevCity.FLOOR, c[2]);
        g.controller.snapTo((float) (prison ? Math.PI : -Math.PI / 2));
    }
    /** Where a prisoner may be: the jail's block (cells and common area), or the prison's block beyond its intake. */
    public static boolean inside(CityLaw law, float x, float z) {
        if (law.facility.equals("prison")) {
            var p = DevCity.placeOrNull("prison");
            return p != null && p.inside(x, z) && x > p.x0 + 9.5f;
        }
        return inBlock(x, z) || DevCity.place("police").inside(x, z);
    }
    /** The jail's cells and the common area, west of the cell block's wall. */
    public static boolean inBlock(float x, float z) {
        var p = DevCity.placeOrNull("police");
        if (p == null) return false;
        float[] guard = p.point("guard");
        return x > p.x0 && x < guard[0] + 1.5f && z > p.z0 && z < p.z1 + 1;
    }
}
