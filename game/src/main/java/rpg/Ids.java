package rpg;

/**
 * Stable entity ids for the world's authored fixtures and people (GDD 3.8: save-stable ids; authored characters have
 * stable references). Things made in play take ids from the world state, above {@link #DYNAMIC}.
 */
public final class Ids {
    private Ids() {}

    public static final long PLAYER = 1;
    /** The precinct's sergeant and its patrol officer: the city's two authored lawmen. */
    public static final long SERGEANT = 502, OFFICER = 503;
    /** The city's residents, numbered from here in the order the census lists them. */
    public static final long CITY_PEOPLE = 700;
    /** Fixtures built in code (rather than the city's own band) are numbered from here in the order they are built. */
    public static final long FIXTURES = 100;
    /** Ids made in play start here. */
    public static final long DYNAMIC = 1000;
    /**
     * The fixed band: fixtures numbered clear of the people and of everything made in play, so a load keeps them as the
     * world's own pieces.
     */
    public static final long FIXED = 1L << 40, FIXED_END = FIXED + 2_000_000;
    /** The city's fixtures (doors, furniture, service points), in their own stretch of the fixed band. */
    public static final long CITY_FIXTURES = FIXED + 1_500_000;
    /** Whether an id is a fixture's (built with the world, kept by its id in a save) rather than made in play. */
    public static boolean fixture(long id) { return id < DYNAMIC || id >= FIXED && id < FIXED_END; }
}
