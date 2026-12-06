import solver.SolverService;

import java.util.Scanner;

/**
 * CLIENT - lojtari. Nis me "Run".
 * Pyet per IP-ne e serverit (Enter = ky kompjuter) dhe per emrin, pastaj lidhet.
 * Mund ta nisesh disa here (nje per cdo lojtar).
 */
public class Client {
    public static void main(String[] args) {
        Scanner keyboard = new Scanner(System.in);
        System.out.println("=== TASK BATTLE - PLAYER ===");

        String host = args.length > 0 ? args[0] : null;
        if (host == null) {
            System.out.print("Server IP (press Enter if the server is on this computer): ");
            host = keyboard.hasNextLine() ? keyboard.nextLine().trim() : "";
            if (host.isEmpty()) host = "localhost";
        }

        String name = args.length > 1 ? args[1] : null;
        while (true) {
            while (name == null || !name.matches("[A-Za-z0-9_]{1,12}")) {
                System.out.print("Your name (1-12 letters/digits, no spaces): ");
                if (!keyboard.hasNextLine()) return;
                name = keyboard.nextLine().trim();
            }
            if (new SolverService().run(host, name, keyboard)) return;
            name = null; // emri u refuzua (p.sh. i zene), provo nje tjeter
        }
    }
}
