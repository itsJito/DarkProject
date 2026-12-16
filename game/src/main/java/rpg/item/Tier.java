package rpg.item;

/**
 * The material ladder (GDD 2.4, established): one level requirement per tier, for every tiered item - checked against
 * the item's own governing skill (a hardened-steel blade asks 60 Strength, hardened armour 60 Defense). There are no
 * light/mail/heavy classes: a tier sets baseline power. The Sword-family Strength bonus is the locked baseline.
 * The bottom of the ladder: Wooden weapons, tools and shields and Stone (which replaced Leather) both ask level 1, the
 * GDD's starting baseline - a new character starts with Stone gathering tools and must be able to use them.
 */
public enum Tier {
    WOODEN("Wooden", 1, 1, 0x9A7040, 0),
    STONE("Stone", 1, 1, 0x8C8A84, 1),
    BRONZE("Bronze", 3, 2, 0xB0703A, 2),
    CHAINMAIL("Chainmail", 10, 3, 0x8A8F96, 3),
    IRON("Iron", 20, 4, 0x6E6E72, 6),
    STEEL("Steel", 40, 6, 0x9CA4AE, 12),
    /** Hardened tool steel: the best a real smith or a factory turns out. */
    HARDENED("Hardened steel", 60, 8, 0x5E666E, 13);

    public final String title;
    /** The level every item of the tier asks of its governing skill. */
    public final int requirement;
    /** Baseline power the stats are derived from (tuning data). */
    public final int power;
    public final int color;
    /** The Sword-family Strength bonus (GDD 2.4: locked). */
    public final float swordStrength;

    Tier(String title, int requirement, int power, int color, float swordStrength) { this.title = title; this.requirement = requirement; this.power = power; this.color = color; this.swordStrength = swordStrength; }

    /** Plate-metal tiers: Wooden and Stone are worked by hand, Chainmail is rings. */
    public boolean metal() { return this != WOODEN && this != STONE && this != CHAINMAIL; }
    /** Tiers that make shields (Chainmail is armor only in the test map's catalogue). */
    public boolean shields() { return this != CHAINMAIL; }
    /** Tiers that make helm, body and legs: there is no wooden armour. */
    public boolean armour() { return this != WOODEN; }
}
