package common;

import java.io.IOException;

/**
 * Perdoret vetem kur sherbimi niset nga Server / ServerGUI (me -Dlauncher.child=true).
 * Nese dritarja e serverit mbyllet (edhe me "Stop" ne VS Code), stdin mbyllet dhe
 * sherbimi ndalet vete, qe portet te mos mbeten te zena.
 */
public final class ParentWatch {
    private ParentWatch() {}

    public static void start() {
        if (!Boolean.getBoolean("launcher.child")) return;
        Thread t = new Thread(() -> {
            try {
                while (System.in.read() != -1) { /* prit derisa prindi te mbyllet */ }
            } catch (IOException ignored) { }
            System.exit(0);
        }, "parent-watch");
        t.setDaemon(true);
        t.start();
    }
}
