package gui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tabela e lojtareve: cdo lojtar me avatarin dhe ngjyren e vet (P1, P2, ...),
 * piket qe numerohen lart, shirit progresi dhe rreshta qe levizin kur ndryshon renditja.
 */
public class ScoreboardPanel extends JComponent {
    private static final int HEADER = 46, GAP = 8, MAX_ROW = 64, MIN_ROW = 42;

    private static class Row {
        String name;
        int number;
        int score;
        float shown;      // piket qe shfaqen (numerohen drejt 'score')
        float y = -1;     // pozicioni aktual (animohet drejt vendit te ri)
        float flash;      // ndricim kur merr pike
        float appear;     // shfaqja e rreshtit te ri
    }

    private final Map<String, Row> rows = new LinkedHashMap<>();
    private final String me;
    private final String title;
    private final Timer timer = new Timer(16, e -> animate());

    public ScoreboardPanel(String me, String title) {
        this.me = me;
        this.title = title;
        setOpaque(false);
    }

    // ---------------------- Te dhenat ----------------------

    /** Lista e lojtareve: emri -> numri (P1, P2 ...). */
    public void setPlayers(Map<String, Integer> numbers) {
        rows.keySet().retainAll(numbers.keySet());
        for (Map.Entry<String, Integer> e : numbers.entrySet()) {
            Row r = rows.get(e.getKey());
            if (r == null) {
                r = new Row();
                r.name = e.getKey();
                rows.put(r.name, r);
            }
            r.number = e.getValue();
        }
        kick();
    }

    public void setScore(String name, int score) {
        Row r = rows.get(name);
        if (r != null && r.score != score) {
            if (score > r.score) r.flash = 1f;
            r.score = score;
            kick();
        }
    }

    public void setScores(Map<String, Integer> scores) {
        for (Map.Entry<String, Integer> e : scores.entrySet()) setScore(e.getKey(), e.getValue());
    }

    public void addPoints(String name, int points) {
        Row r = rows.get(name);
        if (r == null) return;
        r.score += points;
        r.flash = 1f;
        kick();
    }

    public void resetScores() {
        for (Row r : rows.values()) r.score = 0;
        kick();
    }

    public int scoreOf(String name) {
        Row r = rows.get(name);
        return r == null ? 0 : r.score;
    }

    /** Renditja aktuale (emrat), i pari ka me shume pike. */
    public List<String> ranking() {
        List<String> names = new ArrayList<>();
        for (Row r : sorted()) names.add(r.name);
        return names;
    }

    public int rankOf(String name) {
        return ranking().indexOf(name) + 1;
    }

    public int playerCount() {
        return rows.size();
    }

    private List<Row> sorted() {
        List<Row> list = new ArrayList<>(rows.values());
        list.sort((a, b) -> a.score != b.score ? b.score - a.score : a.number - b.number);
        return list;
    }

    // ---------------------- Animimi ----------------------

    private void kick() {
        if (!timer.isRunning()) timer.start();
        repaint();
    }

    private int rowHeight() {
        int n = Math.max(1, rows.size());
        int avail = getHeight() - HEADER;
        int h = avail / n - GAP;
        return Math.max(MIN_ROW, Math.min(MAX_ROW, h));
    }

    private void animate() {
        boolean busy = false;
        int rh = rowHeight();
        int i = 0;
        for (Row r : sorted()) {
            float target = HEADER + i * (rh + GAP);
            i++;
            if (r.y < 0) r.y = target + 40;
            float dy = target - r.y;
            if (Math.abs(dy) > 0.5f) { r.y += dy * 0.16f; busy = true; } else r.y = target;
            float ds = r.score - r.shown;
            if (Math.abs(ds) > 0.05f) { r.shown += ds * 0.12f; busy = true; } else r.shown = r.score;
            if (r.flash > 0) { r.flash = Math.max(0, r.flash - 0.015f); busy = true; }
            if (r.appear < 1) { r.appear = Math.min(1, r.appear + 0.05f); busy = true; }
        }
        repaint();
        if (!busy) timer.stop();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(300, HEADER + Math.max(1, rows.size()) * (MAX_ROW + GAP));
    }

    // ---------------------- Vizatimi ----------------------

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Theme.hq(g);
        int w = getWidth();

        g.setFont(Theme.font(Font.BOLD, 13f));
        g.setColor(Theme.MUTED);
        g.drawString(title, 4, 22);
        String count = rows.size() + (rows.size() == 1 ? " player" : " players");
        FontMetrics fm0 = g.getFontMetrics();
        g.drawString(count, w - fm0.stringWidth(count) - 4, 22);

        if (rows.isEmpty()) {
            g.setFont(Theme.font(Font.ITALIC, 14f));
            g.drawString("Nobody here yet...", 4, HEADER + 20);
            g.dispose();
            return;
        }

        List<Row> order = sorted();
        int maxScore = 1;
        for (Row r : order) maxScore = Math.max(maxScore, r.score);
        int rh = rowHeight();

        for (int rank = 0; rank < order.size(); rank++) {
            Row r = order.get(rank);
            if (r.y < 0) continue;
            Graphics2D rg = (Graphics2D) g.create();
            Theme.setAlpha(rg, r.appear);
            rg.translate((1 - Theme.easeOut(r.appear)) * 30, r.y);
            paintRow(rg, r, rank + 1, rank == 0 && r.score > 0, w, rh, maxScore);
            rg.dispose();
        }
        g.dispose();
    }

    private void paintRow(Graphics2D g, Row r, int rank, boolean leader, int w, int h, int maxScore) {
        Color c = Theme.player(r.number);
        boolean isMe = r.name.equals(me);
        RoundRectangle2D box = new RoundRectangle2D.Float(0, 0, w - 1, h, 18, 18);

        g.setPaint(new GradientPaint(0, 0, Theme.alpha(c, 40 + (int) (110 * r.flash)), w, 0, Theme.alpha(c, 8)));
        g.fill(box);
        g.setColor(isMe ? c : Theme.alpha(c, 70));
        g.setStroke(new BasicStroke(isMe ? 2.2f : 1.2f));
        g.draw(box);
        // shirit me ngjyren e lojtarit ne te majte
        g.setColor(c);
        g.fill(new RoundRectangle2D.Float(0, 8, 5, h - 16, 5, 5));

        // renditja
        g.setFont(Theme.display(15f));
        g.setColor(rank == 1 && leader ? Theme.GOLD : Theme.MUTED);
        g.drawString(String.valueOf(rank), 14, h / 2f + 6);

        // avatari
        float d = h - 18;
        float ax = 34 + d / 2, ay = h / 2f;
        Theme.avatar(g, r.number, ax, ay, d, r.flash > 0.05f || leader);
        if (leader) Theme.paintCrown(g, ax - 10, ay - d / 2 - 11, 20, 13);

        // emri + YOU
        float nx = ax + d / 2 + 12;
        g.setFont(Theme.font(Font.BOLD, h > 50 ? 16f : 14f));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(Theme.TEXT);
        String name = Theme.ellipsize(r.name, fm, (int) (w - nx - 80 - (isMe ? 44 : 0)));
        float nameY = h * 0.45f + 2;
        g.drawString(name, nx, nameY);
        if (isMe) {
            float yx = nx + fm.stringWidth(name) + 8;
            g.setColor(c);
            g.fill(new RoundRectangle2D.Float(yx, nameY - 13, 36, 17, 9, 9));
            g.setFont(Theme.font(Font.BOLD, 11f));
            g.setColor(Color.WHITE);
            g.drawString("YOU", yx + 7, nameY);
        }

        // shiriti i progresit
        float bx = nx, by = h * 0.66f, bw = w - nx - 80, bh = 6;
        g.setColor(Theme.alpha(Color.WHITE, 22));
        g.fill(new RoundRectangle2D.Float(bx, by, bw, bh, bh, bh));
        float frac = Math.max(0, Math.min(1, r.shown / maxScore));
        if (frac > 0) {
            g.setPaint(new GradientPaint(bx, 0, c, bx + bw, 0, Theme.mix(c, Color.WHITE, 0.4f)));
            g.fill(new RoundRectangle2D.Float(bx, by, Math.max(bh, bw * frac), bh, bh, bh));
        }

        // piket
        String pts = String.valueOf(Math.round(r.shown));
        g.setFont(Theme.display(h > 50 ? 24f : 19f));
        fm = g.getFontMetrics();
        g.setColor(r.flash > 0.05f ? Theme.mix(Color.WHITE, c, r.flash) : Theme.TEXT);
        g.drawString(pts, w - 16 - fm.stringWidth(pts), h / 2f + 4);
        g.setFont(Theme.font(Font.PLAIN, 11f));
        g.setColor(Theme.MUTED);
        FontMetrics fs = g.getFontMetrics();
        g.drawString("pts", w - 16 - fs.stringWidth("pts"), h / 2f + 18);
    }
}
