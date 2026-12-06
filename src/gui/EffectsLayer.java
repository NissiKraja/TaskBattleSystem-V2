package gui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Shtresa e efekteve (glass pane): ndricime, tekst qe fluturon, banera, njoftime dhe konfeti.
 * Nuk kap klikimet e mouse-it, ato kalojne te komponentet poshte.
 */
public class EffectsLayer extends JComponent {

    private abstract static class Fx {
        final long start = System.currentTimeMillis();
        long duration;
        abstract void paint(Graphics2D g, float t, int w, int h);
    }

    private final List<Fx> effects = new ArrayList<>();
    private final List<Fx> toasts = new ArrayList<>();
    private final Timer timer = new Timer(16, e -> tick());
    private final Random random = new Random();

    public EffectsLayer() {
        setOpaque(false);
    }

    @Override
    public boolean contains(int x, int y) {
        return false; // klikimet kalojne poshte
    }

    private void add(Fx fx) {
        effects.add(fx);
        if (!timer.isRunning()) timer.start();
        repaint();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        effects.removeIf(f -> now - f.start > f.duration);
        toasts.removeIf(f -> now - f.start > f.duration);
        if (effects.isEmpty()) timer.stop();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Theme.hq(g);
        long now = System.currentTimeMillis();
        for (Fx f : new ArrayList<>(effects)) {
            float t = Math.min(1f, (now - f.start) / (float) f.duration);
            Graphics2D gg = (Graphics2D) g.create();
            f.paint(gg, t, getWidth(), getHeight());
            gg.dispose();
        }
        g.dispose();
    }

    /** Ndricim i shkurter i ekranit nga anet (jeshile = sakte, e kuqe = gabim). */
    public void flash(Color c) {
        add(new Fx() {
            { duration = 700; }
            @Override void paint(Graphics2D g, float t, int w, int h) {
                int a = (int) (150 * (1 - Theme.easeOut(t)));
                float r = Math.max(w, h) * 0.8f;
                g.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, h / 2f), r,
                        new float[]{0.3f, 1f}, new Color[]{Theme.alpha(c, 0), Theme.alpha(c, a)}));
                g.fillRect(0, 0, w, h);
            }
        });
    }

    /** Tekst i madh qe ngrihet lart dhe zhduket (p.sh. "+15"). */
    public void floatText(String text, Color c, int x, int y) {
        add(new Fx() {
            { duration = 1400; }
            @Override void paint(Graphics2D g, float t, int w, int h) {
                float scale = 0.5f + 0.6f * Theme.easeOutBack(Math.min(1, t * 2.5f));
                float alpha = t < 0.6f ? 1f : 1f - (t - 0.6f) / 0.4f;
                float yy = y - 110 * Theme.easeOut(t);
                g.translate(x, yy);
                g.scale(scale, scale);
                g.setFont(Theme.display(64f));
                FontMetrics fm = g.getFontMetrics();
                float tx = -fm.stringWidth(text) / 2f;
                Theme.setAlpha(g, alpha);
                Theme.glow(g, 0, -20, 110, Theme.alpha(c, 90));
                g.setColor(new Color(0, 0, 0, 120));
                g.drawString(text, tx + 3, 4);
                g.setColor(c);
                g.drawString(text, tx, 0);
            }
        });
    }

    /** Shirit horizontal ne mes te ekranit, me tekst te madh (p.sh. "ROUND 3"). */
    public void banner(String big, String small, Color c, long durationMs) {
        add(new Fx() {
            { duration = durationMs; }
            @Override void paint(Graphics2D g, float t, int w, int h) {
                float in = Theme.easeOut(Math.min(1, t / 0.18f));
                float out = t > 0.75f ? (t - 0.75f) / 0.25f : 0;
                float appear = in * (1 - out);
                if (appear <= 0) return;
                int bh = 150;
                float cy = h * 0.45f;
                float bw = w * appear;
                Theme.setAlpha(g, appear);
                g.setPaint(new GradientPaint(0, cy - bh / 2f, Theme.alpha(Theme.mix(c, Color.BLACK, 0.35f), 225),
                        0, cy + bh / 2f, Theme.alpha(Theme.mix(c, Color.BLACK, 0.6f), 225)));
                g.fill(new Rectangle2D.Float((w - bw) / 2f, cy - bh / 2f, bw, bh));
                g.setColor(Theme.alpha(c, 255));
                g.fill(new Rectangle2D.Float((w - bw) / 2f, cy - bh / 2f, bw, 3));
                g.fill(new Rectangle2D.Float((w - bw) / 2f, cy + bh / 2f - 3, bw, 3));

                float slide = (1 - in) * 120 - out * 120;
                g.setFont(Theme.display(62f));
                FontMetrics fm = g.getFontMetrics();
                float tx = (w - fm.stringWidth(big)) / 2f + slide;
                g.setColor(new Color(0, 0, 0, 110));
                g.drawString(big, tx + 3, cy + (small == null ? 22 : 8) + 3);
                g.setColor(Color.WHITE);
                g.drawString(big, tx, cy + (small == null ? 22 : 8));
                if (small != null) {
                    g.setFont(Theme.font(java.awt.Font.BOLD, 20f));
                    g.setColor(Theme.mix(c, Color.WHITE, 0.55f));
                    Theme.centered(g, small, w / 2.0 - slide, cy + 46);
                }
            }
        });
    }

    /** Njoftim i vogel lart ne mes, qe rreshqet poshte dhe zhduket. */
    public void toast(String text, Color c) {
        Fx fx = new Fx() {
            { duration = 3200; }
            @Override void paint(Graphics2D g, float t, int w, int h) {
                int slot = toasts.indexOf(this);
                if (slot < 0) return;
                float in = Theme.easeOutBack(Math.min(1, t / 0.12f));
                float out = t > 0.85f ? (t - 0.85f) / 0.15f : 0;
                g.setFont(Theme.font(java.awt.Font.BOLD, 15f));
                FontMetrics fm = g.getFontMetrics();
                int tw = fm.stringWidth(text) + 56, th = 40;
                float x = (w - tw) / 2f;
                float y = -th + (th + 16 + slot * (th + 8)) * in - out * 20;
                Theme.setAlpha(g, 1 - out);
                g.setColor(new Color(0, 0, 0, 90));
                g.fill(new RoundRectangle2D.Float(x, y + 3, tw, th, th, th));
                g.setColor(new Color(0x1E2248));
                g.fill(new RoundRectangle2D.Float(x, y, tw, th, th, th));
                g.setColor(c);
                g.setStroke(new BasicStroke(1.6f));
                g.draw(new RoundRectangle2D.Float(x, y, tw, th, th, th));
                g.fill(new Ellipse2D.Float(x + 16, y + th / 2f - 5, 10, 10));
                g.setColor(Theme.TEXT);
                g.drawString(text, x + 36, y + (th - fm.getHeight()) / 2f + fm.getAscent());
            }
        };
        toasts.add(fx);
        while (toasts.size() > 3) toasts.remove(0);
        add(fx);
    }

    /** Konfeti qe bie nga lart me ngjyrat e dhena. */
    public void confetti(Color[] colors, int count) {
        int w = Math.max(400, getWidth()), h = Math.max(300, getHeight());
        float[][] p = new float[count][8];
        for (float[] q : p) {
            q[0] = random.nextFloat() * w;                 // x
            q[1] = -random.nextFloat() * h * 0.6f - 20;    // y
            q[2] = (random.nextFloat() - 0.5f) * 80;       // vx
            q[3] = 140 + random.nextFloat() * 220;         // vy
            q[4] = random.nextFloat() * 6.28f;             // kendi
            q[5] = (random.nextFloat() - 0.5f) * 10;       // rrotullimi
            q[6] = 6 + random.nextFloat() * 8;             // madhesia
            q[7] = random.nextInt(colors.length);          // ngjyra
        }
        add(new Fx() {
            { duration = 6500; }
            @Override void paint(Graphics2D g, float t, int ww, int hh) {
                float s = t * duration / 1000f;
                float alpha = t > 0.8f ? 1 - (t - 0.8f) / 0.2f : 1;
                Theme.setAlpha(g, alpha);
                AffineTransform base = g.getTransform();
                for (float[] q : p) {
                    float x = q[0] + q[2] * s + (float) Math.sin(s * 3 + q[4]) * 18;
                    float y = q[1] + q[3] * s;
                    if (y > hh + 20) continue;
                    g.setTransform(base);
                    g.translate(x, y);
                    g.rotate(q[4] + q[5] * s);
                    g.scale(1, Math.cos(s * 5 + q[4]));
                    g.setColor(colors[(int) q[7]]);
                    if (((int) q[7]) % 3 == 0) g.fill(new Ellipse2D.Float(-q[6] / 2, -q[6] / 2, q[6], q[6]));
                    else g.fill(new Rectangle2D.Float(-q[6] / 2, -q[6] / 4, q[6], q[6] / 2));
                }
                g.setTransform(base);
            }
        });
    }
}
