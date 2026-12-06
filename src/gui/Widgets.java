package gui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.Rectangle;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

/** Komponentet Swing me stil te vetin (butona, fusha teksti, karta). */
public final class Widgets {
    private Widgets() {}

    /** Buton me gradient, qe ngrihet pak dhe ndricon kur kalon mouse-i siper. */
    public static class FancyButton extends JButton {
        private Color base;
        private float hover;
        private boolean over;
        private final Timer anim;

        public FancyButton(String text, Color base) {
            super(text);
            this.base = base;
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setForeground(Color.WHITE);
            setFont(Theme.font(Font.BOLD, 16f));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(14, 28, 14, 28));
            anim = new Timer(16, null);
            anim.addActionListener(e -> {
                float target = over && isEnabled() ? 1f : 0f;
                hover += (target - hover) * 0.22f;
                if (Math.abs(target - hover) < 0.01f) {
                    hover = target;
                    anim.stop();
                }
                repaint();
            });
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { over = true; anim.start(); }
                @Override public void mouseExited(MouseEvent e) { over = false; anim.start(); }
            });
        }

        public void setBase(Color c) {
            base = c;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Theme.hq(g);
            int w = getWidth(), h = getHeight();
            boolean pressed = getModel().isArmed() && getModel().isPressed();
            float in = pressed ? 2f : 0f;
            float lift = hover * 2f;
            Color c = isEnabled() ? base : Theme.mix(base, Theme.CARD, 0.7f);
            float m = 4;
            float arc = Math.min(20, h - 2 * m);
            RoundRectangle2D shape = new RoundRectangle2D.Float(m + in, m + in - lift, w - 2 * m - 2 * in, h - 2 * m - 2 * in, arc, arc);
            RoundRectangle2D shadow = new RoundRectangle2D.Float(m + in, m + in + 3, w - 2 * m - 2 * in, h - 2 * m - 2 * in, arc, arc);
            g.setColor(new Color(0, 0, 0, 70 + (int) (40 * hover)));
            g.fill(shadow);
            g.setPaint(new GradientPaint(0, 0, Theme.mix(c, Color.WHITE, 0.15f + 0.2f * hover), 0, h, Theme.mix(c, Color.BLACK, 0.2f)));
            g.fill(shape);
            g.setColor(Theme.alpha(Color.WHITE, 45 + (int) (60 * hover)));
            g.setStroke(new BasicStroke(1.2f));
            g.draw(shape);

            g.setFont(getFont());
            FontMetrics fm = g.getFontMetrics();
            String t = getText();
            g.setColor(isEnabled() ? getForeground() : Theme.alpha(Color.WHITE, 110));
            float tx = (w - fm.stringWidth(t)) / 2f;
            float ty = (h - fm.getHeight()) / 2f + fm.getAscent() - lift + in;
            g.drawString(t, tx, ty);
            g.dispose();
        }
    }

    /** Fushe teksti e erret me kende te rrumbullakta, qe ndricon kur ka fokus. */
    public static JTextField field(String text, float fontSize) {
        JTextField f = new JTextField(text) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                Theme.hq(g);
                int w = getWidth(), h = getHeight();
                g.setColor(isEnabled() ? new Color(0x10122A) : new Color(0x15172F));
                g.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, 18, 18));
                boolean focus = hasFocus() && isEnabled();
                g.setColor(focus ? Theme.ACCENT : Theme.LINE);
                g.setStroke(new BasicStroke(focus ? 2f : 1.2f));
                g.draw(new RoundRectangle2D.Float(1, 1, w - 3, h - 3, 18, 18));
                g.dispose();
                super.paintComponent(g0);
            }
        };
        f.setOpaque(false);
        f.setForeground(Theme.TEXT);
        f.setDisabledTextColor(Theme.MUTED);
        f.setCaretColor(Theme.ACCENT2);
        f.setFont(Theme.font(Font.PLAIN, fontSize));
        f.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));
        f.setSelectionColor(Theme.alpha(Theme.ACCENT, 150));
        f.setSelectedTextColor(Color.WHITE);
        f.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { f.repaint(); }
            @Override public void focusLost(FocusEvent e) { f.repaint(); }
        });
        return f;
    }

    /** Scrollbar i holle dhe i erret, pa shigjeta. */
    public static void styleScroll(JScrollPane scroll, Color track) {
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(track);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getVerticalScrollBar().setPreferredSize(new java.awt.Dimension(10, 10));
        scroll.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override protected void configureScrollBarColors() {
                thumbColor = new Color(255, 255, 255, 60);
                trackColor = track;
            }
            @Override protected JButton createDecreaseButton(int o) { return zeroButton(); }
            @Override protected JButton createIncreaseButton(int o) { return zeroButton(); }
            @Override protected void paintThumb(Graphics g0, JComponent c, Rectangle r) {
                Graphics2D g = (Graphics2D) g0.create();
                Theme.hq(g);
                g.setColor(thumbColor);
                g.fill(new RoundRectangle2D.Float(r.x + 2, r.y + 2, r.width - 4, r.height - 4, 8, 8));
                g.dispose();
            }
            @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
                g.setColor(trackColor);
                g.fillRect(r.x, r.y, r.width, r.height);
            }
        });
    }

    private static JButton zeroButton() {
        JButton b = new JButton();
        b.setPreferredSize(new java.awt.Dimension(0, 0));
        b.setMinimumSize(new java.awt.Dimension(0, 0));
        b.setMaximumSize(new java.awt.Dimension(0, 0));
        return b;
    }

    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /** Panel "xhami": sfond i tejdukshem me kende te rrumbullakta. */
    public static class Card extends JPanel {
        private final int arc;

        public Card(LayoutManager layout, int arc) {
            super(layout);
            this.arc = arc;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Theme.hq(g);
            int w = getWidth(), h = getHeight();
            g.setPaint(new GradientPaint(0, 0, Theme.alpha(Color.WHITE, 16), 0, h, Theme.alpha(Color.WHITE, 7)));
            g.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, arc, arc));
            g.setColor(Theme.LINE);
            g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 2, h - 2, arc, arc));
            g.dispose();
        }
    }
}
