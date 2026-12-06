package gui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.util.LinkedList;

/** Lista live e ngjarjeve: "P2 Ana was FIRST! +15", "P3 Bob answered wrong" ... */
public class FeedPanel extends JComponent {
    private static final int HEADER = 34, LINE_H = 40, MAX = 12;

    private static class Entry {
        final int number;     // -1 = mesazh sistemi
        final String name;
        final String text;
        final Color color;
        final long born = System.currentTimeMillis();

        Entry(int number, String name, String text, Color color) {
            this.number = number;
            this.name = name;
            this.text = text;
            this.color = color;
        }
    }

    private final LinkedList<Entry> entries = new LinkedList<>();
    private final Timer timer = new Timer(16, e -> {
        repaint();
        if (entries.isEmpty() || System.currentTimeMillis() - entries.getFirst().born > 500) ((Timer) e.getSource()).stop();
    });

    public FeedPanel() {
        setOpaque(false);
    }

    /** Ngjarje e nje lojtari (me avatarin e tij). */
    public void player(int number, String name, String text, Color color) {
        push(new Entry(number, name, text, color));
    }

    /** Mesazh i pergjithshem nga serveri. */
    public void system(String text, Color color) {
        push(new Entry(-1, null, text, color));
    }

    private void push(Entry e) {
        entries.addFirst(e);
        while (entries.size() > MAX) entries.removeLast();
        timer.start();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Theme.hq(g);
        int w = getWidth(), h = getHeight();
        g.setFont(Theme.font(Font.BOLD, 13f));
        g.setColor(Theme.MUTED);
        g.drawString("LIVE FEED", 4, 22);
        // pike e kuqe qe pulson si "LIVE"
        float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0));
        g.setColor(Theme.alpha(Theme.BAD, 120 + (int) (135 * pulse)));
        g.fill(new Ellipse2D.Float(g.getFontMetrics().stringWidth("LIVE FEED") + 12, 13, 8, 8));

        long now = System.currentTimeMillis();
        int y = HEADER;
        for (Entry e : entries) {
            if (y + LINE_H > h) break;
            float t = Math.min(1f, (now - e.born) / 350f);
            float ease = Theme.easeOut(t);
            Graphics2D lg = (Graphics2D) g.create();
            lg.translate((1 - ease) * 50, y);
            // rreshtat e vjeter zbehen pak
            int idx = entries.indexOf(e);
            Theme.setAlpha(lg, ease * Math.max(0.35f, 1f - idx * 0.09f));
            paintEntry(lg, e, w);
            lg.dispose();
            y += LINE_H;
        }
        g.dispose();
    }

    private void paintEntry(Graphics2D g, Entry e, int w) {
        float cy = LINE_H / 2f;
        float x;
        if (e.number >= 0) {
            Theme.avatar(g, e.number, 16, cy, 28, false);
            x = 38;
            g.setFont(Theme.font(Font.BOLD, 14f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(Theme.mix(Theme.player(e.number), Color.WHITE, 0.25f));
            String name = Theme.ellipsize(e.name, fm, 110);
            g.drawString(name, x, cy + 5);
            x += fm.stringWidth(name) + 6;
        } else {
            g.setColor(e.color);
            g.fill(new Ellipse2D.Float(10, cy - 4, 8, 8));
            x = 26;
        }
        g.setFont(Theme.font(e.number >= 0 ? Font.PLAIN : Font.ITALIC, 14f));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(e.number >= 0 ? e.color : Theme.MUTED);
        g.drawString(Theme.ellipsize(e.text, fm, (int) (w - x - 4)), x, cy + 5);
    }
}
