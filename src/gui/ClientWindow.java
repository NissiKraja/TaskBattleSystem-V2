package gui;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;

/** Dritarja e lojtarit: ekrani i hyrjes -> ekrani i lojes. */
public class ClientWindow extends JFrame {
    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards) {
        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Theme.hq(g);
            Theme.paintBackground(g, getWidth(), getHeight());
            g.dispose();
        }
    };
    private final EffectsLayer fx = new EffectsLayer();
    private final JoinPanel joinPanel;
    private GamePanel game;
    private GameClient client;

    public ClientWindow(String host, String name) {
        super("Task Battle");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setContentPane(root);
        setGlassPane(fx);
        fx.setVisible(true);
        joinPanel = new JoinPanel(this, host, name);
        root.add(joinPanel, "join");
        cards.show(root, "join");
        setSize(1280, 820);
        setMinimumSize(new Dimension(1080, 700));
        setLocationRelativeTo(null);
        setIconImage(icon());
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (client != null) client.close();
            }
        });
    }

    void startGame(GameClient c, String name, String welcome) {
        client = c;
        if (game != null) {
            game.dispose();
            root.remove(game);
        }
        game = new GamePanel(c, name, welcome, fx, this::backToJoin);
        root.add(game, "game");
        cards.show(root, "game");
        root.revalidate();
        setTitle("Task Battle - " + name);
        c.start(game);
        fx.banner("WELCOME, " + name.toUpperCase() + "!", "Waiting for the battle to begin", Theme.ACCENT, 1800);
    }

    void backToJoin() {
        if (client != null) client.close();
        client = null;
        if (game != null) {
            game.dispose();
            root.remove(game);
            game = null;
        }
        cards.show(root, "join");
        setTitle("Task Battle");
        joinPanel.reset(null);
        root.revalidate();
        root.repaint();
    }

    private static BufferedImage icon() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        Theme.hq(g);
        Theme.avatar(g, 5, 32, 32, 60, false);
        g.dispose();
        return img;
    }
}
