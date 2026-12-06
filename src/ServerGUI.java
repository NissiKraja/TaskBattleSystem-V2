import common.ScoreRemote;
import common.ServiceLauncher;
import gateway.GatewayService;
import gui.ScoreboardPanel;
import gui.Theme;
import gui.Widgets;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SERVER GUI - nis te tre sherbimet e serverit (Score, Gateway, Task) me nje klikim
 * dhe tregon IP-te, lojtaret me numrat e tyre, piket live dhe log-un me ngjyra.
 *
 * Secili sherbim eshte nje proces Java me vete dhe komunikojne vetem me socket + RMI.
 * Kjo dritare vetem i nis dhe lexon log-un e tyre per te treguar cfare ndodh.
 */
public class ServerGUI extends JFrame {
    private static final Pattern JOINED = Pattern.compile("Player '(\\w+)' \\(P(\\d+)\\) joined");
    private static final Pattern LEFT = Pattern.compile("Player '(\\w+)' disconnected");
    private static final Pattern SCORE_LINE = Pattern.compile("^\\s*\\d+\\.\\s+(\\w+)\\s+(-?\\d+) pts");
    private static final Pattern CORRECT = Pattern.compile("\\] (\\w+) answered #\\d+ '.*' -> CORRECT \\+(\\d+)");
    private static final Pattern ROUND = Pattern.compile("Round (\\d+)/(\\d+): sent");

    private final Map<String, Integer> numbers = new LinkedHashMap<>();
    private final ScoreboardPanel board = new ScoreboardPanel(null, "PLAYERS & LIVE SCORES");
    private final JTextPane log = new JTextPane();
    private final Light scoreLight = new Light("SCORE  :1099");
    private final Light gatewayLight = new Light("GATEWAY  :5000");
    private final Light taskLight = new Light("TASK SERVICE");
    private final JLabel phase = Widgets.label("Not started", Theme.font(Font.BOLD, 18f), Theme.TEXT);
    private final JLabel roundsLabel = Widgets.label("6", Theme.display(30f), Theme.TEXT);
    private final Widgets.FancyButton minus = new Widgets.FancyButton("-", Theme.CARD_LIGHT);
    private final Widgets.FancyButton plus = new Widgets.FancyButton("+", Theme.CARD_LIGHT);
    private final Widgets.FancyButton start = new Widgets.FancyButton("START SERVER", Theme.GOOD);
    private int rounds;

    public ServerGUI(int defaultRounds) {
        super("Task Battle - Server");
        this.rounds = defaultRounds;
        roundsLabel.setText(String.valueOf(rounds));
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(18, 16)) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                Theme.hq(g);
                Theme.paintBackground(g, getWidth(), getHeight());
                g.dispose();
            }
        };
        root.setBorder(BorderFactory.createEmptyBorder(12, 22, 22, 22));
        setContentPane(root);

        root.add(header(), BorderLayout.NORTH);
        root.add(controls(), BorderLayout.WEST);
        root.add(logCard(), BorderLayout.CENTER);
        Widgets.Card boardCard = new Widgets.Card(new BorderLayout(), 26);
        boardCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 14, 14));
        boardCard.setPreferredSize(new Dimension(330, 100));
        boardCard.add(board);
        root.add(boardCard, BorderLayout.EAST);

        setSize(1360, 820);
        setMinimumSize(new Dimension(1150, 640));
        setLocationRelativeTo(null);
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 6;
        SwingUtilities.invokeLater(() -> new ServerGUI(rounds).setVisible(true));
    }

    // ---------------------- Pamja ----------------------

    private JComponent header() {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        JComponent logo = new JComponent() {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                Theme.hq(g);
                g.setFont(Theme.display(28f));
                FontMetrics fm = g.getFontMetrics();
                String t = "TASK BATTLE";
                g.setPaint(new GradientPaint(0, 0, Theme.ACCENT, fm.stringWidth(t), 0, Theme.ACCENT2));
                g.drawString(t, 2, 40);
                g.setFont(Theme.font(Font.BOLD, 16f));
                g.setColor(Theme.MUTED);
                g.drawString("SERVER CONTROL ROOM", fm.stringWidth(t) + 16, 40);
                g.dispose();
            }
        };
        logo.setPreferredSize(new Dimension(500, 64));
        JPanel lights = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 14));
        lights.setOpaque(false);
        lights.add(scoreLight);
        lights.add(gatewayLight);
        lights.add(taskLight);
        p.add(logo, BorderLayout.WEST);
        p.add(lights, BorderLayout.EAST);
        return p;
    }

    private JComponent controls() {
        Widgets.Card card = new Widgets.Card(null, 26);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(20, 22, 22, 22));
        card.setPreferredSize(new Dimension(330, 100));

        add(card, Widgets.label("1.  ROUNDS PER GAME", Theme.font(Font.BOLD, 12f), Theme.MUTED));
        card.add(Box.createVerticalStrut(8));
        JPanel stepper = new JPanel(new BorderLayout(10, 0));
        stepper.setOpaque(false);
        minus.setFont(Theme.display(22f));
        plus.setFont(Theme.display(22f));
        minus.setPreferredSize(new Dimension(64, 52));
        plus.setPreferredSize(new Dimension(64, 52));
        roundsLabel.setHorizontalAlignment(JLabel.CENTER);
        stepper.add(minus, BorderLayout.WEST);
        stepper.add(roundsLabel, BorderLayout.CENTER);
        stepper.add(plus, BorderLayout.EAST);
        minus.addActionListener(e -> setRounds(rounds - 1));
        plus.addActionListener(e -> setRounds(rounds + 1));
        add(card, stepper, 52);
        card.add(Box.createVerticalStrut(14));
        start.setFont(Theme.display(18f));
        add(card, start, 60);
        start.addActionListener(e -> startServer());

        card.add(Box.createVerticalStrut(26));
        add(card, Widgets.label("2.  PLAYERS JOIN WITH THIS IP", Theme.font(Font.BOLD, 12f), Theme.MUTED));
        card.add(Box.createVerticalStrut(8));
        for (String[] ip : localIps()) {
            add(card, Widgets.label(ip[0], Theme.display(26f), Theme.ACCENT2));
            add(card, Widgets.label(ip[1], Theme.font(Font.PLAIN, 12f), Theme.MUTED));
            card.add(Box.createVerticalStrut(6));
        }
        add(card, Widgets.label("Same computer: localhost", Theme.font(Font.PLAIN, 13f), Theme.MUTED));
        add(card, Widgets.label("Then run ClientGUI.java once per player.", Theme.font(Font.PLAIN, 13f), Theme.MUTED));

        card.add(Box.createVerticalStrut(26));
        add(card, Widgets.label("3.  GAME STATUS", Theme.font(Font.BOLD, 12f), Theme.MUTED));
        card.add(Box.createVerticalStrut(8));
        add(card, phase);
        card.add(Box.createVerticalGlue());
        return card;
    }

    private static void add(JPanel card, JComponent c) {
        add(card, c, c.getPreferredSize().height);
    }

    private static void add(JPanel card, JComponent c, int height) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        c.setPreferredSize(new Dimension(280, height));
        card.add(c);
    }

    private JComponent logCard() {
        Widgets.Card card = new Widgets.Card(new BorderLayout(0, 8), 26);
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 16, 16));
        card.add(Widgets.label("SERVER LOG", Theme.font(Font.BOLD, 12f), Theme.MUTED), BorderLayout.NORTH);
        Color bg = new Color(0x0E1028);
        log.setEditable(false);
        log.setBackground(bg);
        log.setForeground(Theme.TEXT);
        log.setFont(Theme.mono(Font.PLAIN, 13f));
        log.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        JScrollPane scroll = new JScrollPane(log);
        Widgets.styleScroll(scroll, bg);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private void setRounds(int r) {
        rounds = Math.max(1, Math.min(30, r));
        roundsLabel.setText(String.valueOf(rounds));
    }

    /** Llamba e statusit per nje sherbim: gri = jo aktiv, jeshile = aktiv, e kuqe = gabim. */
    private static class Light extends JComponent {
        private final String label;
        private Color color = Theme.MUTED;
        private final Timer pulse = new Timer(50, e -> repaint());

        Light(String label) {
            this.label = label;
            setPreferredSize(new Dimension(label.length() * 9 + 50, 36));
        }

        void set(Color c) {
            color = c;
            if (c == Theme.GOOD) pulse.start(); else pulse.stop();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Theme.hq(g);
            int w = getWidth(), h = getHeight();
            g.setColor(Theme.alpha(color, 30));
            g.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, h, h));
            g.setColor(Theme.alpha(color, 140));
            g.draw(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, h, h));
            float p = color == Theme.GOOD ? (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0)) : 0;
            Theme.glow(g, 18, h / 2f, 10 + 6 * p, Theme.alpha(color, 160));
            g.setColor(color);
            g.fill(new Ellipse2D.Float(13, h / 2f - 5, 10, 10));
            g.setFont(Theme.font(Font.BOLD, 12f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(Theme.TEXT);
            g.drawString(label, 32, (h - fm.getHeight()) / 2f + fm.getAscent());
            g.dispose();
        }
    }

    // ---------------------- Nisja e sherbimeve ----------------------

    private void startServer() {
        start.setEnabled(false);
        minus.setEnabled(false);
        plus.setEnabled(false);
        start.setText("STARTING...");
        int r = rounds;
        Thread starter = new Thread(() -> {
            String busy = portBusy(ScoreRemote.REGISTRY_PORT) ? "1099 (RMI registry)"
                    : portBusy(ScoreRemote.OBJECT_PORT) ? "1100 (RMI object)"
                    : portBusy(GatewayService.DEFAULT_PORT) ? "5000 (Gateway)" : null;
            if (busy != null) {
                SwingUtilities.invokeLater(() -> {
                    JOptionPane.showMessageDialog(this, "Port " + busy + " is already in use.\n"
                            + "Is another Server already running? Stop it and try again.",
                            "Cannot start", JOptionPane.ERROR_MESSAGE);
                    start.setEnabled(true);
                    minus.setEnabled(true);
                    plus.setEnabled(true);
                    start.setText("START SERVER");
                });
                return;
            }
            try {
                launch(scoreLight, "score.ScoreService", "Score Service started");
                launch(gatewayLight, "gateway.GatewayService", "Gateway listening", "localhost");
                launch(taskLight, "task.TaskService", "Auto mode", "localhost", "localhost", String.valueOf(r), "auto");
                SwingUtilities.invokeLater(() -> start.setText("SERVER RUNNING"));
            } catch (IOException | InterruptedException e) {
                show("[SERVER] [ERROR] " + e.getMessage());
                SwingUtilities.invokeLater(() -> start.setText("START FAILED"));
            }
        }, "server-start");
        starter.start();
    }

    /** Nis nje sherbim si proces me vete. Llamba behet e kuqe nese procesi ndalet. */
    private void launch(Light light, String mainClass, String readyText, String... args)
            throws IOException, InterruptedException {
        Process p = ServiceLauncher.start(mainClass, readyText, this::show, () -> {
            show("[SERVER] [ERROR] " + mainClass + " has stopped");
            SwingUtilities.invokeLater(() -> light.set(Theme.BAD));
        }, args);
        show("[SERVER] " + mainClass + " runs as its own process (PID " + p.pid() + ")");
    }

    private static boolean portBusy(int port) {
        try (ServerSocket s = new ServerSocket(port)) {
            return false;
        } catch (IOException e) {
            return true;
        }
    }

    /** IP-te e ketij kompjuteri ne rrjetin lokal: {ip, emri i pershtatesit}. */
    private static List<String[]> localIps() {
        List<String[]> ips = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        ips.add(new String[]{a.getHostAddress(), ni.getDisplayName()});
                    }
                }
            }
        } catch (Exception ignored) { }
        if (ips.isEmpty()) ips.add(new String[]{"(none found)", "run ipconfig to find it"});
        return ips;
    }

    // ---------------------- Log-u ----------------------

    /** Nje rresht nga log-u i nje sherbimi: ne console dhe ne dritare. */
    private void show(String line) {
        System.out.println(line);
        SwingUtilities.invokeLater(() -> onLine(line));
    }

    private void onLine(String line) {
        appendLog(line);
        Matcher m;
        if ((m = JOINED.matcher(line)).find()) {
            numbers.put(m.group(1), Integer.parseInt(m.group(2)));
            board.setPlayers(numbers);
        } else if ((m = LEFT.matcher(line)).find()) {
            numbers.remove(m.group(1));
            board.setPlayers(numbers);
        } else if ((m = CORRECT.matcher(line)).find()) {
            board.addPoints(m.group(1), Integer.parseInt(m.group(2)));
        } else if ((m = SCORE_LINE.matcher(line)).find()) {
            board.setScore(m.group(1), Integer.parseInt(m.group(2)));
        } else if ((m = ROUND.matcher(line)).find()) {
            phase.setText("Round " + m.group(1) + " of " + m.group(2) + " in progress");
        }
        if (line.contains("Scores reset for a new game")) board.resetScores();
        if (line.contains("Score Service started")) scoreLight.set(Theme.GOOD);
        if (line.contains("Gateway listening")) gatewayLight.set(Theme.GOOD);
        if (line.contains("Task Service registered from")) taskLight.set(Theme.GOOD);
        if (line.contains("Task Service disconnected")) taskLight.set(Theme.BAD);
        if (line.contains("Auto mode")) phase.setText("Waiting for the first player...");
        if (line.contains("Lobby open")) phase.setText("Lobby open, game starts soon");
        if (line.contains("Game started with")) phase.setText("Game started!");
        if (line.contains("Game over")) phase.setText("Game over, next game soon");
        if (line.contains("All players left")) phase.setText("All players left");
    }

    private void appendLog(String line) {
        Color c = Theme.TEXT;
        if (line.contains("[ERROR]")) c = Theme.BAD;
        else if (line.contains("[SCORE]")) c = Theme.WARN;
        else if (line.contains("[GATEWAY]")) c = Theme.ACCENT2;
        else if (line.contains("[TASK]")) c = new Color(0xFF6FB5);
        else if (SCORE_LINE.matcher(line).find() || line.startsWith("WINNER") || line.startsWith("Correct answer")) c = Theme.GOOD;
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, c);
        StyledDocument doc = log.getStyledDocument();
        try {
            doc.insertString(doc.getLength(), line + "\n", a);
            if (doc.getLength() > 300_000) doc.remove(0, doc.getLength() - 200_000);
        } catch (BadLocationException ignored) { }
        log.setCaretPosition(doc.getLength());
    }
}
