package rpg.world;

/** Physical holding cells inside the police stations; sentence rules live in Law. */
public final class Jails {
    private Jails() { }
    public record Cell(String jurisdiction, int wallX, int frontZ, int endX, int backZ,
                       int gateX, float x, float z, float releaseX, float releaseZ, Places.Piece slab, int floorY, int[] box) {
        /** A cell on the street floor, its box from its walls. */
        public Cell(String jurisdiction, int wallX, int frontZ, int endX, int backZ, int gateX, float x, float z, float releaseX, float releaseZ, Places.Piece slab) {
            this(jurisdiction, wallX, frontZ, endX, backZ, gateX, x, z, releaseX, releaseZ, slab, Places.FLOOR, null);
        }
    }
    /** The cell a jurisdiction books its prisoners into (the police station's holding cells). */
    public static Cell forJurisdiction(String jurisdiction) {
        return jurisdiction == null ? null : dark.law.Custody.cell(jurisdiction);
    }
}
