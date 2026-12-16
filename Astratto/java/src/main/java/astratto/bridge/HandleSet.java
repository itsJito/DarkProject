package astratto.bridge;

/**
 * A set of engine handles, open-addressed and with the keys' bits mixed before they pick a slot. A handle's index and
 * generation sit in its high and low halves, and {@code Long.hashCode} folds those onto each other: a {@code HashSet<Long>}
 * of them put many in one bucket and degraded to tree searches, on every read of a world's blocks (WorldView checks its
 * world is still held each time). Here a lookup is a mixed hash and, almost always, one probe.
 */
final class HandleSet {
    private long[] keys = new long[16];
    private boolean[] used = new boolean[16];
    private int size;

    private static int mix(long k) {
        k ^= k >>> 33; k *= 0xff51afd7ed558ccdL; k ^= k >>> 33; k *= 0xc4ceb9fe1a85ec53L; k ^= k >>> 33;
        return (int) k;
    }
    private int slot(long k, long[] ks, boolean[] us) {
        int mask = ks.length - 1, i = mix(k) & mask;
        while (us[i] && ks[i] != k) i = (i + 1) & mask;
        return i;
    }

    boolean contains(long k) { return used[slot(k, keys, used)]; }

    void add(long k) {
        int i = slot(k, keys, used);
        if (used[i]) return;
        keys[i] = k; used[i] = true;
        if (++size * 2 > keys.length) grow();
    }

    void remove(long k) {
        int i = slot(k, keys, used);
        if (!used[i]) return;
        used[i] = false; size--;
        // close the gap: the entries after it in its run are put back where they now belong
        int mask = keys.length - 1;
        for (int j = (i + 1) & mask; used[j]; j = (j + 1) & mask) {
            long kj = keys[j];
            used[j] = false;
            int t = slot(kj, keys, used);
            keys[t] = kj; used[t] = true;
        }
    }

    void clear() { java.util.Arrays.fill(used, false); size = 0; }

    private void grow() {
        long[] ok = keys; boolean[] ou = used;
        keys = new long[ok.length * 2]; used = new boolean[ok.length * 2];
        for (int i = 0; i < ok.length; i++) if (ou[i]) { int t = slot(ok[i], keys, used); keys[t] = ok[i]; used[t] = true; }
    }
}
