package dark.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.GeneralPath;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import rpg.ui.Ui2D;

/**
 * Keyboard glyphs for on-screen input prompts (KLASP, pickups): each key drawn as a keycap - a shaded skirt under a
 * lit top face, a soft drop shadow, a thin rim - with its legend set on it, and the keys that have a symbol of their
 * own (Shift, Enter, Tab, Backspace, Space, the arrows) given that symbol as vector art rather than a word. Each cap is
 * drawn at four times the pixel size it is shown at, filtered down to exactly that size, and kept as a texture for the
 * session (the interface draws in screen pixels, so a cap is always pixel for pixel, never stretched).
 * A combination ("Ctrl+E") is drawn as its caps side by side.
 */
public final class KeyGlyphs {
    /** The design height every cap is laid out in (units), whatever its pixel size. */
    private static final int TEX_H = 96;
    private static final Map<String, Cap> CACHE = new HashMap<>();
    private static Font legendFont;

    private record Cap(int texture, float aspect) {}

    private KeyGlyphs() {}

    /** Draws the caps of a bound key's label at (x, y), h tall; returns the width they take. */
    public static float draw(Ui2D ui, String label, float x, float y, float h, float alpha, boolean live) {
        int px = Math.max(12, Math.round(h));
        float cx = Math.round(x), cy = Math.round(y);
        String[] parts = split(label);
        for (int i = 0; i < parts.length; i++) {
            Cap c = cap(ui, parts[i], live, px);
            int w = pixelWidth(parts[i], px);
            ui.rectTex(c.texture, cx, cy, w, px, 0, 0, 1, 1, rpg.ui.Style.fade(0xFFFFFFFF, alpha));
            cx += w;
            if (i < parts.length - 1) cx += Math.round(px * 0.12f);
        }
        return cx - Math.round(x);
    }

    /** The width draw would take, without drawing. */
    public static float width(String label, float h) {
        int px = Math.max(12, Math.round(h));
        float w = 0;
        String[] parts = split(label);
        for (int i = 0; i < parts.length; i++) { w += pixelWidth(parts[i], px); if (i < parts.length - 1) w += Math.round(px * 0.12f); }
        return w;
    }

    /** "Ctrl+Shift+E" to its keys; a "+" key itself survives ("Ctrl++"). */
    static String[] split(String label) {
        if (label == null || label.isEmpty()) return new String[]{"?"};
        java.util.List<String> out = new java.util.ArrayList<>();
        int start = 0;
        for (int i = 0; i < label.length(); i++) {
            if (label.charAt(i) == '+' && i > start) { out.add(label.substring(start, i)); start = i + 1; }
        }
        out.add(start < label.length() ? label.substring(start) : "+");
        return out.toArray(new String[0]);
    }

    // ------------------------------------------------------------------ the legends
    enum Symbol { NONE, SHIFT, ENTER, TAB, BACKSPACE, SPACE, UP, DOWN, LEFT, RIGHT }

    static Symbol symbolOf(String k) {
        return switch (k) {
            case "Shift" -> Symbol.SHIFT; case "Enter" -> Symbol.ENTER; case "Tab" -> Symbol.TAB; case "Backspace" -> Symbol.BACKSPACE;
            case "Space" -> Symbol.SPACE; case "Up" -> Symbol.UP; case "Down" -> Symbol.DOWN; case "Left" -> Symbol.LEFT; case "Right" -> Symbol.RIGHT;
            default -> Symbol.NONE;
        };
    }

    /** The word printed on a cap beside (or instead of) its symbol. */
    static String legendOf(String k) {
        return switch (symbolOf(k)) {
            case UP, DOWN, LEFT, RIGHT, SPACE -> "";
            case BACKSPACE -> "";
            default -> k.equals("Caps Lock") ? "Caps" : k.equals("Page Up") ? "PgUp" : k.equals("Page Down") ? "PgDn" : k.equals("Escape") ? "Esc" : k;
        };
    }

    static int pixelWidth(String k, int px) { return Math.max(px, Math.round(px * aspectOf(k))); }

    /** Width over height: a single character or arrow is square, Space wide, a word as wide as its legend needs. */
    static float aspectOf(String k) {
        Symbol s = symbolOf(k);
        if (s == Symbol.SPACE) return 2.6f;
        if (s == Symbol.UP || s == Symbol.DOWN || s == Symbol.LEFT || s == Symbol.RIGHT) return 1f;
        if (s == Symbol.BACKSPACE) return 1.55f;
        String legend = legendOf(k);
        if (legend.length() <= 1) return 1f;
        // measured in the design space: the face's height, the legend's size, the symbol beside it, the margins
        float fh = FACE_H, size = fh * legendScale(legend);
        float text = (float) font(size).getStringBounds(legend, FRC).getWidth();
        if (s != Symbol.NONE) text += fh * (SYMBOL_W + SYMBOL_GAP);
        return Math.max(1f, Math.min(3.6f, (text + 34f) / TEX_H));
    }

    private static final java.awt.font.FontRenderContext FRC = new java.awt.font.FontRenderContext(null, true, true);
    /** The face's height in design units, and the symbol's width and gap beside a word (shares of it). */
    private static final float FACE_H = TEX_H - 3f * 2.2f - 9f - 2.5f, SYMBOL_W = 0.42f, SYMBOL_GAP = 0.22f;
    static float legendScale(String word) { return word.length() == 1 ? 0.68f : word.length() <= 3 ? 0.54f : 0.5f; }

    // ------------------------------------------------------------------ drawing a cap
    /** The interface the cached caps were uploaded through: a texture id is only good for the renderer that made it. */
    private static Ui2D owner;
    private static Cap cap(Ui2D ui, String key, boolean live, int px) {
        if (owner != ui) { CACHE.clear(); owner = ui; }
        String id = key + (live ? "|1|" : "|0|") + px;
        Cap c = CACHE.get(id);
        if (c != null) return c;
        float aspect = aspectOf(key);
        BufferedImage img = paint(key, live, px);
        c = new Cap(ui.texture(img, true), aspect);
        CACHE.put(id, c);
        return c;
    }

    /** The cap as an image (four times oversampled, then reduced): public for the glyph sheet check. */
    public static BufferedImage paint(String key, boolean live, int px) {
        final int SS = 4;
        int outW = pixelWidth(key, px), outH = px;
        // laid out in design units (TEX_H tall), scaled to four times the pixel size asked for
        float unit = px / (float) TEX_H;
        int H = TEX_H, W = Math.round(outW / unit);
        BufferedImage big = new BufferedImage(outW * SS, outH * SS, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.scale(SS * unit, SS * unit);

        // palette: a warm off-white cap when the action can be taken, a slate one when it cannot
        Color topHi = live ? new Color(0xFCFAF5) : new Color(0x868C94);
        Color topLo = live ? new Color(0xE2DCCF) : new Color(0x6A7078);
        Color skirtHi = live ? new Color(0xB9B1A2) : new Color(0x4E545C);
        Color skirtLo = live ? new Color(0x8A8375) : new Color(0x363A40);
        Color ink = live ? new Color(0x1A1C20) : new Color(0xD9DDE2);
        Color rim = new Color(10, 11, 13, 200);

        float pad = 3f, r = 14f;
        float x0 = pad, y0 = pad * 0.6f, w = W - pad * 2, h = H - pad * 2.2f;
        // the drop shadow: a few widening, fading layers under the cap
        for (int i = 4; i >= 1; i--) {
            g.setColor(new Color(0, 0, 0, 34));
            g.fill(new RoundRectangle2D.Float(x0 - i * 0.6f, y0 + 3 + i * 0.7f, w + i * 1.2f, h, r + i, r + i));
        }
        // the skirt: the cap's sides, darker toward the bottom
        var body = new RoundRectangle2D.Float(x0, y0, w, h, r, r);
        g.setPaint(new GradientPaint(0, y0, skirtHi, 0, y0 + h, skirtLo));
        g.fill(body);
        // the top face: inset, lit from above, the bottom lip left showing for depth
        float inset = 4.5f, lip = 9f;
        float fx = x0 + inset, fy = y0 + 2.5f, fw = w - inset * 2, fh = h - lip - 2.5f;
        var face = new RoundRectangle2D.Float(fx, fy, fw, fh, r - 3, r - 3);
        g.setPaint(new GradientPaint(0, fy, topHi, 0, fy + fh, topLo));
        g.fill(face);
        // a crisp highlight along the face's upper edge, a faint shade along its lower
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(new Color(255, 255, 255, live ? 170 : 70));
        g.draw(new java.awt.geom.Line2D.Float(fx + r * 0.45f, fy + 1.2f, fx + fw - r * 0.45f, fy + 1.2f));
        g.setColor(new Color(0, 0, 0, 40));
        g.draw(new RoundRectangle2D.Float(fx, fy, fw, fh, r - 3, r - 3));
        // the rim round the whole cap
        g.setStroke(new BasicStroke(2f));
        g.setColor(rim);
        g.draw(body);

        // the legend, centred on the face
        float ccx = fx + fw / 2, ccy = fy + fh / 2;
        Symbol s = symbolOf(key);
        String word = legendOf(key);
        g.setColor(ink);
        float u = fh;   // symbol unit: the face's height
        if (s == Symbol.NONE || (!word.isEmpty() && s != Symbol.SHIFT && s != Symbol.ENTER && s != Symbol.TAB)) {
            text(g, word, ccx, ccy, fh, fw);
        } else if (word.isEmpty()) {
            symbol(g, s, ccx, ccy, u, fw);
        } else {
            // symbol then word: measure the word, centre the pair
            Font f = font(fh * legendScale(word));
            g.setFont(f);
            float tw = (float) f.getStringBounds(word, g.getFontRenderContext()).getWidth();
            float sw = u * SYMBOL_W, gap = u * SYMBOL_GAP, total = sw + gap + tw;
            float sx = ccx - total / 2;
            symbol(g, s, sx + sw / 2, ccy, u * 0.82f, sw);
            var lm = f.getLineMetrics(word, g.getFontRenderContext());
            g.drawString(word, sx + sw + gap, ccy + (lm.getAscent() - lm.getDescent()) / 2 - 0.5f);
        }
        g.dispose();
        return shrink(big, outW, outH);
    }

    private static void text(Graphics2D g, String word, float cx, float cy, float fh, float fw) {
        if (word.isEmpty()) return;
        float size = fh * legendScale(word);
        Font f = font(size);
        float tw = (float) f.getStringBounds(word, g.getFontRenderContext()).getWidth();
        if (tw > fw * 0.86f) { f = f.deriveFont(size * fw * 0.86f / tw); tw = fw * 0.86f; }
        g.setFont(f);
        var lm = f.getLineMetrics(word, g.getFontRenderContext());
        g.drawString(word, cx - tw / 2, cy + (lm.getAscent() - lm.getDescent()) / 2 - 0.5f);
    }

    /** The key symbols as vector art, centred on (cx, cy), u the face's height, room the width it may take. */
    private static void symbol(Graphics2D g, Symbol s, float cx, float cy, float u, float room) {
        float t = Math.max(2.2f, u * 0.075f);
        g.setStroke(new BasicStroke(t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (s) {
            case UP, DOWN, LEFT, RIGHT -> {
                // a solid arrow: a shaft and a broad head
                float L = u * 0.30f;
                GeneralPath p = new GeneralPath();
                p.moveTo(0, -L); p.lineTo(L * 0.85f, -L * 0.05f); p.lineTo(L * 0.3f, -L * 0.05f); p.lineTo(L * 0.3f, L);
                p.lineTo(-L * 0.3f, L); p.lineTo(-L * 0.3f, -L * 0.05f); p.lineTo(-L * 0.85f, -L * 0.05f); p.closePath();
                double rot = switch (s) { case DOWN -> Math.PI; case LEFT -> -Math.PI / 2; case RIGHT -> Math.PI / 2; default -> 0; };
                var tx = new java.awt.geom.AffineTransform(); tx.translate(cx, cy); tx.rotate(rot);
                g.fill(tx.createTransformedShape(p));
            }
            case SHIFT -> {
                // the outlined upward arrow
                float L = u * 0.3f;
                GeneralPath p = new GeneralPath();
                p.moveTo(cx, cy - L); p.lineTo(cx + L * 0.9f, cy + L * 0.05f); p.lineTo(cx + L * 0.4f, cy + L * 0.05f); p.lineTo(cx + L * 0.4f, cy + L);
                p.lineTo(cx - L * 0.4f, cy + L); p.lineTo(cx - L * 0.4f, cy + L * 0.05f); p.lineTo(cx - L * 0.9f, cy + L * 0.05f); p.closePath();
                g.draw(p);
            }
            case ENTER -> {
                // down from the top right, then left, with an arrowhead
                float L = u * 0.28f;
                GeneralPath p = new GeneralPath();
                p.moveTo(cx + L * 0.9f, cy - L); p.lineTo(cx + L * 0.9f, cy + L * 0.25f); p.lineTo(cx - L * 0.8f, cy + L * 0.25f);
                g.draw(p);
                head(g, cx - L * 0.95f, cy + L * 0.25f, -1, 0, L * 0.5f);
            }
            case TAB -> {
                // an arrow to a bar
                float L = u * 0.3f;
                g.draw(new java.awt.geom.Line2D.Float(cx - L, cy, cx + L * 0.7f, cy));
                head(g, cx + L * 0.8f, cy, 1, 0, L * 0.55f);
                g.draw(new java.awt.geom.Line2D.Float(cx + L, cy - L * 0.6f, cx + L, cy + L * 0.6f));
            }
            case BACKSPACE -> {
                // the arrow-shaped plate with a cross in it
                float L = u * 0.26f, Wd = L * 1.9f;
                GeneralPath p = new GeneralPath();
                p.moveTo(cx - Wd, cy); p.lineTo(cx - Wd * 0.45f, cy - L); p.lineTo(cx + Wd, cy - L); p.lineTo(cx + Wd, cy + L); p.lineTo(cx - Wd * 0.45f, cy + L); p.closePath();
                g.draw(p);
                float k = L * 0.45f, mx = cx + Wd * 0.22f;
                g.draw(new java.awt.geom.Line2D.Float(mx - k, cy - k, mx + k, cy + k));
                g.draw(new java.awt.geom.Line2D.Float(mx - k, cy + k, mx + k, cy - k));
            }
            case SPACE -> {
                // the open bracket of the space bar
                float L = Math.min(room * 0.32f, u * 0.9f), d = u * 0.16f;
                GeneralPath p = new GeneralPath();
                p.moveTo(cx - L, cy - d * 0.6f); p.lineTo(cx - L, cy + d); p.lineTo(cx + L, cy + d); p.lineTo(cx + L, cy - d * 0.6f);
                g.draw(p);
            }
            default -> { }
        }
    }

    /** A filled arrowhead at (x, y) pointing along (dx, dy). */
    private static void head(Graphics2D g, float x, float y, float dx, float dy, float size) {
        float px = -dy, py = dx;
        GeneralPath p = new GeneralPath();
        p.moveTo(x + dx * size * 0.35f, y + dy * size * 0.35f);
        p.lineTo(x - dx * size * 0.65f + px * size * 0.6f, y - dy * size * 0.65f + py * size * 0.6f);
        p.lineTo(x - dx * size * 0.65f - px * size * 0.6f, y - dy * size * 0.65f - py * size * 0.6f);
        p.closePath();
        g.fill(p);
    }

    private static Font font(float size) {
        if (legendFont == null) {
            try (var in = KeyGlyphs.class.getResourceAsStream("/ui/fonts/HelveticaNeueBold.otf")) {
                legendFont = in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (Exception e) { legendFont = null; }
            if (legendFont == null) legendFont = new Font(Font.SANS_SERIF, Font.BOLD, 12);
        }
        return legendFont.deriveFont(size);
    }

    /** Halving steps then a last bilinear pass, so the oversampled cap reduces without aliasing. */
    private static BufferedImage shrink(BufferedImage img, int w, int h) {
        BufferedImage cur = img;
        while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) cur = scale(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        return cur.getWidth() == w && cur.getHeight() == h ? cur : scale(cur, w, h);
    }

    private static BufferedImage scale(BufferedImage img, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(img, 0, 0, w, h, null);
        g.dispose();
        return out;
    }
}
