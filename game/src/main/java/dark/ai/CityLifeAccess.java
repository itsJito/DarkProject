package dark.ai;

/** For the checks: sets everybody's walk. */
public final class CityLifeAccess {
    private CityLifeAccess() {}
    public static void pace(float all) { CityLife.allAt = all; }
}
