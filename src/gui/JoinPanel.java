package gui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.util.concurrent.ExecutionException;

/** Ekrani i pare: IP e serverit dhe emri i lojtarit. */
public class JoinPanel extends JPanel {
    private final ClientWindow window;
    private final JTextField host;
    private final JTextField name;
    private final Widgets.FancyButton join = new Widgets.FancyButton("JOIN THE BATTLE", Theme.ACCENT);
    private final JLabel error = Widgets.label(" ", Theme.font(Font.BOLD, 14f), Theme.BAD);
    private long shakeStart;
    private final Timer shakeTimer;
    private final JPanel card;

    public JoinPanel(ClientWindow window, String defaultHost, String defaultName) {
        super(new GridBagLayout());
        this.window = window;
        setOpaque(false);

        card = new Widgets.Card(null, 32) {
            @Override
            public void paint(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                long st = System.currentTimeMillis() - shakeStart;
                if (st < 500) g.translate(Math.sin(st / 20.0) * 14 * (1 - st / 500.0), 0);
                super.paint(g);
                g.dispose();
            }
        };
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(26, 40, 34, 40));
        shakeTimer = new Timer(16, e -> {
            card.repaint();
            if (System.currentTimeMillis() - shakeStart > 520) ((Timer) e.getSource()).stop();
        });

        host = Widgets.field(defaultHost == null || defaultHost.isEmpty() ? "localhost" : defaultHost, 18f);
        name = Widgets.field(defaultName == null ? "" : defaultName, 18f);

        add(card);
        Logo logo = new Logo();
        addRow(logo);
        card.add(Box.createVerticalStrut(18));
        addRow(Widgets.label("SERVER IP", Theme.font(Font.BOLD, 12f), Theme.MUTED));
        card.add(Box.createVerticalStrut(6));
        addRow(host);
        card.add(Box.createVerticalStrut(4));
        addRow(Widgets.label("Keep \"localhost\" if the server runs on this computer", Theme.font(Font.PLAIN, 12f), Theme.MUTED));
        card.add(Box.createVerticalStrut(16));
        addRow(Widgets.label("YOUR NAME", Theme.font(Font.BOLD, 12f), Theme.MUTED));
        card.add(Box.createVerticalStrut(6));
        addRow(name);
        card.add(Box.createVerticalStrut(4));
        addRow(Widgets.label("1-12 letters or digits, no spaces", Theme.font(Font.PLAIN, 12f), Theme.MUTED));
        card.add(Box.createVerticalStrut(12));
        addRow(error);
        card.add(Box.createVerticalStrut(10));
        join.setFont(Theme.display(18f));
        addRow(join);

        host.addActionListener(e -> name.requestFocusInWindow());
        name.addActionListener(e -> doJoin());
        join.addActionListener(e -> doJoin());
        SwingUtilities.invokeLater(name::requestFocusInWindow);
    }

    private void addRow(JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        Dimension pref = c.getPreferredSize();
        int height = c instanceof JTextField ? 54 : (c instanceof Widgets.FancyButton ? 62 : pref.height);
        c.setPreferredSize(new Dimension(420, height));
        c.setMaximumSize(new Dimension(420, height));
        card.add(c);
    }

    private void fail(String message) {
        error.setText(message);
        shakeStart = System.currentTimeMillis();
        shakeTimer.start();
    }

    private void setBusy(boolean busy) {
        join.setEnabled(!busy);
        host.setEnabled(!busy);
        name.setEnabled(!busy);
        join.setText(busy ? "CONNECTING..." : "JOIN THE BATTLE");
    }

    public void reset(String message) {
        setBusy(false);
        error.setText(message == null ? " " : message);
        SwingUtilities.invokeLater(name::requestFocusInWindow);
    }

    private void doJoin() {
        if (!join.isEnabled()) return;
        String h = host.getText().trim();
        if (h.isEmpty()) h = "localhost";
        String n = name.getText().trim();
        if (!n.matches("[A-Za-z0-9_]{1,12}")) {
            fail("Name must be 1-12 letters/digits, no spaces.");
            return;
        }
        error.setText(" ");
        setBusy(true);
        GameClient client = new GameClient(h, n);
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return client.join();
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    window.startGame(client, n, get());
                } catch (ExecutionException e) {
                    fail(e.getCause() == null ? "Could not join." : e.getCause().getMessage());
                } catch (InterruptedException e) {
                    fail("Interrupted.");
                }
            }
        }.execute();
    }

    /** Titulli me avataret P1-P4 qe kercejne. */
    private static class Logo extends JComponent {
        private final Timer timer = new Timer(33, e -> repaint());

        Logo() {
            setPreferredSize(new Dimension(420, 170));
            timer.start();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Theme.hq(g);
            int w = getWidth();
            long now = System.currentTimeMillis();
            for (int i = 0; i < 4; i++) {
                float x = w / 2f + (i - 1.5f) * 70;
                float y = 40 + (float) Math.sin(now / 350.0 + i * 1.1) * 7;
                Theme.avatar(g, i + 1, x, y, 52, true);
            }
            g.setFont(Theme.display(50f));
            FontMetrics fm = g.getFontMetrics();
            String title = "TASK BATTLE";
            int tw = fm.stringWidth(title);
            float shift = (float) ((now / 12) % (tw * 2)) - tw / 2f;
            g.setPaint(new GradientPaint((w - tw) / 2f + shift, 0, Theme.ACCENT2,
                    (w - tw) / 2f + shift + tw / 2f, 0, Theme.ACCENT, true));
            g.drawString(title, (w - tw) / 2f, 128);
            g.setFont(Theme.font(Font.PLAIN, 15f));
            g.setColor(Theme.MUTED);
            Theme.centered(g, "Answer fastest. Beat your friends.", w / 2.0, 156);
            g.dispose();
        }
    }
}
