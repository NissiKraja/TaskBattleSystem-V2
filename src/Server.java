import common.Log;
import common.ServiceLauncher;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/**
 * SERVER - nis me nje "Run" te gjitha sherbimet e serverit:
 *   1. Score Service   (Java RMI, porti 1099)
 *   2. Gateway Service (ServerSocket, porti 5000)
 *   3. Task Service    (lidhet me Gateway me Socket dhe me Score Service me RMI)
 *
 * Secili niset si aplikacion Java me vete (3 procese / JVM te ndara, shih ServiceLauncher).
 * Kjo klase vetem i nis dhe e tregon log-un e tyre ne nje dritare te vetme.
 * Ato komunikojne vetem permes rrjetit (socket + RMI).
 *
 * Lojtaret nisin Client.java. Loja fillon vete 15 sekonda pasi lidhet lojtari i pare.
 */
public class Server {
    public static void main(String[] args) throws Exception {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 6;

        System.out.println("=============================================");
        System.out.println("   DISTRIBUTED TASK BATTLE SYSTEM - SERVER");
        System.out.println("=============================================");

        try {
            launch("score.ScoreService", "Score Service started");
            launch("gateway.GatewayService", "Gateway listening", "localhost");
            launch("task.TaskService", "Auto mode", "localhost", "localhost", String.valueOf(rounds), "auto");
        } catch (java.io.IOException e) {
            Log.error("SERVER", e.getMessage() + ". Is another Server already running?");
            System.exit(1);
        }

        System.out.println();
        System.out.println("=============================================");
        System.out.println(" Server is ready! Players now run Client.java");
        System.out.println(" On this computer, press Enter for the IP.");
        System.out.println(" On other laptops, type one of these IPs:");
        for (String ip : localIps()) System.out.println("     " + ip);
        System.out.println("=============================================");
        System.out.println();
    }

    private static void launch(String mainClass, String readyText, String... args) throws Exception {
        Process p = ServiceLauncher.start(mainClass, readyText, System.out::println,
                () -> Log.error("SERVER", mainClass + " has stopped"), args);
        Log.info("SERVER", mainClass + " runs as its own process (PID " + p.pid() + ")");
    }

    /** IP-te e ketij kompjuteri ne rrjetin lokal (Wi-Fi / LAN). */
    private static java.util.List<String> localIps() {
        java.util.List<String> ips = new java.util.ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        ips.add(a.getHostAddress() + "   (" + ni.getDisplayName() + ")");
                    }
                }
            }
        } catch (Exception ignored) { }
        if (ips.isEmpty()) ips.add("(none found - run ipconfig)");
        return ips;
    }
}
