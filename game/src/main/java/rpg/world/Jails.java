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
        /** Includes the doorway and walls, with a small tolerance for body contact. */
        public boolean contains(float px, float py, float pz) {
            if (!Float.isFinite(px) || !Float.isFinite(py) || !Float.isFinite(pz) || py < floorY - 0.5f || py > floorY + 3) return false;
            // (0.4.4) a cell with its own box {x0, z0, x1, z1}, whichever way it faces
            if (box != null) return px >= box[0] - 0.25f && px <= box[2] + 1.25f && pz >= box[1] - 0.25f && pz <= box[3] + 1.25f;
            return px >= wallX - 0.25f && px <= endX + 1.25f && pz >= Math.min(frontZ, backZ) - 0.25f && pz <= Math.max(frontZ, backZ) + 1.25f;
        }
    }
    /** The cell a jurisdiction books its prisoners into (the police station's holding cells). */
    public static Cell forJurisdiction(String jurisdiction) {
        return jurisdiction == null ? null : dark.law.Custody.cell(jurisdiction);
    }
}
