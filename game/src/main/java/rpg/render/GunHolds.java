package rpg.render;

import java.util.HashMap;
import java.util.Map;
import rpg.actor.Body;
import rpg.item.ItemDef;

/**
 * How each gun is held, so a pump gun doesn't get carried like a carbine and a magnum doesn't kick like a
 * pocket pistol. Where the long gun rides at the port, how far up the gun the support hand reaches (measured off the
 * model itself: the middle of its pump or handguard), how high the cheek sits over the stock, how hard the shot throws
 * the muzzle, and what the hands do between shots - rack a pump, throw a bolt, flick a lever. Handguns get their own
 * stance: how far out the arms go and where the support hand cups.
 */
public final class GunHolds {
    private GunHolds() {}

    public static final int CYCLE_NONE = 0, CYCLE_PUMP = 1, CYCLE_BOLT = 2, CYCLE_LEVER = 3;

    /**
     * port: where the gun is carried (side, up, forward from the shoulder, as torsoPoint takes it); fore: the support
     * hand's distance up the gun from the grip, in body px; sight: the cheek weld's height; kick: how far a shot throws
     * the muzzle up; cycle and cycleTime: the action worked after each shot; out: how far a handgun is pushed out; cup:
     * how far under the grip hand the support hand sits (0 means one-handed).
     */
    public record Hold(float[] port, float fore, float sight, float kick, int cycle, float cycleTime, float out, float cup, float cant) {}

    private static final Map<String, Hold> CACHE = new HashMap<>();
    private static final Hold DEFAULT = new Hold(new float[]{-2.2f, -6.0f, -4.6f}, 6.2f, 0.2f, 0.5f, CYCLE_NONE, 0, 8.6f, 1.0f, 0);

    public static Hold of(ItemDef d) {
        if (d == null) return DEFAULT;
        return CACHE.computeIfAbsent(d.id, k -> make(d));
    }

    private static Hold make(ItemDef d) {
        var m = dark.item.Guns.model(d);
        if (m == null) return DEFAULT;
        float fore = foreOf(m);
        String id = m.id();
        // the handguns: a stance each
        switch (id) {
            case "compact_pistol": return hand(8.0f, 1.1f, 0.45f);       // small gun, tucked weaver: arms not locked out
            case "pistol": return hand(8.6f, 1.0f, 0.55f);               // square isosceles, both arms locked
            case "heavy_pistol": return hand(8.8f, 0.9f, 0.85f);         // .45 punch, the support hand clamped tight
            case "snub_revolver": return hand(7.8f, 1.2f, 0.7f);         // short reach, all hands
            case "service_revolver": return hand(8.4f, 1.0f, 1.0f);
            case "magnum_revolver": return hand(8.9f, 0.8f, 1.9f);       // the big one: a real flip at every shot
            default: break;
        }
        // the long guns: carry, reach, cheek, recoil and the action
        return switch (id) {
            case "micro_smg" -> new Hold(new float[]{-1.4f, -5.0f, -5.6f}, Math.min(fore, 3.4f), 0.9f, 0.22f, CYCLE_NONE, 0, 0, 0, 0.10f);
            case "smg" -> new Hold(new float[]{-1.8f, -5.6f, -5.0f}, fore, 0.5f, 0.28f, CYCLE_NONE, 0, 0, 0, 0.05f);
            case "combat_pdw" -> new Hold(new float[]{-1.8f, -5.4f, -5.2f}, fore, 0.45f, 0.26f, CYCLE_NONE, 0, 0, 0, 0);
            // the farm pump rides low with its muzzle down, the hand on the pump; after the shot the pump goes back and forward
            case "pump_shotgun" -> new Hold(new float[]{-1.2f, -7.6f, -5.6f}, fore, 0.1f, 1.45f, CYCLE_PUMP, 0.42f, 0, 0, 0);
            case "twin_tube_shotgun" -> new Hold(new float[]{-1.8f, -6.4f, -5.0f}, fore, 0.3f, 1.25f, CYCLE_PUMP, 0.36f, 0, 0, 0);
            case "auto_shotgun" -> new Hold(new float[]{-2.0f, -6.6f, -5.0f}, fore, 0.25f, 1.05f, CYCLE_NONE, 0, 0, 0, 0);
            case "assault_rifle" -> new Hold(new float[]{-2.2f, -6.0f, -4.6f}, fore, 0.2f, 0.45f, CYCLE_NONE, 0, 0, 0, 0);
            // the carbine at a high ready: muzzle up past the face, canted in
            case "carbine_rifle" -> new Hold(new float[]{-2.6f, -4.4f, -4.2f}, fore, 0.25f, 0.35f, CYCLE_NONE, 0, 0, 0, 0.12f);
            case "battle_rifle" -> new Hold(new float[]{-2.0f, -6.6f, -4.8f}, fore, 0.2f, 0.75f, CYCLE_NONE, 0, 0, 0, 0);
            case "light_carbine" -> new Hold(new float[]{-2.2f, -5.6f, -4.6f}, fore, 0.25f, 0.35f, CYCLE_NONE, 0, 0, 0, 0);
            // the lever gun carried across the body like a ranch hand; the trigger hand flicks the lever after each shot
            case "lever_carbine" -> new Hold(new float[]{-2.8f, -6.2f, -4.0f}, fore, 0.15f, 0.65f, CYCLE_LEVER, 0.38f, 0, 0, 0);
            case "survival_carbine" -> new Hold(new float[]{-2.0f, -6.2f, -4.6f}, fore, 0.2f, 0.3f, CYCLE_NONE, 0, 0, 0, 0);
            case "marksman_rifle", "dmr" -> new Hold(new float[]{-1.8f, -6.8f, -4.8f}, fore, 0.35f, 0.6f, CYCLE_NONE, 0, 0, 0, 0);
            case "burst_rifle" -> new Hold(new float[]{-2.2f, -6.0f, -4.6f}, fore, 0.2f, 0.4f, CYCLE_NONE, 0, 0, 0, 0.05f);
            // bolt guns: muzzle down at the low ready; the trigger hand throws the bolt after each shot
            case "rifle" -> new Hold(new float[]{-1.4f, -7.4f, -5.2f}, fore, 0.45f, 0.95f, CYCLE_BOLT, 0.7f, 0, 0, 0);
            case "heavy_sniper" -> new Hold(new float[]{-1.0f, -7.8f, -5.6f}, fore, 0.5f, 1.9f, CYCLE_BOLT, 0.9f, 0, 0, 0);
            case "semi_sniper" -> new Hold(new float[]{-1.4f, -7.2f, -5.2f}, fore, 0.45f, 0.85f, CYCLE_NONE, 0, 0, 0, 0);
            // the machine guns on the hip, the support hand well up, shaking through a burst
            case "light_mg", "combat_mg", "drum_mg" -> new Hold(new float[]{-0.8f, -7.9f, -6.0f}, fore, 0.15f, 0.55f, CYCLE_NONE, 0, 0, 0, 0);
            default -> new Hold(DEFAULT.port(), fore, 0.2f, 0.5f, CYCLE_NONE, 0, 0, 0, 0);
        };
    }
    private static Hold hand(float out, float cup, float kick) { return new Hold(DEFAULT.port(), 0, 0, kick, CYCLE_NONE, 0, out, cup, 0); }

    /** The support hand's reach up the gun: from the grip to the middle of the pump or handguard on the model itself. */
    static float foreOf(dark.item.Guns.Model m) {
        var s = m.look();
        if (s.handgun()) return 0;
        int stockLen = switch (s.stock()) { case GunModels.STOCK_NONE -> 4; case GunModels.STOCK_FRAME -> 14; default -> 18; };
        int r0 = stockLen, r1 = r0 + s.receiver();
        int grip = "pump_shotgun".equals(m.id()) ? r0 + 1 : r0 + 4;
        int guard = Math.max(4, Math.min(s.barrel() - 4, s.pump() ? 12 : s.twin() ? 14 : 16));
        float mid = s.pump() ? r1 + 7 : r1 + guard * 0.55f;
        // a bullpup's pump sits right in front of the trigger: the hand goes there, not out at the muzzle
        float px = (mid - grip) * ItemModels.VOX / Body.PX;
        return Math.max(3.0f, Math.min(9.6f, px));
    }

    /**
     * How open the action is right now, as a model phase 0..3: a pistol's slide snaps back and home in under a tenth of a
     * second after each shot and locks open on an empty magazine; a pump and a bolt follow the hands through the cycle.
     */
    public static int phase(ItemDef d, rpg.actor.Actor a, double clock, rpg.item.ItemStack held) {
        var m = dark.item.Guns.model(d);
        if (m == null) return 0;
        double since = clock - a.gunShotAt;
        float open = 0;
        float reload = a.gunReloadU(clock);
        if (reload >= 0) {
            if (d.gunAction == ItemDef.GUN_CYLINDER) return reload > .13f && reload < .85f ? 4 : 0;
            if (d.gunAction == ItemDef.GUN_BELT) return reload > .22f && reload < .85f ? 5 : 0;
            if (d.gunAction == ItemDef.GUN_MAGAZINE_LONG && a.gunReloadBeat == 0 && reload > .15f && reload < .68f) return 6;
            if (d.gunAction == ItemDef.GUN_BOLT || d.gunAction == ItemDef.GUN_MAGAZINE_PISTOL) {
                if (held != null && held.charges == 0 && d.gunGrip == 1 && reload < .72f) return 3;
                float stroke = Math.clamp((reload - .72f) / .23f, 0, 1);
                return Math.round(3 * (float) Math.sin(Math.PI * stroke));
            }
        }
        if (m.cls() == dark.item.Guns.GunClass.PISTOL) {
            if (held != null && held.charges == 0 && a.gunReloadU(clock) < 0) open = 1;
            else if (since >= 0 && since < 0.03) open = (float) (since / 0.03);
            else if (since >= 0.03 && since < 0.09) open = 1 - (float) ((since - 0.03) / 0.06);
        } else {
            Hold h = of(d);
            if (h.cycle() == CYCLE_PUMP || h.cycle() == CYCLE_BOLT) { float u = cycleU(h, since); if (u >= 0) open = (float) Math.sin(Math.PI * u); }
        }
        return Math.round(Math.max(0, Math.min(1, open)) * 3);
    }
    static float recoil(Hold h, float seconds) {
        float recover = .105f + .105f * h.kick();
        if (seconds < 0 || seconds >= recover) return 0;
        float t = seconds / recover;
        float u = t < .17f ? t / .17f : (1 - t) / .83f;
        return u * u * (3 - 2 * u);
    }

    static float breath(rpg.actor.Actor actor, double time, Hold h) {
        double phase = time * (1.95 - .035 * h.fore()) + actor.id * .41;
        return (float) (Math.sin(phase) + .18 * Math.sin(phase * 2)) / (1 + .35f * h.kick());
    }

    /** How far through the after-shot cycle the action is (0..1), or -1 when it isn't being worked. */
    public static float cycleU(Hold h, double since) {
        if (h.cycle() == CYCLE_NONE || since < 0.08 || since > 0.08 + h.cycleTime()) return -1;
        return (float) ((since - 0.08) / h.cycleTime());
    }
}
