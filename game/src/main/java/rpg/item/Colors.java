package rpg.item;

/** Colours read from data: a number as it is, or a hex string ("#7A6444" or "7A6444"). */
public final class Colors {
    private Colors() {}

    /** A colour from data, or the fallback when it is missing or unreadable. */
    public static int hex(Object o, int fallback) {
        if (o instanceof Number n) return n.intValue();
        if (!(o instanceof String t) || t.isBlank()) return fallback;
        try { return Integer.parseInt(t.startsWith("#") ? t.substring(1) : t, 16); } catch (NumberFormatException e) { return fallback; }
    }
}
