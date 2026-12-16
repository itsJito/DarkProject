package dark;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Splitting the acceptance run across several JVMs (CITY_SHARD=k/N, run by tools/city-shards.sh). Each block's cost is
 * the wall time the last timed run measured (build/logs/section-times.tsv); the blocks go longest first to whichever
 * shard has the least so far, so the shards finish together. With no timings yet every block counts the same.
 */
final class Shards {
    private Shards() {}

    /** The blocks shard k of N runs (k from 1). */
    static Set<String> assign(String spec, List<String> blocks) {
        String[] kn = spec.trim().split("/");
        int k = Integer.parseInt(kn[0]), n = Integer.parseInt(kn[1]);
        if (n < 1 || k < 1 || k > n) throw new IllegalArgumentException("CITY_SHARD is k/N with 1 <= k <= N: " + spec);
        Map<String, Double> cost = costs();
        List<String> order = new ArrayList<>(blocks);
        order.sort((a, b) -> Double.compare(cost.getOrDefault(b, 1.0), cost.getOrDefault(a, 1.0)));
        double[] load = new double[n];
        Set<String> mine = new LinkedHashSet<>();
        for (String b : order) {
            int least = 0;
            for (int i = 1; i < n; i++) if (load[i] < load[least]) least = i;
            load[least] += cost.getOrDefault(b, 1.0);
            if (least == k - 1) mine.add(b);
        }
        System.out.printf("    (shard) %d/%d runs %s (%.0f s of %.0f s measured)%n", k, n, mine, load[k - 1], java.util.Arrays.stream(load).sum());
        return mine;
    }

    /** Wall seconds per block from the last timed run (block is the table's last column). */
    static Map<String, Double> costs() {
        Map<String, Double> m = new HashMap<>();
        Path p = Path.of("build/logs/section-times.tsv");
        if (!Files.exists(p)) return m;
        try {
            for (String line : Files.readAllLines(p)) {
                String[] f = line.split("\t");
                if (f.length < 6 || f[0].equals("method")) continue;
                m.merge(f[5], Double.parseDouble(f[2]), Double::sum);
            }
        } catch (Exception e) { System.out.println("    (shard) timings unreadable: " + e.getMessage()); }
        return m;
    }
}
