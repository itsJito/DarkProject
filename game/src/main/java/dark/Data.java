package dark;

import astratto.util.Json;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** DarkProject's versioned DevCity fixture (resources data/darkproject.json): every tunable rule, price, stock and ladder. */
public final class Data {
    private Data() {}
    private static Map<String, Object> root;

    public static synchronized Map<String, Object> root() {
        if (root == null) {
            try (InputStream in = Data.class.getResourceAsStream("/data/darkproject.json")) {
                if (in == null) throw new IllegalStateException("data/darkproject.json is missing");
                root = Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (java.io.IOException e) { throw new IllegalStateException("data/darkproject.json: " + e.getMessage(), e); }
        }
        return root;
    }
    public static Map<String, Object> obj(String key) { return Json.obj(root(), key); }
    public static Map<String, Object> obj(Map<String, Object> m, String key) { return Json.obj(m, key); }
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> list(Map<String, Object> m, String key) { return (List<Map<String, Object>>) (List<?>) Json.list(m, key); }
    public static List<Object> raw(Map<String, Object> m, String key) { return Json.list(m, key); }
    public static long lng(String section, String key, long def) { return Json.lng(obj(section), key, def); }
    public static double num(String section, String key, double def) { return Json.num(obj(section), key, def); }
    public static long lng(Map<String, Object> m, String key, long def) { return Json.lng(m, key, def); }
    public static double num(Map<String, Object> m, String key, double def) { return Json.num(m, key, def); }
    public static String str(Map<String, Object> m, String key, String def) { return Json.str(m, key, def); }
    public static boolean bool(Map<String, Object> m, String key, boolean def) { return Json.bool(m, key, def); }
    public static int version() { return (int) Json.lng(root(), "fixtureVersion", 1); }
}
