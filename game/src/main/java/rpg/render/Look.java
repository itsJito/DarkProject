package rpg.render;

import astratto.weather.Weather;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A county's sky and sea through the day, out of data/counties.json: zenith, horizon, sun tint, cloud light and shade,
 * sea colours, plus a grade nudge. Keys are pinned to the reference photos and eased by the hour; cloud pulls toward
 * the county's overcast key, rain darkens it on top.
 */
public final class Look {
    private Look() {}

    /** One key: when, the sky's and sea's colours (sRGB 0..1), the sun's strength, and the grade (tint, saturation, ambient tint). */
    public record Key(double hour, float[] zenith, float[] horizon, float[] sun, float[] cloudLit, float[] cloudDark,
                      float sunStrength, float[] tint, float saturation, float[] ambient, float[] seaShallow, float[] seaDeep) {
        Key mix(Key o, float t) {
            return new Key(hour, lerp(zenith, o.zenith, t), lerp(horizon, o.horizon, t), lerp(sun, o.sun, t), lerp(cloudLit, o.cloudLit, t),
                    lerp(cloudDark, o.cloudDark, t), sunStrength + (o.sunStrength - sunStrength) * t, lerp(tint, o.tint, t),
                    saturation + (o.saturation - saturation) * t, lerp(ambient, o.ambient, t), lerp(seaShallow, o.seaShallow, t), lerp(seaDeep, o.seaDeep, t));
        }
        Key at(double h) { return new Key(h, zenith, horizon, sun, cloudLit, cloudDark, sunStrength, tint, saturation, ambient, seaShallow, seaDeep); }
        Key dim(float d, float cloud, float sunK, float sat) {
            return new Key(hour, scale(zenith, d), scale(horizon, d), sun, scale(cloudLit, d * cloud), scale(cloudDark, d * cloud * 0.9f),
                    sunStrength * sunK, tint, saturation * sat, ambient, scale(seaShallow, d), scale(seaDeep, d));
        }
    }
    /** A county: its climate, whether open sea lies past the land, its day and its overcast. */
    public record County(String name, String climate, boolean sea, Key[] day, Key overcast) {}

    static float[] lerp(float[] a, float[] b, float t) { return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t}; }
    static float[] scale(float[] a, float k) { return new float[]{a[0] * k, a[1] * k, a[2] * k}; }

    static final Map<String, County> COUNTIES = new LinkedHashMap<>();
    static String map = "";
    static {
        Map<String, Object> data;
        try (InputStream in = Look.class.getResourceAsStream("/data/counties.json")) {
            if (in == null) throw new IllegalStateException("data/counties.json is missing from the game");
            data = astratto.util.Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new IllegalStateException("data/counties.json could not be read: " + e.getMessage(), e); }
        map = String.valueOf(data.getOrDefault("map", ""));
        for (var e : obj(data.get("counties")).entrySet()) {
            Map<String, Object> c = obj(e.getValue());
            List<Key> keys = new ArrayList<>();
            for (Object o : (List<?>) c.getOrDefault("keys", List.of())) {
                Map<String, Object> k = obj(o);
                double h = num(k.get("hour"));
                if (k.containsKey("same")) {
                    double ref = num(k.get("same"));
                    keys.add(keys.stream().filter(x -> x.hour == ref).findFirst().orElseThrow(() -> new IllegalStateException(e.getKey() + ": no key at " + ref + " to copy")).at(h));
                } else keys.add(key(h, k));
            }
            if (keys.isEmpty()) throw new IllegalStateException("county " + e.getKey() + " has no sky keys");
            COUNTIES.put(e.getKey(), new County(e.getKey(), String.valueOf(c.getOrDefault("climate", "")), Boolean.TRUE.equals(c.get("sea")),
                    keys.toArray(Key[]::new), c.containsKey("overcast") ? key(12, obj(c.get("overcast"))) : keys.get(0)));
        }
        if (COUNTIES.isEmpty()) throw new IllegalStateException("data/counties.json lists no counties");
    }
    static Key key(double h, Map<String, Object> k) {
        return new Key(h, hex(k, "zenith"), hex(k, "horizon"), hex(k, "sun"), hex(k, "cloudLit"), hex(k, "cloudDark"), (float) num(k.getOrDefault("sunStrength", 1)),
                vec(k, "tint"), (float) num(k.getOrDefault("saturation", 1)), vec(k, "ambient"), hex(k, "seaShallow"), hex(k, "seaDeep"));
    }
    static float[] hex(Map<String, Object> k, String n) {
        String s = String.valueOf(k.get(n));
        if (!s.matches("#[0-9a-fA-F]{6}")) throw new IllegalStateException("counties.json: '" + n + "' must be #rrggbb, got " + s);
        int v = Integer.parseInt(s.substring(1), 16);
        return new float[]{(v >> 16 & 255) / 255f, (v >> 8 & 255) / 255f, (v & 255) / 255f};
    }
    static float[] vec(Map<String, Object> k, String n) {
        if (!(k.get(n) instanceof List<?> l) || l.size() < 3) return new float[]{1, 1, 1};
        return new float[]{(float) num(l.get(0)), (float) num(l.get(1)), (float) num(l.get(2))};
    }
    @SuppressWarnings("unchecked") static Map<String, Object> obj(Object o) { return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of(); }
    static double num(Object o) { return o instanceof Number n ? n.doubleValue() : 0; }

    /** The county by name (else the first listed). */
    public static County county(String name) { return COUNTIES.getOrDefault(name, COUNTIES.values().iterator().next()); }
    /** The county of a spot: the map's own until the map carries county borders. */
    public static String countyAt(float x, float z) { return map; }

    /** The look for this county, hour and weather. */
    public static Key at(String name, double hour, Weather w) {
        County c = county(name);
        Key[] keys = c.day();
        hour = ((hour % 24) + 24) % 24;
        Key k = keys[0];
        for (int i = 0; i < keys.length - 1; i++) {
            if (hour >= keys[i].hour && hour <= keys[i + 1].hour) {
                float t = (float) ((hour - keys[i].hour) / Math.max(1e-6, keys[i + 1].hour - keys[i].hour));
                k = keys[i].mix(keys[i + 1], t * t * (3 - 2 * t));
                break;
            }
        }
        if (w == null) return k;
        // cloud pulls toward the overcast look by day; at dawn and dusk the colour mostly survives (dusk's photo is an overcast sky)
        float cloud = Math.max(w.overcast, w.rain * 0.9f);
        float sunUp = (float) Math.max(0, Math.sin((hour - 6) / 12.0 * Math.PI));
        float pull = Math.min(1, cloud * cloud * (0.14f + 0.86f * sunUp));
        Key o = c.overcast();
        // the overcast key at the hour's brightness: a grey sky at night is still night
        float bright = Math.min(1, lum(k.horizon) / Math.max(1e-3f, lum(o.horizon)));
        Key out = k.mix(o.dim(bright, 1, 1, 1), pull);
        float wet = Math.min(1, w.rain + w.dark * 0.6f);
        return wet > 0 ? out.dim(1 - 0.35f * wet, 0.9f, 1 - 0.5f * wet, 1 - 0.15f * wet) : out;
    }
    static float lum(float[] c) { return (c[0] + c[1] + c[2]) / 3; }
}
