package gui;

import common.TaskType;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/** Ngjyrat, fontet dhe vizatimet e perbashketa te GUI-t (avataret, kurora, etj.). */
public final class Theme {
    private Theme() {}

    public static final Color BG_TOP = new Color(0x0C0E22);
    public static final Color BG_BOTTOM = new Color(0x1A1340);
    public static final Color CARD = new Color(0x191C3A);
    public static final Color CARD_LIGHT = new Color(0x232850);
    public static final Color LINE = new Color(255, 255, 255, 30);
    public static final Color TEXT = new Color(0xF1F2FF);
    public static final Color MUTED = new Color(0x9BA1CC);
    public static final Color ACCENT = new Color(0x7C5CFF);
    public static final Color ACCENT2 = new Color(0x00D1FF);
    public static final Color GOOD = new Color(0x2EE59D);
    public static final Color BAD = new Color(0xFF4D6D);
    public static final Color WARN = new Color(0xFFC145);
    public static final Color GOLD = new Color(0xFFD25A);

    /** Cdo lojtar ka ngjyren e vet: P1 roze, P2 blu, P3 jeshile ... */
    private static final Color[] PLAYER = {
            new Color(0xFF4F8B), // P1
            new Color(0x3D9BFF), // P2
            new Color(0x2EE59D), // P3
            new Color(0xFFA91F), // P4
            new Color(0xB16BFF), // P5
            new Color(0x00DCCB), // P6
            new Color(0xFF7043), // P7
            new Color(0xC3EE2E), // P8
    };

    public static Color player(int number) {
        if (number <= 0) return MUTED;
        return PLAYER[(number - 1) % PLAYER.length];
    }

    public static Color[] allPlayerColors() {
        return PLAYER.clone();
    }

    public static Color type(TaskType t) {
        if (t == null) return ACCENT;
        switch (t) {
            case REVERSE: return new Color(0xFF6FB5);
            case PALINDROME: return new Color(0x9B8CFF);
            case PRIME: return new Color(0xFFB020);
            case SORT: return new Color(0x3DA5FF);
            case WORD_COUNT: return new Color(0x2EE59D);
            case ARITHMETIC: return new Color(0xFF7A45);
            default: return new Color(0x00D1FF);
        }
    }

    public static String typeLabel(TaskType t) {
        if (t == null) return "TASK";
        switch (t) {
            case REVERSE: return "SECRET MESSAGE";
            case PALINDROME: return "PALINDROME";
            case PRIME: return "PRIME NUMBER";
            case SORT: return "SORTING";
            case WORD_COUNT: return "WORD COUNT";
            case ARITHMETIC: return "MATH";
            default: return "TRIVIA";
        }
    }

    // ---------------------- Fontet ----------------------

    private static final String FAMILY = pick("Segoe UI", "Inter", "Helvetica Neue", "Arial");
    private static final String DISPLAY = pick("Segoe UI Black", "Segoe UI", "Arial Black", "Arial");
    private static final String MONO = pick("Cascadia Mono", "Consolas", "Courier New");

    /** Font me gjeresi fikse per kodet, numrat dhe log-un. */
    public static Font mono(int style, float size) {
        return new Font(MONO, style, Math.round(size)).deriveFont(size);
    }

    private static String pick(String... wanted) {
        String[] names = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String w : wanted) {
            for (String n : names) if (n.equalsIgnoreCase(w)) return n;
        }
        return Font.SANS_SERIF;
    }

    public static Font font(int style, float size) {
        return new Font(FAMILY, style, Math.round(size)).deriveFont(size);
    }

    /** Font i trashe per titujt dhe numrat e medhenj. */
    public static Font display(float size) {
        return new Font(DISPLAY, Font.BOLD, Math.round(size)).deriveFont(size);
    }

    // ---------------------- Ndihmesat ----------------------

    public static void hq(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    public static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }

    public static Color mix(Color a, Color b, float t) {
        t = clamp01(t);
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    public static float clamp01(float t) {
        return t < 0 ? 0 : (t > 1 ? 1 : t);
    }

    public static float easeOut(float t) {
        t = clamp01(t);
        float u = 1 - t;
        return 1 - u * u * u;
    }

    public static float easeOutBack(float t) {
        t = clamp01(t);
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    public static void setAlpha(Graphics2D g, float a) {
        g.setComposite(AlphaComposite.SrcOver.derive(clamp01(a)));
    }

    // ---------------------- Vizatimet ----------------------

    public static void paintBackground(Graphics2D g, int w, int h) {
        g.setPaint(new GradientPaint(0, 0, BG_TOP, 0, h, BG_BOTTOM));
        g.fillRect(0, 0, w, h);
        float big = Math.max(w, h);
        glow(g, w * 0.12f, h * 0.15f, big * 0.45f, alpha(ACCENT, 60));
        glow(g, w * 0.92f, h * 0.9f, big * 0.5f, alpha(ACCENT2, 38));
        glow(g, w * 0.6f, h * 0.05f, big * 0.25f, alpha(new Color(0xFF4F8B), 26));
    }

    /** Nje "drite" e rrumbullaket qe zbehet nga qendra. */
    public static void glow(Graphics2D g, float cx, float cy, float r, Color c) {
        if (r <= 0) return;
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r,
                new float[]{0f, 1f}, new Color[]{c, alpha(c, 0)}));
        g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
    }

    /** Avatari i lojtarit: rreth me ngjyren e tij dhe "P1", "P2"... ne mes. */
    public static void avatar(Graphics2D g, int number, double cx, double cy, double d, boolean glow) {
        Color c = player(number);
        if (glow) glow(g, (float) cx, (float) cy, (float) (d * 0.95), alpha(c, 130));
        Ellipse2D circle = new Ellipse2D.Double(cx - d / 2, cy - d / 2, d, d);
        g.setPaint(new GradientPaint((float) (cx - d / 2), (float) (cy - d / 2), mix(c, Color.WHITE, 0.3f),
                (float) (cx + d / 2), (float) (cy + d / 2), mix(c, Color.BLACK, 0.25f)));
        g.fill(circle);
        g.setColor(alpha(Color.WHITE, 110));
        g.setStroke(new BasicStroke((float) Math.max(1.5, d / 24)));
        g.draw(circle);
        String label = number > 0 ? "P" + number : "?";
        g.setFont(display((float) (d * 0.36)));
        FontMetrics fm = g.getFontMetrics();
        float tx = (float) (cx - fm.stringWidth(label) / 2.0);
        float ty = (float) (cy + (fm.getAscent() - fm.getDescent()) / 2.0);
        g.setColor(new Color(0, 0, 0, 80));
        g.drawString(label, tx, ty + (float) Math.max(1, d / 40));
        g.setColor(Color.WHITE);
        g.drawString(label, tx, ty);
    }

    public static Shape crown(double x, double y, double w, double h) {
        Path2D p = new Path2D.Double();
        p.moveTo(x, y + h);
        p.lineTo(x, y + h * 0.3);
        p.lineTo(x + w * 0.27, y + h * 0.62);
        p.lineTo(x + w * 0.5, y);
        p.lineTo(x + w * 0.73, y + h * 0.62);
        p.lineTo(x + w, y + h * 0.3);
        p.lineTo(x + w, y + h);
        p.closePath();
        return p;
    }

    public static void paintCrown(Graphics2D g, double x, double y, double w, double h) {
        Shape s = crown(x, y, w, h);
        g.setPaint(new GradientPaint((float) x, (float) y, new Color(0xFFF1A8), (float) x, (float) (y + h), new Color(0xF5A623)));
        g.fill(s);
        g.setColor(new Color(0x9A6A00));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(s);
    }

    public static Shape check(double x, double y, double w, double h) {
        Path2D p = new Path2D.Double();
        p.moveTo(x, y + h * 0.55);
        p.lineTo(x + w * 0.38, y + h);
        p.lineTo(x + w, y);
        return p;
    }

    public static Shape cross(double x, double y, double w, double h) {
        Path2D p = new Path2D.Double();
        p.moveTo(x, y);
        p.lineTo(x + w, y + h);
        p.moveTo(x + w, y);
        p.lineTo(x, y + h);
        return p;
    }

    public static Shape star(double cx, double cy, double outer, double inner) {
        Path2D p = new Path2D.Double();
        for (int i = 0; i < 10; i++) {
            double r = i % 2 == 0 ? outer : inner;
            double a = -Math.PI / 2 + i * Math.PI / 5;
            double x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.closePath();
        return p;
    }

    /** Shkruan tekstin me qendren ne cx. */
    public static void centered(Graphics2D g, String s, double cx, double baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(s, (float) (cx - fm.stringWidth(s) / 2.0), (float) baseline);
    }

    /** Ndan tekstin ne rreshta qe te hyje ne gjeresine e dhene. */
    public static List<String> wrap(String text, FontMetrics fm, int width) {
        List<String> lines = new ArrayList<>();
        if (text == null) return lines;
        for (String para : text.split("\n")) {
            String[] words = para.trim().split("\\s+");
            StringBuilder line = new StringBuilder();
            for (String w : words) {
                if (w.isEmpty()) continue;
                // fjale shume e gjate: ndaje me force
                while (fm.stringWidth(w) > width && w.length() > 1) {
                    int cut = w.length() - 1;
                    while (cut > 1 && fm.stringWidth(w.substring(0, cut)) > width) cut--;
                    if (line.length() > 0) { lines.add(line.toString()); line.setLength(0); }
                    lines.add(w.substring(0, cut));
                    w = w.substring(cut);
                }
                String test = line.length() == 0 ? w : line + " " + w;
                if (fm.stringWidth(test) > width && line.length() > 0) {
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(w);
                } else {
                    line.setLength(0);
                    line.append(test);
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }

    /** Shkurton tekstin me "..." nese nuk hyn. */
    public static String ellipsize(String s, FontMetrics fm, int width) {
        if (fm.stringWidth(s) <= width) return s;
        String dots = "...";
        int end = s.length();
        while (end > 0 && fm.stringWidth(s.substring(0, end) + dots) > width) end--;
        return s.substring(0, end) + dots;
    }
}
