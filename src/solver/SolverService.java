package solver;

import common.Connection;
import common.Log;
import common.Message;
import common.MessageType;
import common.Role;
import common.Task;

import java.io.IOException;
import java.net.Socket;
import java.util.Map;
import java.util.Scanner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * SOLVER SERVICE (lojtari).
 * - Nje thread degjon detyrat nga Gateway.
 * - Per cdo detyre aktive, nje thread nga pool-i mat kohen (countdown).
 * - Thread-i kryesor lexon pergjigjet nga tastiera dhe i dergon.
 * Ka disa detyra aktive njekohesisht: pa numer, pergjigjja shkon te detyra me e vjeter e hapur;
 * "#7 racecar" i pergjigjet detyres 7.
 *
 * Perdorimi: java -cp bin solver.SolverService [gatewayHost] [emri]
 */
public class SolverService {
    private final Map<Integer, Task> activeTasks = new ConcurrentHashMap<>();
    private final ScheduledExecutorService timers = Executors.newScheduledThreadPool(4);
    private volatile boolean disconnected;
    private Connection gateway;
    private String name;

    public static void main(String[] args) {
        Scanner keyboard = new Scanner(System.in);
        String host = args.length > 0 ? args[0] : "localhost";
        String name;
        if (args.length > 1) {
            name = args[1];
        } else {
            System.out.print("Your player name: ");
            name = keyboard.hasNextLine() ? keyboard.nextLine().trim() : "player";
        }
        new SolverService().run(host, name, keyboard);
    }

    /** Kthen false nese Gateway e refuzoi emrin (qe Client te pyese per nje tjeter). */
    public boolean run(String host, String name, Scanner keyboard) {
        this.name = name;
        try {
            gateway = new Connection(new Socket(host, Integer.getInteger("gateway.port", 5000)));
            gateway.send(Message.of(MessageType.REGISTER, name, Role.SOLVER.name()));
            Message reply = gateway.receive();
            if (reply.getType() != MessageType.REGISTERED) {
                System.out.println("Could not join: " + reply.getText());
                gateway.close();
                return false;
            }
            Log.info("SOLVER", "Connected to the Gateway at " + gateway.remoteAddress() + " as '" + name + "'");
            print(reply.getText());
        } catch (IOException | ClassNotFoundException e) {
            System.out.println("Could not connect to the server at " + host + ": " + e.getMessage());
            System.out.println("Is the Server running? Is the IP correct? Is Java allowed in the firewall?");
            return true;
        }

        Thread listener = new Thread(this::listen, "task-listener");
        listener.setDaemon(true);
        listener.start();

        // Thread-i kryesor: pergjigjet nga tastiera
        while (keyboard.hasNextLine()) {
            String line = keyboard.nextLine().trim();
            if (disconnected) break;
            if (line.isEmpty()) continue;
            if (line.equalsIgnoreCase("quit")) break;
            submit(line);
        }
        gateway.close();
        timers.shutdownNow();
        System.out.println("Bye!");
        return true;
    }

    /** "pergjigje" -> detyres me te vjeter qe eshte ende e hapur; "#id pergjigje" -> nje detyre konkrete. */
    private void submit(String line) {
        int taskId = activeTasks.keySet().stream().min(Integer::compare).orElse(-1);
        String answer = line;
        if (line.startsWith("#")) {
            String[] parts = line.substring(1).split("\\s+", 2);
            try {
                taskId = Integer.parseInt(parts[0]);
                answer = parts.length > 1 ? parts[1] : "";
            } catch (NumberFormatException e) {
                System.out.println("Use: #<taskId> <answer>");
                return;
            }
        }
        if (activeTasks.remove(taskId) == null) { // nje pergjigje per detyre
            System.out.println("No active task" + (taskId > 0 ? " #" + taskId : "") + " to answer right now.");
            return;
        }
        try {
            gateway.send(Message.answer(name, taskId, answer));
            System.out.println("Sent answer for #" + taskId + ": " + answer);
            for (Task t : activeTasks.values()) print("Still open: task #" + t.getId() + "  " + t.getContent());
        } catch (IOException e) {
            System.out.println("Could not send answer: " + e.getMessage());
        }
    }

    private void listen() {
        try {
            while (true) {
                Message m = gateway.receive();
                switch (m.getType()) {
                    case TASK:
                        onTask(m.getTask());
                        break;
                    case RESULT:
                        print(">>> #" + m.getTaskId() + " " + m.getText());
                        break;
                    case ROUND_END:
                        activeTasks.clear();
                        print("\n=============================\n" + m.getText() + "\n=============================");
                        break;
                    case GAME_OVER:
                        activeTasks.clear();
                        print("\n#############################\n" + m.getText() + "\n#############################");
                        break;
                    case ERROR:
                        print("[ERROR] " + m.getText());
                        break;
                    default:
                        print("* " + m.getText());
                }
            }
        } catch (IOException | ClassNotFoundException e) {
            disconnected = true;
            print("\nDisconnected from the Gateway. Press Enter to exit.");
            activeTasks.clear();
            timers.shutdownNow();
        }
    }

    /** Detyre e re: ruaje dhe nis nje countdown ne nje thread tjeter. */
    private void onTask(Task t) {
        activeTasks.put(t.getId(), t);
        print("\n-----------------------------------------------\n"
                + "TASK #" + t.getId() + "  [" + t.getType() + "]  " + t.getPoints() + " pts, "
                + t.getTimeLimitSeconds() + " seconds\n"
                + t.getContent() + "\n"
                + "(" + t.getHint() + ")\n"
                + "-----------------------------------------------\n"
                + (activeTasks.size() > 1
                ? activeTasks.size() + " tasks are open. Use #" + t.getId() + " <answer> for this one:" : "Your answer:"));

        int warnAt = t.getTimeLimitSeconds() - 5;
        if (warnAt > 0) {
            timers.schedule(() -> {
                if (activeTasks.containsKey(t.getId())) print("!! 5 seconds left for task #" + t.getId());
            }, warnAt, TimeUnit.SECONDS);
        }
        timers.schedule(() -> {
            if (activeTasks.remove(t.getId()) != null) print("Time's up for task #" + t.getId() + "!");
        }, t.getTimeLimitSeconds(), TimeUnit.SECONDS);
    }

    private static synchronized void print(String s) {
        System.out.println(s);
    }
}
