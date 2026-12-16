package dark.ui;

/** Check frame-rate independence and retargeting without a graphics context. */
public final class BalanceAudit {
    public static void main(String[] args) {
        for (int fps : new int[]{24, 30, 60, 90, 144}) {
            var line = new CityHud.Status.Balance();
            long prev = line.value(100, 0);
            if (prev != 100) throw new AssertionError("initial balance");
            for (long target : new long[]{1100, 10, 9999, 0}) {
                double at = line.at + 101;
                boolean up = target > prev;
                for (int i = 0; i <= fps; i++) {
                    long shown = line.value(target, at + i / (double)fps);
                    if (i == 0 && shown != prev || up && (shown > target || shown < prev)
                            || !up && (shown < target || shown > prev)) throw new AssertionError(fps);
                    prev = shown;
                }
                if (prev != target) throw new AssertionError("completion");
            }
            line.value(900, 500);
            long mid = line.value(900, 500.2);
            if (mid <= 0 || mid >= 900 || line.value(12, 500.2) != mid || line.value(12, 501) != 12)
                throw new AssertionError("reversal");
        }
        System.out.println("Balance motion and reversal passed at 24, 30, 60, 90 and 144 fps");
    }
}
