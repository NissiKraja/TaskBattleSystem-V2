package task;

import common.Connection;
import common.Log;
import common.Message;
import common.MessageType;
import common.ParentWatch;
import common.Role;
import common.ScoreRemote;
import common.Task;

import java.io.IOException;
import java.net.Socket;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Arrays;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * TASK SERVICE.
 * Krijon detyrat, ia regjistron pergjigjen e sakte Score Service-it (RMI)
 * dhe ia dergon detyren Gateway-t me socket, qe ta shperndaje te lojtaret.
 *
 * Ne cdo raund dergon DY detyra qe jane aktive njekohesisht.
 *
 * Perdorimi: java -cp bin task.TaskService [gatewayHost] [scoreHost] [rounds] [auto]
 * Me "auto" lojerat fillojne vete (keshtu e nis Server / ServerGUI).
 * Ne console shkruaj: start  (ose: start 8), players, quit
 */
public class TaskService {
    private static final String NAME = "TASK";
    /** Sa detyra jane aktive njekohesisht ne nje raund, dhe sa sekonda pas njera-tjetres dergohen. */
    private static final int TASKS_PER_ROUND = 2;
    private static final int TASK_STAGGER_SECONDS = 4;
    private static final int PAUSE_BETWEEN_ROUNDS_SECONDS = 5;

    private final AtomicInteger players = new AtomicInteger();
    private volatile boolean connected = true;
    private Connection gateway;
    private ScoreRemote score;
    private String scoreHost;

    public static void main(String[] args) {
        String gatewayHost = args.length > 0 ? args[0] : "localhost";
        String scoreHost = args.length > 1 ? args[1] : gatewayHost;
        int rounds = args.length > 2 ? parseRounds(args[2]) : 6;
        if (rounds < 1) {
            System.out.println("The number of rounds must be a positive number.");
            return;
        }
        ParentWatch.start();
        // Mos prit pafundesisht nese laptopi i Score Service humb rrjetin
        System.setProperty("sun.rmi.transport.tcp.responseTimeout", "5000");
        new TaskService().run(gatewayHost, scoreHost, rounds, args.length > 3 && args[3].equals("auto"));
    }

    /** Kthen -1 nese teksti nuk eshte numer pozitiv. */
    private static int parseRounds(String s) {
        try {
            int n = Integer.parseInt(s);
            return n > 0 ? n : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Sa sekonda pritet per lojtare te tjere para se te filloje loja automatike. */
    private static final int LOBBY_SECONDS = 15;

    /**
     * @param auto true = lojerat fillojne vete sapo lidhet nje lojtar (perdoret nga Server.java),
     *             false = pret komanden "start" ne console.
     */
    public void run(String gatewayHost, String scoreHost, int defaultRounds, boolean auto) {
        this.scoreHost = scoreHost;
        try {
            connectScore();
            Log.info(NAME, "Connected to Score Service via RMI at " + scoreHost);

            gateway = new Connection(new Socket(gatewayHost, gatewayPort()));
            gateway.send(Message.of(MessageType.REGISTER, "TaskService", Role.TASK_SERVICE.name()));
            Message reply = gateway.receive();
            if (reply.getType() != MessageType.REGISTERED) {
                Log.error(NAME, "Gateway refused registration: " + reply.getText());
                return;
            }
            Log.info(NAME, reply.getText());
            String count = reply.getText().replaceAll(".*Players online: ", "").trim();
            if (count.matches("\\d+")) players.set(Integer.parseInt(count));
        } catch (Exception e) {
            Log.error(NAME, "Could not start: " + e.getMessage());
            Log.error(NAME, "Is the Score Service running on " + scoreHost + " and the Gateway on " + gatewayHost + "?");
            return;
        }

        Thread listener = new Thread(this::listen, "gateway-listener");
        listener.setDaemon(true);
        listener.start();

        if (auto) {
            autoLoop(defaultRounds);
            return;
        }

        System.out.println("\nCommands: start [rounds]  |  players  |  quit");
        Scanner in = new Scanner(System.in);
        while (connected && in.hasNextLine()) {
            String[] cmd = in.nextLine().trim().split("\\s+");
            switch (cmd[0].toLowerCase()) {
                case "start":
                    int rounds = cmd.length > 1 ? parseRounds(cmd[1]) : defaultRounds;
                    if (rounds < 1) System.out.println("'" + cmd[1] + "' is not a valid number of rounds. Example: start 6");
                    else playGame(rounds);
                    System.out.println("\nCommands: start [rounds]  |  players  |  quit");
                    break;
                case "players":
                    System.out.println("Players online: " + players.get());
                    break;
                case "quit":
                    gateway.close();
                    return;
                case "":
                    break;
                default:
                    System.out.println("Unknown command. Use: start [rounds], players, quit");
            }
        }
        gateway.close();
    }

    /** Modaliteti automatik: pret lojtare, numeron 15 sekonda, luan, perserit. */
    private void autoLoop(int rounds) {
        Log.info(NAME, "Auto mode: a game starts " + LOBBY_SECONDS + "s after the first player joins.");
        while (connected) {
            while (connected && players.get() == 0) sleep(1);
            try {
                gateway.send(Message.of(MessageType.INFO, "TaskService",
                        "Next game starts in " + LOBBY_SECONDS + " seconds. Waiting for more players..."));
            } catch (IOException e) {
                return;
            }
            Log.info(NAME, "Lobby open, game starts in " + LOBBY_SECONDS + "s");
            sleep(LOBBY_SECONDS);
            playGame(rounds);
            sleep(PAUSE_BETWEEN_ROUNDS_SECONDS * 2);
        }
    }

    /** Thread qe degjon mesazhet nga Gateway (numri i lojtareve, gabime, tabela). */
    private void listen() {
        try {
            while (true) {
                Message m = gateway.receive();
                if (m.getType() == MessageType.INFO && m.getText().startsWith("PLAYERS ")) {
                    players.set(Integer.parseInt(m.getText().substring(8).trim()));
                    Log.info(NAME, "Players online: " + players.get());
                } else if (m.getType() == MessageType.SCOREBOARD) {
                    System.out.println(m.getText());
                } else {
                    Log.info(NAME, "Gateway says: " + m.getType() + " " + m.getText());
                }
            }
        } catch (IOException | ClassNotFoundException e) {
            connected = false;
            Log.error(NAME, "Lost connection to Gateway. Stopping.");
            System.exit(1);
        }
    }

    private void connectScore() throws RemoteException, NotBoundException {
        Registry registry = LocateRegistry.getRegistry(scoreHost, ScoreRemote.REGISTRY_PORT);
        score = (ScoreRemote) registry.lookup(ScoreRemote.SERVICE_NAME);
    }

    /** Regjistron detyren. Nese Score Service u rinis, e kerkon perseri ne registry (deri ne 5 prova). */
    private void registerTask(Task t, String answer) throws RemoteException {
        for (int attempt = 1; ; attempt++) {
            try {
                if (attempt > 1) connectScore();
                score.registerTask(t, answer);
                return;
            } catch (RemoteException | NotBoundException e) {
                Log.error(NAME, "Score Service not reachable (attempt " + attempt + "/5)");
                if (attempt == 5) throw new RemoteException("Score Service is offline", e);
                if (attempt > 1) sleep(2);
            }
        }
    }

    private void playGame(int rounds) {
        if (players.get() == 0) {
            Log.error(NAME, "No players connected yet. Start some Solver services first.");
            return;
        }
        TaskFactory factory = new TaskFactory();
        rounds = Math.min(rounds, factory.size() / TASKS_PER_ROUND);
        try {
            gateway.send(Message.of(MessageType.GAME_START, "TaskService",
                    "TASK BATTLE begins! " + rounds + " rounds, " + TASKS_PER_ROUND + " tasks at the same time. Fastest correct answer gets a bonus."));
            Log.info(NAME, "Game started with " + players.get() + " player(s), " + rounds + " rounds");
            sleep(3);

            for (int round = 1; round <= rounds && connected; round++) {
                if (players.get() == 0) {
                    Log.info(NAME, "All players left. Game cancelled.");
                    return;
                }
                int[] ids = new int[TASKS_PER_ROUND];
                long roundEnd = 0;
                for (int i = 0; i < TASKS_PER_ROUND; i++) {
                    if (i > 0) sleep(TASK_STAGGER_SECONDS);   // detyra tjeter vjen nderkohe qe e para eshte aktive
                    TaskFactory.GeneratedTask g = factory.next();
                    Task t = g.task;
                    ids[i] = t.getId();
                    registerTask(t, g.answer);                // RMI: pergjigjja shkon vetem te Score Service
                    gateway.send(Message.task("TaskService", t)  // Socket: detyra shkon te lojtaret
                            .withText("Round " + round + "/" + rounds));
                    Log.info(NAME, "Round " + round + "/" + rounds + ": sent " + t);
                    // koha e detyres + 2s per vonesen e rrjetit
                    roundEnd = Math.max(roundEnd, System.currentTimeMillis() + (t.getTimeLimitSeconds() + 2) * 1000L);
                }
                Log.info(NAME, "Active at the same time: tasks " + Arrays.toString(ids));

                sleepMillis(roundEnd - System.currentTimeMillis());
                gateway.send(Message.of(MessageType.ROUND_END, "TaskService",
                        "Round " + round + "/" + rounds + " is over!").withTaskIds(ids));
                Log.info(NAME, "Round " + round + " ended");
                if (round < rounds) sleep(PAUSE_BETWEEN_ROUNDS_SECONDS);
            }
            gateway.send(Message.of(MessageType.GAME_OVER, "TaskService", "GAME OVER!"));
            Log.info(NAME, "Game over");
        } catch (IOException e) {
            Log.error(NAME, "Game stopped, network error: " + e.getMessage());
        }
    }

    private static int gatewayPort() {
        return Integer.getInteger("gateway.port", 5000);
    }

    private static void sleep(int seconds) {
        sleepMillis(seconds * 1000L);
    }

    private static void sleepMillis(long millis) {
        try {
            Thread.sleep(Math.max(0, millis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
