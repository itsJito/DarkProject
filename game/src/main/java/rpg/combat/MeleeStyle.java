package rpg.combat;

import rpg.actor.Actor.Combat.Move;
import rpg.item.ItemDef;

import java.util.HashMap;
import java.util.Map;

/**
 * How one particular weapon is used (gamefixes: every melee weapon must feel different to attack with). A style overrides
 * what the weapon's family would give it: the shape of a blow in time, the sequence its light attacks run through, what it
 * sounds like going through the air and landing, how hard it shoves a body, and whether it can break on a hard blow.
 * Weapons without a style keep their family's behaviour.
 *
 * @param light    wind-up, active window and recovery of a light blow (s)
 * @param heavy    the same for a heavy (held) blow
 * @param pattern  the light attacks in order, repeating (a combo)
 * @param swing    the sound bank of the weapon going through the air, and its pitch
 * @param layer    an extra sound layered on a landed blow (the bat's ring, the cue's crack; null: none), and its pitch
 * @param impact   multiplier on the weapon's impact for a heavy blow (how far past a body's footing it carries)
 * @param shove    multiplier on the knock a staggering blow gives the body
 * @param snap     chance a landed heavy blow breaks the weapon (0: never)
 */
public record MeleeStyle(float[] light, float[] heavy, Move[] pattern, String swing, float swingPitch, String layer, float layerPitch,
                         float impact, float shove, float snap) {
    private static final Map<String, MeleeStyle> BY_ID = new HashMap<>();

    public static void register(String itemId, MeleeStyle s) { BY_ID.put(itemId, s); }
    public static MeleeStyle of(ItemDef w) { return w == null ? null : BY_ID.get(w.id); }

    /** The next light move of the weapon's combo (the combo counter advances). */
    public Move next(rpg.actor.Actor a) {
        Move m = pattern[Math.floorMod(a.cs.combo, pattern.length)];
        a.cs.combo++;
        return m;
    }
}
