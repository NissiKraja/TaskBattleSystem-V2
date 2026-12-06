package gui;

import common.Message;
import common.Task;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ekrani i lojes: shiriti lart, skena ne mes, tabela dhe feed-i live djathtas.
 * Merr mesazhet nga GameClient (ne EDT) dhe i kthen ne animacione.
 */
public class GamePanel extends JPanel implements GameClient.Listener {
    private static final Pattern PLAYER = Pattern.compile("P(\\d+) (\\w+)");
    private static final Pattern FEED = Pattern.compile(
            "^(\\w+) answered task #(\\d+): (CORRECT|WRONG|TOO LATE)(?: \\+(\\d+))?( \\(first!\\))?");
    private static final Pattern SCORE_LINE = Pattern.compile("^\\s*\\d+\\.\\s+(\\w+)\\s+(-?\\d+) pts");
    private static final Pattern ROUND = Pattern.compile("Round (\\d+)/(\\d+)");
    private static final Pattern ROUNDS = Pattern.compile("(\\d+) rounds");
    private static final Pattern LOBBY = Pattern.compile("starts in (\\d+) seconds");
    private static final Pattern REVEAL = Pattern.compile("Correct answer for #(\\d+): (.*)");
    private static final Pattern WINNER = Pattern.compile("WINNER: (.*)");
    private static final Pattern POINTS = Pattern.compile("\\+(\\d+)");
    private static final Pattern JOINED = Pattern.compile("^(\\w+) \\(P(\\d+)\\) joined");
    private static final Pattern LEFT = Pattern.compile("^(\\w+) left the battle");

    private final String me;
    private final EffectsLayer fx;
    private final StagePanel stage;
    private final ScoreboardPanel board;
    private final FeedPanel feed = new FeedPanel();
    private final TopBar top = new TopBar();
    private final Map<String, Integer> numbers = new LinkedHashMap<>();

    private int round, totalRounds;
    private String status = "LOBBY";
    private boolean disconnected;

    public GamePanel(GameClient client, String me, String welcome, EffectsLayer fx, Runnable onLeave) {
        super(new BorderLayout(18, 16));
        this.me = me;
        this.fx = fx;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(12, 22, 22, 22));

        stage = new StagePanel(me, new StagePanel.Actions() {
            @Override public void submit(int taskId, String answer) {
                client.sendAnswer(taskId, answer);
            }
            @Override public void leave() {
                onLeave.run();
            }
        });
        board = new ScoreboardPanel(me, "SCOREBOARD");

        JPanel side = new JPanel(new BorderLayout(0, 16));
        side.setOpaque(false);
        side.setPreferredSize(new Dimension(330, 100));
        Widgets.Card boardCard = new Widgets.Card(new BorderLayout(), 26);
        boardCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 14, 14));
        boardCard.add(board);
        Widgets.Card feedCard = new Widgets.Card(new BorderLayout(), 26);
        feedCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        feedCard.setPreferredSize(new Dimension(330, 270));
        feedCard.add(feed);
        side.add(boardCard, BorderLayout.CENTER);
        side.add(feedCard, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(stage, BorderLayout.CENTER);
        add(side, BorderLayout.EAST);

        stage.showLobby(welcome);
        feed.system(welcome, Theme.ACCENT2);
    }

    public void dispose() {
        stage.stop();
        top.timer.stop();
    }

    // ---------------------- Mesazhet nga serveri ----------------------

    @Override
    public void onMessage(Message m) {
        if (disconnected) return;
        String text = m.getText() == null ? "" : m.getText();
        switch (m.getType()) {
            case PLAYER_LIST: onPlayerList(text); break;
            case FEED: onFeed(text, m.getTaskId()); break;
            case GAME_START: onGameStart(text); break;
            case TASK: onTask(m.getTask(), text); break;
            case RESULT: onResult(m.getTaskId(), text); break;
            case ROUND_END: onRoundEnd(text); break;
            case GAME_OVER: onGameOver(text); break;
            case INFO: onInfo(text); break;
            case SCOREBOARD: board.setScores(parseScores(text)); break;
            case ERROR:
                if (m.getTaskId() > 0) stage.setResult(m.getTaskId(), text, Theme.BAD);
                fx.toast(text, Theme.BAD);
                feed.system(text, Theme.BAD);
                break;
            default:
                break;
        }
        top.repaint();
    }

    @Override
    public void onDisconnected(String reason) {
        if (disconnected) return;
        disconnected = true;
        status = "OFFLINE";
        fx.flash(Theme.BAD);
        stage.showDisconnected(reason);
        feed.system(reason, Theme.BAD);
        top.repaint();
    }

    private void onPlayerList(String text) {
        numbers.clear();
        Matcher mm = PLAYER.matcher(text);
        while (mm.find()) numbers.put(mm.group(2), Integer.parseInt(mm.group(1)));
        board.setPlayers(numbers);
        stage.setPlayers(numbers);
    }

    private int numberOf(String name) {
        Integer n = numbers.get(name);
        return n == null ? 0 : n;
    }

    private void onFeed(String text, int taskId) {
        Matcher mm = FEED.matcher(text);
        if (!mm.find()) {
            feed.system(text, Theme.MUTED);
            return;
        }
        String name = mm.group(1);
        int num = numberOf(name);
        String what = mm.group(3);
        if (what.equals("CORRECT")) {
            int pts = mm.group(4) == null ? 0 : Integer.parseInt(mm.group(4));
            boolean first = mm.group(5) != null;
            board.addPoints(name, pts);
            stage.markAnswer(name, taskId, first ? "FIRST" : "CORRECT");
            feed.player(num, name, first ? "was FIRST! +" + pts : "got it right +" + pts, first ? Theme.GOLD : Theme.GOOD);
            if (first && !name.equals(me)) fx.toast("P" + num + " " + name + " answered first!", Theme.player(num));
        } else if (what.equals("WRONG")) {
            stage.markAnswer(name, taskId, "WRONG");
            feed.player(num, name, "answered wrong", Theme.BAD);
        } else {
            stage.markAnswer(name, taskId, "LATE");
            feed.player(num, name, "was too late", Theme.WARN);
        }
    }

    private void onGameStart(String text) {
        round = 0;
        totalRounds = 0;
        Matcher mm = ROUNDS.matcher(text);
        if (mm.find()) totalRounds = Integer.parseInt(mm.group(1));
        status = "STARTING";
        board.resetScores();
        stage.lobbyCountdown(3, text);
        feed.system(text, Theme.ACCENT2);
        fx.banner("BATTLE START!", totalRounds > 0 ? totalRounds + " rounds  -  fastest correct answer gets +5" : null,
                Theme.ACCENT, 2300);
    }

    private void onTask(Task t, String text) {
        if (t == null) return;
        Matcher mm = ROUND.matcher(text);
        if (mm.find()) {
            round = Integer.parseInt(mm.group(1));
            totalRounds = Integer.parseInt(mm.group(2));
        }
        status = totalRounds > 0 ? "ROUND " + round + " / " + totalRounds : "ROUND " + round;
        boolean first = stage.addTask(t, round, totalRounds);
        if (first) fx.banner("ROUND " + round, Theme.typeLabel(t.getType()), Theme.type(t.getType()), 900);
        else fx.toast("Task #" + t.getId() + " is open too!", Theme.type(t.getType()));
    }

    private static Map<String, Integer> parseScores(String text) {
        Map<String, Integer> scores = new HashMap<>();
        for (String line : text.split("\n")) {
            Matcher sl = SCORE_LINE.matcher(line);
            if (sl.find()) scores.put(sl.group(1), Integer.parseInt(sl.group(2)));
        }
        return scores;
    }

    private void onResult(int taskId, String text) {
        int pts = 0;
        Matcher mm = POINTS.matcher(text);
        while (mm.find()) pts += Integer.parseInt(mm.group(1));
        if (text.startsWith("Correct")) {
            boolean first = text.contains("first");
            fx.flash(Theme.GOOD);
            floatOverStage("+" + pts, first ? Theme.GOLD : Theme.GOOD);
            stage.setResult(taskId, "Correct! +" + pts + (first ? "   You were the FASTEST!" : ""), Theme.GOOD);
            if (first) fx.toast("You were first! +5 bonus", Theme.GOLD);
        } else if (text.startsWith("Wrong")) {
            fx.flash(Theme.BAD);
            stage.shake();
            stage.setResult(taskId, text, Theme.BAD);
        } else if (text.startsWith("Too late")) {
            fx.flash(Theme.WARN);
            stage.setResult(taskId, text, Theme.WARN);
        } else {
            stage.setResult(taskId, text, Theme.MUTED);
        }
    }

    private void onRoundEnd(String text) {
        int r = round, n = totalRounds;
        Matcher mm = ROUND.matcher(text);
        if (mm.find()) {
            r = Integer.parseInt(mm.group(1));
            n = Integer.parseInt(mm.group(2));
            round = r;
            totalRounds = n;
        }
        Map<Integer, String> revealed = new LinkedHashMap<>();
        for (String line : text.split("\n")) {
            Matcher rv = REVEAL.matcher(line);
            if (rv.find()) revealed.put(Integer.parseInt(rv.group(1)), rv.group(2).trim());
        }
        board.setScores(parseScores(text));
        status = "RESULTS";
        stage.showRoundEnd(n > 0 ? "ROUND " + r + " / " + n + " COMPLETE" : "ROUND COMPLETE", revealed);
        feed.system("Round " + r + " over", Theme.ACCENT2);
        revealed.forEach((id, answer) -> feed.system("#" + id + ": " + answer, Theme.ACCENT2));
    }

    private void onGameOver(String text) {
        String winnerText = "";
        Map<String, Integer> scores = new HashMap<>();
        for (String line : text.split("\n")) {
            Matcher wm = WINNER.matcher(line);
            if (wm.find()) winnerText = wm.group(1).trim();
            Matcher sl = SCORE_LINE.matcher(line);
            if (sl.find()) scores.put(sl.group(1), Integer.parseInt(sl.group(2)));
        }
        board.setScores(scores);
        List<String> winners = new ArrayList<>();
        int with = winnerText.indexOf(" with ");
        if (with > 0) {
            for (String n : winnerText.substring(0, with).split(" & ")) winners.add(n.trim());
        }
        Map<String, Integer> finalScores = new HashMap<>();
        for (String n : board.ranking()) finalScores.put(n, board.scoreOf(n));
        status = "GAME OVER";
        stage.showGameOver(winnerText, winners, board.ranking(), finalScores);

        List<Color> colors = new ArrayList<>();
        for (String w : winners) {
            colors.add(Theme.player(numberOf(w)));
            colors.add(Theme.player(numberOf(w)));
        }
        colors.add(Theme.GOLD);
        colors.add(Color.WHITE);
        for (Color c : Theme.allPlayerColors()) colors.add(c);
        fx.confetti(colors.toArray(new Color[0]), 240);
        if (winners.contains(me)) fx.banner("YOU WIN!", winnerText, Theme.GOLD, 2800);
        else if (!winners.isEmpty()) fx.banner("GAME OVER", "Winner: " + winnerText, Theme.ACCENT, 2600);
        else fx.banner("GAME OVER", "Nobody scored this time", Theme.ACCENT, 2400);
        feed.system("Game over! " + (winnerText.isEmpty() ? "" : "Winner: " + winnerText), Theme.GOLD);
    }

    private void onInfo(String text) {
        Matcher lobby = LOBBY.matcher(text);
        Matcher joined = JOINED.matcher(text);
        Matcher left = LEFT.matcher(text);
        if (lobby.find()) {
            status = "LOBBY";
            stage.lobbyCountdown(Integer.parseInt(lobby.group(1)), text);
            feed.system(text, Theme.ACCENT2);
        } else if (joined.find()) {
            int num = Integer.parseInt(joined.group(2));
            String name = joined.group(1);
            fx.toast("P" + num + " " + name + " joined the battle", Theme.player(num));
            feed.player(num, name, "joined the battle", Theme.MUTED);
        } else if (left.find()) {
            String name = left.group(1);
            int num = numberOf(name);
            fx.toast((num > 0 ? "P" + num + " " : "") + name + " left the battle", Theme.MUTED);
            feed.player(num, name, "left the battle", Theme.MUTED);
        } else {
            feed.system(text, Theme.MUTED);
        }
    }

    private void floatOverStage(String text, Color c) {
        Point p = SwingUtilities.convertPoint(stage, stage.getWidth() / 2, stage.getHeight() / 2, fx);
        fx.floatText(text, c, p.x, p.y);
    }

    // ---------------------- Shiriti lart ----------------------

    /** Logo, gjendja e lojes dhe "une": avatari, emri, renditja dhe piket. */
    private class TopBar extends JComponent {
        private float shown;
        final Timer timer = new Timer(33, e -> {
            float target = board.scoreOf(me);
            if (Math.abs(target - shown) > 0.05f) {
                shown += (target - shown) * 0.15f;
                repaint();
            } else if (shown != target) {
                shown = target;
                repaint();
            }
        });

        TopBar() {
            setPreferredSize(new Dimension(100, 74));
            timer.start();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Theme.hq(g);
            int w = getWidth(), h = getHeight();

            // logo
            g.setFont(Theme.display(28f));
            FontMetrics fm = g.getFontMetrics();
            String logo = "TASK BATTLE";
            g.setPaint(new GradientPaint(0, 0, Theme.ACCENT, fm.stringWidth(logo), 0, Theme.ACCENT2));
            g.drawString(logo, 2, h / 2 + 10);
            g.setFont(Theme.font(Font.PLAIN, 12f));
            g.setColor(Theme.MUTED);
            g.drawString("distributed quiz  -  sockets + RMI", 4, h / 2 + 28);

            // gjendja ne mes
            g.setFont(Theme.font(Font.BOLD, 14f));
            fm = g.getFontMetrics();
            int pw = fm.stringWidth(status) + 40, ph = 34;
            float px = (w - pw) / 2f, py = (h - ph) / 2f;
            Color sc = disconnected ? Theme.BAD : Theme.ACCENT;
            g.setColor(Theme.alpha(sc, 40));
            g.fill(new RoundRectangle2D.Float(px, py, pw, ph, ph, ph));
            g.setColor(Theme.alpha(sc, 160));
            g.draw(new RoundRectangle2D.Float(px, py, pw, ph, ph, ph));
            g.setColor(Theme.TEXT);
            g.drawString(status, px + 20, py + (ph - fm.getHeight()) / 2f + fm.getAscent());

            // une (djathtas)
            int num = numberOf(me);
            String score = String.valueOf(Math.round(shown));
            g.setFont(Theme.display(32f));
            FontMetrics sfm = g.getFontMetrics();
            int sw = sfm.stringWidth(score);
            int right = w - 4;
            g.setColor(Theme.player(num));
            g.drawString(score, right - sw - 34, h / 2 + 12);
            g.setFont(Theme.font(Font.BOLD, 12f));
            g.setColor(Theme.MUTED);
            g.drawString("PTS", right - 30, h / 2 + 12);

            int nameRight = right - sw - 52;
            g.setFont(Theme.font(Font.BOLD, 18f));
            FontMetrics nfm = g.getFontMetrics();
            g.setColor(Theme.TEXT);
            g.drawString(me, nameRight - nfm.stringWidth(me), h / 2 - 2);
            int rank = board.rankOf(me);
            String sub = (num > 0 ? "Player " + num : "") + (rank > 0 ? "  -  Rank #" + rank + " of " + board.playerCount() : "");
            g.setFont(Theme.font(Font.PLAIN, 13f));
            FontMetrics subFm = g.getFontMetrics();
            g.setColor(Theme.MUTED);
            g.drawString(sub, nameRight - subFm.stringWidth(sub), h / 2 + 17);
            int textW = Math.max(nfm.stringWidth(me), subFm.stringWidth(sub));
            Theme.avatar(g, num, nameRight - textW - 34, h / 2.0, 50, true);
            g.dispose();
        }
    }
}
