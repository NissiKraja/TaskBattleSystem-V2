import gui.ClientWindow;

import javax.swing.SwingUtilities;

/**
 * CLIENT GUI - lojtari me dritare (Swing). Nis me "Run".
 * Mund ta nisesh disa here: cdo dritare eshte nje lojtar (P1, P2, P3 ...).
 * Argumente opsionale: [IP e serverit] [emri]
 */
public class ClientGUI {
    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        String host = args.length > 0 ? args[0] : "localhost";
        String name = args.length > 1 ? args[1] : "";
        SwingUtilities.invokeLater(() -> new ClientWindow(host, name).setVisible(true));
    }
}
