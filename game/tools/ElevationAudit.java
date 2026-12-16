package rpg.render;

import dark.world.BuildingFace;
import dark.world.DevCity;
import java.util.HashSet;

/** Run against the same packaged classes as the visual tour. */
public final class ElevationAudit {
    private static int boxes;

    private static void check(String id, Meshes.Boxes parts) {
        for (float[] part : parts.list) {
            for (float value : part) if (!Float.isFinite(value)) throw new AssertionError(id);
            for (int i = 3; i <= 5; i++) if (part[i] <= 0) throw new AssertionError(id + " dimension " + i);
            boxes++;
        }
    }

    public static void main(String[] args) {
        DevCity.cells();
        var keys = new HashSet<String>();
        for (BuildingFace f : DevCity.FACADES) {
            if (!keys.add(f.key())) throw new AssertionError(f.key());
            if (Math.abs(Math.cos(f.yaw()) - f.dx()) > 1e-6 ||
                Math.abs(Math.sin(f.yaw()) + f.dz()) > 1e-6) throw new AssertionError("orientation " + f);
            var layers = Architecture.build(f);
            if (layers[0].boxes().list.isEmpty()) throw new AssertionError("empty " + f);
            for (var layer : layers) check(f.key(), layer.boxes());
        }
        if (keys.isEmpty() || keys.size() % 4 != 0) throw new AssertionError("incomplete city");
        System.out.println(keys.size() + " elevations, " + boxes + " architectural parts");
        for (boolean day : new boolean[]{false, true})
            for (var layer : Props.streetFixture(day)) check("street light", layer.boxes());
        for (var layer : Props.fences(0, 0, 0, 2,
                (x,y,z) -> x == 5 && z == 5 && y >= 0 && y <= 3 ? y == 3 ? 4 : 3 : 0))
            if (!layer.boxes().list.isEmpty()) throw new AssertionError("duplicate rails on lamp");
        for (var layer : Props.retailShelves(4, 1, 2, 17)) {
            check("retail", layer.boxes());
            for (float[] b : layer.boxes().list) {
                if (Math.abs(b[0]) + b[3]/2 > 2 || Math.abs(b[2]) + b[5]/2 > 0.5f)
                    throw new AssertionError("shelf exceeds floor plan");
            }
        }
        boxes = 0;
        for (boolean female : new boolean[]{false,true}) {
            for (boolean glasses : new boolean[]{false,true}) check("face", Meshes.features(female,glasses));
            for (int i = 0; i < 16; i++) {
                check("hair " + i, HairMeshes.head(female,i));
                check("length " + i, HairMeshes.hang(female,i));
                check("cap " + i, HairMeshes.underCap(i));
                if (!female) check("beard " + i, HairMeshes.beard(i));
            }
        }
        System.out.println(boxes + " facial and hair parts checked");
    }
}
