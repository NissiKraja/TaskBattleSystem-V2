package gui;

import common.Task;
import common.TaskType;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Skena kryesore e lojes: lobby, detyra me countdown, rezultati i raundit dhe fituesi.
 * Pjesa me e madhe vizatohet me dore (Graphics2D); vetem fusha e pergjigjes dhe butonat jane komponente Swing.
 */
public class StagePanel extends JPanel {

    /** Cfare ndodh kur lojtari pergjigjet ose kerkon te dale. */
    public interface Actions {
        void submit(int taskId, String answer);
        void leave();
    }

    private enum Mode { LOBBY, TASK, ROUND_END, GAME_OVER, DISCONNECTED }

    private static final int PAD = 30;

    private final String me;
    private final Actions actions;
    private Mode mode = Mode.LOBBY;
    private long modeStart = System.currentTimeMillis();
    private long shakeStart;
    private Map<String, Integer> players = new LinkedHashMap<>();

    // lobby
    private String lobbyText = "Waiting for the game to start...";
    private long lobbyDeadline, lobbyTotal = 1;

    // detyra
    /** Gjendja e nje detyre. Disa detyra mund te jene aktive njekohesisht, secila me kohen e vet. */
    private static class TaskState {
        final Task task;
        final long start = System.currentTimeMillis();
        boolean answered, timeUp;
        String draft = "";          // cfare ka shkruar lojtari deri tani
        String revealed = "?";
        String myStatus;
        Color myStatusColor = Theme.MUTED;
        Color resultColor;
        final Map<String, String> answers = new LinkedHashMap<>(); // emri -> FIRST/CORRECT/WRONG/LATE
        Widgets.FancyButton tab;

        TaskState(Task task) { this.task = task; }

        boolean open() { return !answered && !timeUp; }
        boolean yesNo() { return task.getType() == TaskType.PALINDROME || task.getType() == TaskType.PRIME; }
        long remainingMs() { return task.getTimeLimitSeconds() * 1000L - (System.currentTimeMillis() - start); }
    }

    private final List<TaskState> tasks = new ArrayList<>(); // detyrat e ketij raundi
    private TaskState cur;                                   // detyra qe shihet tani
    private int round, totalRounds;

    // fundi i raundit / lojes
    private String roundTitle = "";
    private String winnerText = "";
    private List<String> winners = new ArrayList<>();
    private List<String> ranking = new ArrayList<>();
    private Map<String, Integer> finalScores = new HashMap<>();
    private String disconnectReason = "";

    // hyrja
    private final CardLayout inputCards = new CardLayout();
    private final JPanel input = new JPanel(inputCards);
    private final JPanel tabs = new JPanel(new GridLayout(1, 0, 12, 0)); // nje buton per cdo detyre aktive
    private final JPanel south = new JPanel(new BorderLayout(0, 8));
    private final JTextField field = Widgets.field("", 20f);
    private final Widgets.FancyButton send = new Widgets.FancyButton("SEND", Theme.ACCENT);
    private final Widgets.FancyButton yes = new Widgets.FancyButton("YES   (Y)", Theme.GOOD);
    private final Widgets.FancyButton no = new Widgets.FancyButton("NO   (N)", Theme.BAD);
    private final Widgets.FancyButton back = new Widgets.FancyButton("BACK TO JOIN SCREEN", Theme.ACCENT);

    private final Timer timer = new Timer(33, e -> tick());

    public StagePanel(String me, Actions actions) {
        super(new BorderLayout());
        this.me = me;
        this.actions = actions;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));
        input.setOpaque(false);

        JPanel textRow = new JPanel(new BorderLayout(12, 0));
        textRow.setOpaque(false);
        field.setPreferredSize(new Dimension(100, 60));
        send.setPreferredSize(new Dimension(150, 60));
        textRow.add(field, BorderLayout.CENTER);
        textRow.add(send, BorderLayout.EAST);
        field.addActionListener(e -> submit(field.getText()));
        send.addActionListener(e -> submit(field.getText()));

        JPanel yesNo = new JPanel(new GridLayout(1, 2, 18, 0));
        yesNo.setOpaque(false);
        yes.setFont(Theme.display(22f));
        no.setFont(Theme.display(22f));
        yes.setPreferredSize(new Dimension(100, 66));
        yesNo.add(yes);
        yesNo.add(no);
        yes.addActionListener(e -> submit("yes"));
        no.addActionListener(e -> submit("no"));

        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        backRow.setOpaque(false);
        back.setPreferredSize(new Dimension(300, 60));
        backRow.add(back);
        back.addActionListener(e -> actions.leave());

        JPanel none = new JPanel();
        none.setOpaque(false);

        input.add(none, "none");
        input.add(textRow, "text");
        input.add(yesNo, "yesno");
        input.add(backRow, "back");
        tabs.setOpaque(false);
        tabs.setVisible(false);
        south.setOpaque(false);
        south.add(tabs, BorderLayout.NORTH);
        south.add(input, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        inputCards.show(input, "none");

        // Shkurtesat Y / N per pyetjet po/jo
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, 0), "yes");
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_N, 0), "no");
        getActionMap().put("yes", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { if (cur != null && cur.yesNo()) submit("yes"); }
        });
        getActionMap().put("no", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { if (cur != null && cur.yesNo()) submit("no"); }
        });

        timer.start();
    }

    public void stop() {
        timer.stop();
    }

    // ---------------------- API per GamePanel ----------------------

    public void setPlayers(Map<String, Integer> p) {
        players = new LinkedHashMap<>(p);
    }

    public void showLobby(String text) {
        if (text != null) lobbyText = text;
        showInput("none");
        switchMode(Mode.LOBBY);
    }

    public void lobbyCountdown(int seconds, String text) {
        lobbyTotal = seconds * 1000L;
        lobbyDeadline = System.currentTimeMillis() + lobbyTotal;
        if (mode != Mode.DISCONNECTED) showLobby(text);
    }

    /** Shton nje detyre. Kthen true nese eshte e para e raundit (perndryshe hapet si tab, pa e nderprere lojtarin). */
    public boolean addTask(Task t, int round, int total) {
        boolean first = mode != Mode.TASK || round != this.round;
        if (first) {
            tasks.clear();
            tabs.removeAll();
            cur = null;
        }
        this.round = round;
        this.totalRounds = total;
        TaskState s = new TaskState(t);
        s.tab = new Widgets.FancyButton("TASK #" + t.getId(), Theme.CARD_LIGHT);
        s.tab.setFont(Theme.font(Font.BOLD, 14f));
        s.tab.setPreferredSize(new Dimension(100, 46));
        s.tab.setFocusable(false);
        s.tab.addActionListener(e -> select(s));
        tasks.add(s);
        tabs.add(s.tab);
        if (first) switchMode(Mode.TASK);
        if (first || !cur.open()) select(s);
        updateTabs();
        revalidate();
        return first;
    }

    /** Shfaq nje detyre tjeter, pa humbur tekstin e shkruar te kjo. */
    private void select(TaskState s) {
        if (cur != null) cur.draft = field.getText();
        cur = s;
        field.setText(s.draft);
        setInputEnabled(s.open());
        showInput(s.yesNo() ? "yesno" : "text");
        updateTabs();
        if (!s.yesNo()) SwingUtilities.invokeLater(field::requestFocusInWindow);
        repaint();
    }

    private void updateTabs() {
        for (TaskState s : tasks) {
            long secs = Math.max(0, (long) Math.ceil(s.remainingMs() / 1000.0));
            String state = s.answered ? "answered" : s.timeUp ? "time's up" : secs + "s left";
            String text = "TASK #" + s.task.getId() + "  -  " + state;
            if (!text.equals(s.tab.getText())) s.tab.setText(text);
            s.tab.setBase(s == cur ? Theme.mix(Theme.type(s.task.getType()), Color.BLACK, 0.25f) : Theme.CARD_LIGHT);
        }
        tabs.setVisible(mode == Mode.TASK && tasks.size() > 1);
    }

    private TaskState find(int taskId) {
        for (TaskState s : tasks) if (s.task.getId() == taskId) return s;
        return null;
    }

    public void markAnswer(String name, int taskId, String status) {
        TaskState s = find(taskId);
        if (s != null) s.answers.put(name, status);
    }

    /** Rezultati i pergjigjes sime (nga serveri). Pas pak kalon vete te detyra tjeter e hapur. */
    public void setResult(int taskId, String text, Color c) {
        TaskState s = find(taskId);
        if (s == null) return;
        s.myStatus = text;
        s.myStatusColor = c;
        s.resultColor = c;
        Timer next = new Timer(1300, e -> {
            if (mode != Mode.TASK || cur != s) return;
            for (TaskState other : tasks) {
                if (other.open()) {
                    select(other);
                    return;
                }
            }
        });
        next.setRepeats(false);
        next.start();
    }

    public void shake() {
        shakeStart = System.currentTimeMillis();
    }

    public void showRoundEnd(String title, Map<Integer, String> revealed) {
        roundTitle = title;
        for (TaskState s : tasks) s.revealed = revealed.getOrDefault(s.task.getId(), "?");
        cur = null;
        showInput("none");
        switchMode(Mode.ROUND_END);
    }

    public void showGameOver(String winnerText, List<String> winners, List<String> ranking, Map<String, Integer> scores) {
        this.winnerText = winnerText;
        this.winners = new ArrayList<>(winners);
        this.ranking = new ArrayList<>(ranking);
        this.finalScores = new HashMap<>(scores);
        cur = null;
        tasks.clear();
        showInput("none");
        switchMode(Mode.GAME_OVER);
    }

    public void showDisconnected(String reason) {
        disconnectReason = reason;
        cur = null;
        showInput("back");
        switchMode(Mode.DISCONNECTED);
    }

    // ---------------------- Logjika ----------------------

    private void showInput(String card) {
        inputCards.show(input, card);
    }

    private void switchMode(Mode m) {
        mode = m;
        modeStart = System.currentTimeMillis();
        updateTabs();
        repaint();
    }

    private void submit(String ans) {
        if (mode != Mode.TASK || cur == null || !cur.open()) return;
        ans = ans == null ? "" : ans.trim();
        if (ans.isEmpty()) {
            shake();
            return;
        }
        cur.answered = true;
        cur.myStatus = "Answer locked in: \"" + ans + "\"  -  checking...";
        cur.myStatusColor = Theme.ACCENT2;
        setInputEnabled(false);
        updateTabs();
        actions.submit(cur.task.getId(), ans);
    }

    private void setInputEnabled(boolean on) {
        field.setEnabled(on);
        send.setEnabled(on);
        yes.setEnabled(on);
        no.setEnabled(on);
    }

    private void tick() {
        if (mode == Mode.TASK) {
            for (TaskState s : tasks) {
                if (s.timeUp || s.remainingMs() > 0) continue;
                s.timeUp = true;
                if (!s.answered) {
                    s.myStatus = "Time's up! You didn't answer.";
                    s.myStatusColor = Theme.WARN;
                }
                if (s == cur) {
                    setInputEnabled(false);
                    if (!s.answered) {
                        shake();
                        setResult(s.task.getId(), s.myStatus, Theme.WARN); // kalon te detyra tjeter
                    }
                }
            }
            updateTabs();
        }
        repaint();
    }

    private int numberOf(String name) {
        Integer n = players.get(name);
        return n == null ? 0 : n;
    }

    // ---------------------- Vizatimi ----------------------

    /** Animacioni i hyrjes (rreshqitje + zbehje) dhe dridhja kur pergjigja eshte gabim. */
    @Override
    public void paint(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        long now = System.currentTimeMillis();
        float t = Theme.easeOut((now - modeStart) / 450f);
        double dx = 0;
        long st = now - shakeStart;
        if (st < 500) dx = Math.sin(st / 20.0) * 16 * (1 - st / 500.0);
        g.translate(dx, (1 - t) * 40);
        Theme.setAlpha(g, Math.max(0.02f, t));
        super.paint(g);
        g.dispose();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Theme.hq(g);
        int w = getWidth(), h = getHeight();
        Color edge = edgeColor();
        RoundRectangle2D card = new RoundRectangle2D.Float(0, 0, w - 1, h - 1, 34, 34);

        g.setColor(new Color(0, 0, 0, 70));
        g.fill(new RoundRectangle2D.Float(4, 10, w - 8, h - 10, 34, 34));
        g.setPaint(new GradientPaint(0, 0, Theme.CARD_LIGHT, 0, h, Theme.CARD));
        g.fill(card);
        Graphics2D clip = (Graphics2D) g.create();
        clip.clip(card);
        Theme.glow(clip, w * 0.5f, -60, w * 0.6f, Theme.alpha(edge, 70));
        clip.dispose();
        g.setColor(Theme.alpha(edge, 160));
        g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Float(1, 1, w - 3, h - 3, 34, 34));

        int bottom = h - PAD - south.getHeight() - 16;
        switch (mode) {
            case LOBBY: paintLobby(g, w, bottom); break;
            case TASK: if (cur != null) paintTask(g, w, bottom); break;
            case ROUND_END: paintRoundEnd(g, w, bottom); break;
            case GAME_OVER: paintGameOver(g, w, bottom); break;
            case DISCONNECTED: paintDisconnected(g, w, h); break;
        }
        g.dispose();
    }

    private Color edgeColor() {
        switch (mode) {
            case TASK:
                if (cur == null) return Theme.ACCENT;
                if (cur.resultColor != null) return cur.resultColor;
                return cur.timeUp ? Theme.WARN : Theme.type(cur.task.getType());
            case ROUND_END: return Theme.GOOD;
            case GAME_OVER: return Theme.GOLD;
            case DISCONNECTED: return Theme.BAD;
            default: return Theme.ACCENT;
        }
    }

    // ---- LOBBY ----

    private void paintLobby(Graphics2D g, int w, int bottom) {
        long now = System.currentTimeMillis();
        g.setFont(Theme.display(34f));
        g.setColor(Theme.TEXT);
        Theme.centered(g, "Get ready, " + me + "!", w / 2.0, PAD + 44);
        g.setFont(Theme.font(Font.PLAIN, 17f));
        g.setColor(Theme.MUTED);
        Theme.centered(g, Theme.ellipsize(lobbyText, g.getFontMetrics(), w - 2 * PAD), w / 2.0, PAD + 76);

        int cx = w / 2, cy = PAD + 200;
        long left = lobbyDeadline - now;
        if (left > 0) {
            int secs = (int) Math.ceil(left / 1000.0);
            float frac = left / (float) lobbyTotal;
            float pulse = secs <= 3 ? (float) Math.abs(Math.sin(now / 160.0)) : 0;
            int d = 150;
            Theme.glow(g, cx, cy, 120 + 30 * pulse, Theme.alpha(Theme.ACCENT, 90));
            g.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(Theme.alpha(Color.WHITE, 22));
            g.draw(new Ellipse2D.Float(cx - d / 2f, cy - d / 2f, d, d));
            g.setPaint(new GradientPaint(cx - d / 2f, 0, Theme.ACCENT, cx + d / 2f, 0, Theme.ACCENT2));
            g.draw(new Arc2D.Float(cx - d / 2f, cy - d / 2f, d, d, 90, 360 * frac, Arc2D.OPEN));
            g.setFont(Theme.display(64f + 10 * pulse));
            g.setColor(Color.WHITE);
            FontMetrics fm = g.getFontMetrics();
            Theme.centered(g, String.valueOf(secs), cx, cy + (fm.getAscent() - fm.getDescent()) / 2.0);
            g.setFont(Theme.font(Font.BOLD, 13f));
            g.setColor(Theme.MUTED);
            Theme.centered(g, "GAME STARTS IN", cx, cy - d / 2.0 - 14);
        } else {
            // tre pika qe rrotullohen
            for (int i = 0; i < 3; i++) {
                double a = now / 450.0 + i * Math.PI * 2 / 3;
                float r = 34;
                float x = (float) (cx + Math.cos(a) * r), y = (float) (cy + Math.sin(a) * r);
                Color c = i == 0 ? Theme.ACCENT : (i == 1 ? Theme.ACCENT2 : Theme.player(1));
                Theme.glow(g, x, y, 26, Theme.alpha(c, 120));
                g.setColor(c);
                g.fill(new Ellipse2D.Float(x - 9, y - 9, 18, 18));
            }
            g.setFont(Theme.font(Font.BOLD, 15f));
            g.setColor(Theme.MUTED);
            int dots = (int) (now / 400 % 4);
            Theme.centered(g, "Waiting for the server" + "....".substring(0, dots), cx, cy + 70);
        }

        // lojtaret ne arene
        int areaTop = cy + 105;
        g.setFont(Theme.font(Font.BOLD, 13f));
        g.setColor(Theme.MUTED);
        Theme.centered(g, "IN THE ARENA  -  " + players.size() + (players.size() == 1 ? " PLAYER" : " PLAYERS"), w / 2.0, areaTop);
        paintPlayerRow(g, w, areaTop + 20, bottom, now);
    }

    /** Avataret e lojtareve qe kercejne lehte, me emrin poshte. */
    private void paintPlayerRow(Graphics2D g, int w, int top, int bottom, long now) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(players.entrySet());
        list.sort(Map.Entry.comparingByValue());
        if (list.isEmpty()) return;
        int slot = 128;
        int perRow = Math.max(1, Math.min(list.size(), (w - 2 * PAD) / slot));
        int rows = (list.size() + perRow - 1) / perRow;
        int avail = bottom - top;
        float d = Math.max(40, Math.min(84, avail / (float) rows - 46));
        float rowH = d + 46;
        for (int i = 0; i < list.size(); i++) {
            int r = i / perRow, c = i % perRow;
            int inRow = Math.min(perRow, list.size() - r * perRow);
            float x = w / 2f - (inRow - 1) * slot / 2f + c * slot;
            float y = top + r * rowH + d / 2 + 6 + (float) Math.sin(now / 380.0 + i * 0.9) * 6;
            String name = list.get(i).getKey();
            int num = list.get(i).getValue();
            boolean isMe = name.equals(me);
            Theme.avatar(g, num, x, y, d, isMe);
            g.setFont(Theme.font(Font.BOLD, 15f));
            g.setColor(Theme.mix(Theme.player(num), Color.WHITE, 0.3f));
            Theme.centered(g, Theme.ellipsize(name, g.getFontMetrics(), slot - 10), x, y + d / 2 + 22);
            if (isMe) {
                g.setFont(Theme.font(Font.BOLD, 11f));
                g.setColor(Theme.MUTED);
                Theme.centered(g, "(YOU)", x, y + d / 2 + 37);
            }
        }
    }

    // ---- DETYRA ----

    private void paintTask(Graphics2D g, int w, int bottom) {
        Task task = cur.task;
        Color tc = Theme.type(task.getType());
        int x = PAD, y = PAD - 4;
        x = chip(g, Theme.typeLabel(task.getType()), x, y, tc, true) + 8;
        x = chip(g, "TASK #" + task.getId(), x, y, Theme.MUTED, false) + 8;
        if (totalRounds > 0) x = chip(g, "ROUND " + round + "/" + totalRounds, x, y, Theme.ACCENT2, false) + 8;
        chip(g, task.getPoints() + " PTS", x, y, Theme.WARN, false);

        int d = 104;
        paintRing(g, w - PAD - d, PAD - 10, d);

        int textW = w - 2 * PAD - d - 24;
        String content = task.getContent();
        String question = content, data = null;
        int nl = content.indexOf('\n');
        if (nl >= 0) {
            question = content.substring(0, nl).trim();
            data = content.substring(nl + 1).trim();
        }
        int top = PAD + 54;
        int textBottom = bottom - 96;
        boolean quote = task.getType() == TaskType.WORD_COUNT;

        // zgjidh madhesine e fontit qe teksti te hyje
        float size = 30f;
        Font qf, df;
        List<String> qLines, dLines;
        int needed;
        do {
            qf = Theme.font(Font.BOLD, size);
            df = quote ? Theme.font(Font.ITALIC, size * 0.85f) : Theme.mono(Font.BOLD, size * 0.95f);
            qLines = Theme.wrap(question, g.getFontMetrics(qf), textW);
            dLines = data == null ? Collections.<String>emptyList() : Theme.wrap(data, g.getFontMetrics(df), textW - 44);
            needed = qLines.size() * lineH(g, qf) + (data == null ? 0 : 26 + dLines.size() * lineH(g, df) + 22) + 30;
            size -= 1f;
        } while (needed > textBottom - top && size > 13);

        // nese teksti eshte i shkurter, ule pak qe te mos mbetet bosh ne mes
        top += Math.max(0, (textBottom - top - needed) / 3);
        int ty = top + g.getFontMetrics(qf).getAscent();
        g.setFont(qf);
        g.setColor(Theme.TEXT);
        for (String line : qLines) {
            g.drawString(line, PAD, ty);
            ty += lineH(g, qf);
        }
        if (data != null) {
            int boxY = ty - g.getFontMetrics(qf).getAscent() + 14;
            int boxH = dLines.size() * lineH(g, df) + 24;
            RoundRectangle2D box = new RoundRectangle2D.Float(PAD, boxY, textW, boxH, 18, 18);
            g.setColor(Theme.alpha(tc, 28));
            g.fill(box);
            g.setColor(Theme.alpha(tc, 110));
            g.setStroke(new BasicStroke(1.4f));
            g.draw(box);
            g.setColor(tc);
            g.fill(new RoundRectangle2D.Float(PAD, boxY + 10, 5, boxH - 20, 5, 5));
            g.setFont(df);
            g.setColor(Theme.mix(tc, Color.WHITE, 0.6f));
            int dy = boxY + 12 + g.getFontMetrics(df).getAscent();
            for (String line : dLines) {
                g.drawString(line, PAD + 24, dy);
                dy += lineH(g, df);
            }
            ty = boxY + boxH + 26;
        } else {
            ty += 6;
        }
        g.setFont(Theme.font(Font.ITALIC, 15f));
        g.setColor(Theme.MUTED);
        g.drawString("Hint: " + task.getHint(), PAD, Math.min(ty, textBottom + 20));

        paintAnsweredStrip(g, w, bottom - 70);

        if (cur.myStatus != null) {
            g.setFont(Theme.font(Font.BOLD, 17f));
            g.setColor(cur.myStatusColor);
            g.drawString(Theme.ellipsize(cur.myStatus, g.getFontMetrics(), w - 2 * PAD), PAD, bottom + 4);
        } else if (!cur.timeUp) {
            g.setFont(Theme.font(Font.PLAIN, 15f));
            g.setColor(Theme.MUTED);
            g.drawString(cur.yesNo() ? "Click YES or NO (or press Y / N)" : "Type your answer and press Enter", PAD, bottom + 4);
        }
    }

    private int lineH(Graphics2D g, Font f) {
        return (int) (g.getFontMetrics(f).getHeight() * 1.05);
    }

    /** Te gjithe lojtaret: te zbehur derisa te pergjigjen, me shenje per sakte/gabim. */
    private void paintAnsweredStrip(Graphics2D g, int w, int y) {
        g.setFont(Theme.font(Font.BOLD, 12f));
        g.setColor(Theme.MUTED);
        g.drawString("ANSWERED  " + cur.answers.size() + " / " + players.size(), PAD, y);
        List<Map.Entry<String, Integer>> list = new ArrayList<>(players.entrySet());
        list.sort(Map.Entry.comparingByValue());
        float d = 34;
        float x = PAD + d / 2;
        for (Map.Entry<String, Integer> e : list) {
            if (x > w - PAD - d / 2) break;
            String status = cur.answers.get(e.getKey());
            Graphics2D ag = (Graphics2D) g.create();
            Theme.setAlpha(ag, status == null ? 0.28f : 1f);
            float cy = y + 12 + d / 2;
            Theme.avatar(ag, e.getValue(), x, cy, d, "FIRST".equals(status));
            ag.dispose();
            if (status != null) badge(g, status, x + d / 2 - 5, cy + d / 2 - 5);
            x += d + 12;
        }
    }

    /** Shenja e vogel ne kendin e avatarit: yll (i pari), shenje (sakte), x (gabim), ore (vone). */
    private void badge(Graphics2D g, String status, float cx, float cy) {
        Color c;
        switch (status) {
            case "FIRST": c = Theme.GOLD; break;
            case "CORRECT": c = Theme.GOOD; break;
            case "WRONG": c = Theme.BAD; break;
            default: c = Theme.MUTED;
        }
        float r = 9;
        g.setColor(new Color(0x12142C));
        g.fill(new Ellipse2D.Float(cx - r - 2, cy - r - 2, 2 * r + 4, 2 * r + 4));
        g.setColor(c);
        g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
        g.setColor(new Color(0x12142C));
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if ("FIRST".equals(status)) g.fill(Theme.star(cx, cy, 6.5, 2.8));
        else if ("CORRECT".equals(status)) g.draw(Theme.check(cx - 4.5, cy - 3.5, 9, 7));
        else if ("WRONG".equals(status)) g.draw(Theme.cross(cx - 3.5, cy - 3.5, 7, 7));
        else g.draw(new Arc2D.Float(cx - 4, cy - 4, 8, 8, 90, 270, Arc2D.OPEN));
    }

    private int chip(Graphics2D g, String text, int x, int y, Color c, boolean filled) {
        g.setFont(Theme.font(Font.BOLD, 12.5f));
        FontMetrics fm = g.getFontMetrics();
        int cw = fm.stringWidth(text) + 24, ch = 28;
        RoundRectangle2D r = new RoundRectangle2D.Float(x, y, cw, ch, ch, ch);
        g.setColor(filled ? c : Theme.alpha(c, 28));
        g.fill(r);
        if (!filled) {
            g.setColor(Theme.alpha(c, 120));
            g.setStroke(new BasicStroke(1.2f));
            g.draw(r);
        }
        g.setColor(filled ? new Color(0x111326) : c);
        g.drawString(text, x + 12, y + (ch - fm.getHeight()) / 2f + fm.getAscent());
        return x + cw;
    }

    /** Unaza e kohes: jeshile -> e verdhe -> e kuqe, pulson ne 5 sekondat e fundit. */
    private void paintRing(Graphics2D g, int x, int y, int d) {
        long now = System.currentTimeMillis();
        long total = cur.task.getTimeLimitSeconds() * 1000L;
        long left = Math.max(0, cur.remainingMs());
        float frac = left / (float) total;
        Color c = frac > 0.5f ? Theme.mix(Theme.WARN, Theme.GOOD, (frac - 0.5f) / 0.5f)
                : Theme.mix(Theme.BAD, Theme.WARN, frac / 0.5f);
        int secs = (int) Math.ceil(left / 1000.0);
        boolean urgent = left > 0 && secs <= 5;
        float pulse = urgent ? (float) Math.abs(Math.sin(now / 150.0)) : 0;
        float cx = x + d / 2f, cy = y + d / 2f;
        Theme.glow(g, cx, cy, d * (0.75f + 0.25f * pulse), Theme.alpha(c, urgent ? 150 : 70));
        g.setColor(new Color(0x12142C));
        g.fill(new Ellipse2D.Float(x, y, d, d));
        g.setStroke(new BasicStroke(9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Theme.alpha(Color.WHITE, 22));
        g.draw(new Ellipse2D.Float(x + 6, y + 6, d - 12, d - 12));
        g.setColor(c);
        if (frac > 0) g.draw(new Arc2D.Float(x + 6, y + 6, d - 12, d - 12, 90, 360 * frac, Arc2D.OPEN));
        g.setFont(Theme.display(34f + 6 * pulse));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(urgent ? Theme.mix(Color.WHITE, Theme.BAD, pulse) : Color.WHITE);
        Theme.centered(g, String.valueOf(secs), cx, cy + (fm.getAscent() - fm.getDescent()) / 2.0 - 4);
        g.setFont(Theme.font(Font.BOLD, 10f));
        g.setColor(Theme.MUTED);
        Theme.centered(g, "SEC", cx, cy + 26);
    }

    // ---- FUNDI I RAUNDIT ----

    private void paintRoundEnd(Graphics2D g, int w, int bottom) {
        long now = System.currentTimeMillis();
        g.setFont(Theme.display(30f));
        g.setColor(Theme.TEXT);
        Theme.centered(g, roundTitle, w / 2.0, PAD + 40);

        int colW = w / Math.max(1, tasks.size()); // nje kolone per cdo detyre te raundit
        for (int i = 0; i < tasks.size(); i++) {
            Graphics2D cg = (Graphics2D) g.create();
            cg.translate(i * colW, 0);
            paintTaskResult(cg, tasks.get(i), colW, bottom, now);
            cg.dispose();
        }

        float blink = (float) (0.5 + 0.5 * Math.sin(now / 300.0));
        g.setFont(Theme.font(Font.ITALIC, 15f));
        g.setColor(Theme.alpha(Theme.MUTED, 120 + (int) (135 * blink)));
        Theme.centered(g, round >= totalRounds ? "Final results are coming..." : "Next round is coming...", w / 2.0, bottom + 4);
    }

    private void paintTaskResult(Graphics2D g, TaskState s, int w, int bottom, long now) {
        String revealed = s.revealed;
        g.setFont(Theme.font(Font.BOLD, 13f));
        g.setColor(Theme.mix(Theme.type(s.task.getType()), Color.WHITE, 0.2f));
        Theme.centered(g, "TASK #" + s.task.getId() + "  -  CORRECT ANSWER", w / 2.0, PAD + 86);

        // kutia me pergjigjen e sakte (fonti zvogelohet nese pergjigjja eshte e gjate)
        float size = 32f;
        g.setFont(Theme.display(size));
        while (g.getFontMetrics().stringWidth(revealed) > w - 2 * PAD - 60 && size > 14) {
            size -= 1f;
            g.setFont(Theme.display(size));
        }
        FontMetrics fm = g.getFontMetrics();
        int bw = Math.min(w - 2 * PAD, fm.stringWidth(revealed) + 70), bh = 72;
        float pop = Theme.easeOutBack((now - modeStart) / 500f);
        Graphics2D bg = (Graphics2D) g.create();
        bg.translate(w / 2.0, PAD + 98 + bh / 2.0);
        bg.scale(pop, pop);
        RoundRectangle2D box = new RoundRectangle2D.Float(-bw / 2f, -bh / 2f, bw, bh, 22, 22);
        Theme.glow(bg, 0, 0, bw * 0.6f, Theme.alpha(Theme.GOOD, 50));
        bg.setColor(Theme.alpha(Theme.GOOD, 34));
        bg.fill(box);
        bg.setColor(Theme.GOOD);
        bg.setStroke(new BasicStroke(2f));
        bg.draw(box);
        bg.setFont(g.getFont());
        Theme.centered(bg, Theme.ellipsize(revealed, fm, bw - 30), 0, (fm.getAscent() - fm.getDescent()) / 2.0);
        bg.dispose();

        String mine = s.myStatus;
        Color mineColor = s.myStatusColor;
        if (mine == null || !s.answered) {
            mine = "You didn't answer this one.";
            mineColor = Theme.MUTED;
        }
        g.setFont(Theme.font(Font.BOLD, 17f));
        g.setColor(mineColor);
        Theme.centered(g, "You: " + Theme.ellipsize(mine, g.getFontMetrics(), w - 2 * PAD - 60), w / 2.0, PAD + 214);

        // kush e qelloi
        List<String> correct = new ArrayList<>();
        for (Map.Entry<String, String> e : s.answers.entrySet()) {
            if ("FIRST".equals(e.getValue())) correct.add(0, e.getKey());
            else if ("CORRECT".equals(e.getValue())) correct.add(e.getKey());
        }
        int top = PAD + 262;
        g.setFont(Theme.font(Font.BOLD, 13f));
        g.setColor(Theme.MUTED);
        Theme.centered(g, "GOT IT RIGHT", w / 2.0, top);
        if (correct.isEmpty()) {
            g.setFont(Theme.font(Font.BOLD, 20f));
            g.setColor(Theme.BAD);
            Theme.centered(g, "Nobody got it right this time!", w / 2.0, top + 50);
        } else {
            int slot = 120;
            int count = Math.min(correct.size(), Math.max(1, (w - 2 * PAD) / slot));
            float d = Math.max(40, Math.min(70, bottom - top - 80));
            for (int i = 0; i < count; i++) {
                String name = correct.get(i);
                float delay = Theme.easeOutBack((now - modeStart - 250 - i * 120) / 450f);
                if (delay <= 0) continue;
                float x = w / 2f - (count - 1) * slot / 2f + i * slot;
                float y = top + 22 + d / 2;
                boolean first = "FIRST".equals(s.answers.get(name));
                Graphics2D ag = (Graphics2D) g.create();
                ag.translate(x, y);
                ag.scale(delay, delay);
                Theme.avatar(ag, numberOf(name), 0, 0, d, first);
                if (first) Theme.paintCrown(ag, -14, -d / 2 - 16, 28, 18);
                ag.dispose();
                g.setFont(Theme.font(Font.BOLD, 14f));
                g.setColor(Theme.mix(Theme.player(numberOf(name)), Color.WHITE, 0.3f));
                Theme.centered(g, Theme.ellipsize(name, g.getFontMetrics(), slot - 10), x, y + d / 2 + 20);
                if (first) {
                    g.setFont(Theme.font(Font.BOLD, 11f));
                    g.setColor(Theme.GOLD);
                    Theme.centered(g, "FIRST +5", x, y + d / 2 + 35);
                }
            }
        }
    }

    // ---- FUNDI I LOJES ----

    private void paintGameOver(Graphics2D g, int w, int bottom) {
        long now = System.currentTimeMillis();
        float cx = w / 2f;
        g.setFont(Theme.font(Font.BOLD, 15f));
        g.setColor(Theme.GOLD);
        Theme.centered(g, "G A M E   O V E R", cx, PAD + 10);

        float acy = PAD + 105;
        if (winners.isEmpty()) {
            g.setFont(Theme.display(36f));
            g.setColor(Theme.TEXT);
            Theme.centered(g, "No winner this time", cx, acy + 10);
            g.setFont(Theme.font(Font.PLAIN, 17f));
            g.setColor(Theme.MUTED);
            Theme.centered(g, "Nobody scored any points.", cx, acy + 44);
        } else {
            Color wc = Theme.player(numberOf(winners.get(0)));
            // rreze qe rrotullohen pas fituesit
            Graphics2D rg = (Graphics2D) g.create();
            rg.translate(cx, acy);
            rg.rotate(now / 2500.0);
            for (int i = 0; i < 14; i++) {
                Path2D ray = new Path2D.Float();
                ray.moveTo(0, 0);
                ray.lineTo(150, -14);
                ray.lineTo(150, 14);
                ray.closePath();
                rg.setColor(Theme.alpha(wc, 30));
                rg.fill(ray);
                rg.rotate(Math.PI * 2 / 14);
            }
            rg.dispose();
            float pop = Theme.easeOutBack((now - modeStart) / 650f);
            Graphics2D ag = (Graphics2D) g.create();
            ag.translate(cx, acy);
            ag.scale(pop, pop);
            float d = 100;
            // disa fitues (barazim): avataret njeri pas tjetrit
            int n = Math.min(winners.size(), 4);
            for (int i = 0; i < n; i++) {
                float ox = (i - (n - 1) / 2f) * (d + 14);
                Theme.avatar(ag, numberOf(winners.get(i)), ox, 0, d, true);
                float bob = (float) Math.sin(now / 300.0 + i) * 3;
                Theme.paintCrown(ag, ox - 24, -d / 2 - 34 + bob, 48, 30);
            }
            ag.dispose();

            boolean iWon = winners.contains(me);
            g.setFont(Theme.display(34f));
            g.setColor(iWon ? Theme.GOLD : Theme.mix(wc, Color.WHITE, 0.25f));
            Theme.centered(g, iWon ? "YOU WIN!" : String.join(" & ", winners) + " WINS!", cx, acy + d / 2 + 48);
            g.setFont(Theme.font(Font.PLAIN, 17f));
            g.setColor(Theme.MUTED);
            Theme.centered(g, winnerText, cx, acy + d / 2 + 74);
        }

        paintPodium(g, w, bottom, now);
    }

    private void paintPodium(Graphics2D g, int w, int bottom, long now) {
        int n = Math.min(3, ranking.size());
        if (n == 0) return;
        int[] order = n == 1 ? new int[]{0} : (n == 2 ? new int[]{1, 0} : new int[]{1, 0, 2});
        int[] heights = {92, 68, 50};
        int bw = 120, gap = 14;
        int total = order.length * bw + (order.length - 1) * gap;
        int x0 = (w - total) / 2;
        float grow = Theme.easeOut((now - modeStart - 300) / 800f);
        for (int i = 0; i < order.length; i++) {
            int rank = order[i];
            String name = ranking.get(rank);
            int num = numberOf(name);
            Color c = Theme.player(num);
            int bh = (int) (heights[rank] * grow);
            int x = x0 + i * (bw + gap);
            int y = bottom - bh;
            if (bh > 0) {
                RoundRectangle2D block = new RoundRectangle2D.Float(x, y, bw, bh + 10, 16, 16);
                g.setPaint(new GradientPaint(0, y, Theme.mix(c, Color.WHITE, 0.15f), 0, bottom, Theme.mix(c, Color.BLACK, 0.45f)));
                g.fill(block);
                g.setFont(Theme.display(28f));
                g.setColor(Theme.alpha(Color.WHITE, 230));
                if (bh > 34) Theme.centered(g, String.valueOf(rank + 1), x + bw / 2.0, y + 34);
                g.setFont(Theme.font(Font.BOLD, 13f));
                Integer s = finalScores.get(name);
                if (bh > 54) Theme.centered(g, (s == null ? 0 : s) + " pts", x + bw / 2.0, y + 52);
            }
            float d = 50;
            Theme.avatar(g, num, x + bw / 2f, y - d / 2 - 6, d, rank == 0);
            g.setFont(Theme.font(Font.BOLD, 14f));
            g.setColor(Theme.TEXT);
            Theme.centered(g, Theme.ellipsize(name, g.getFontMetrics(), bw), x + bw / 2.0, y - d - 14);
        }
    }

    // ---- SHKEPUTJA ----

    private void paintDisconnected(Graphics2D g, int w, int h) {
        float cx = w / 2f, cy = h * 0.32f;
        Theme.glow(g, cx, cy, 110, Theme.alpha(Theme.BAD, 90));
        g.setColor(Theme.BAD);
        g.fill(new Ellipse2D.Float(cx - 44, cy - 44, 88, 88));
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(Theme.cross(cx - 17, cy - 17, 34, 34));
        g.setFont(Theme.display(38f));
        g.setColor(Theme.TEXT);
        Theme.centered(g, "Disconnected", cx, cy + 100);
        g.setFont(Theme.font(Font.PLAIN, 17f));
        g.setColor(Theme.MUTED);
        Theme.centered(g, disconnectReason, cx, cy + 134);
    }
}
