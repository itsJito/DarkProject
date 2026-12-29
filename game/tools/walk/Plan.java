import dark.world.DevCity; import rpg.world.Blocks; import java.nio.file.*; import java.util.*;
/** Hoodie: everything somebody could walk into on the map, one "x z" a line, for tools/walk.py. '~' is water. */
public class Plan { public static void main(String[] a) throws Exception {
    byte[] c = DevCity.cells(); int S = DevCity.S, H = DevCity.H, F = DevCity.FLOOR; var out = new StringBuilder();
    for (int x = 0; x < S; x++) for (int z = 0; z < S; z++) { int i = (x * S + z) * H; if (c[i + F] != 0 || c[i + F + 1] != 0) out.append(x).append(' ').append(z).append('\n'); else if ((c[i + F - 1] & 255) == Blocks.WATER) out.append(x).append(' ').append(z).append(" ~\n"); }
    for (int[] l : DevCity.LAMPS) out.append(l[0]).append(' ').append(l[1]).append('\n'); Files.writeString(Path.of(a[0]), out);
} }
