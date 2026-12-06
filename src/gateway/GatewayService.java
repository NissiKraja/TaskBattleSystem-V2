package gateway;

import common.AnswerResult;
import common.Connection;
import common.Log;
import common.Message;
import common.MessageType;
import common.ParentWatch;
import common.Role;
import common.ScoreRemote;

import java.io.EOFException;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * COORDINATOR / GATEWAY SERVICE.
 * - Pranon lidhje me ServerSocket (nje thread per cdo lidhje, nga thread pool).
 * - Regjistron sherbimet (Task Service dhe Solver-at).
 * - Rruton mesazhet: TASK -> te gjithe Solver-at, ANSWER -> Score Service (RMI).
 * - Zbulon klientet e shkeputur dhe dergon mesazhe gabimi.
 *
 * Perdorimi: java -cp bin gateway.GatewayService [scoreHost] [port]
 */
public class GatewayService {
    static final String NAME = "GATEWAY";
    public static final int DEFAULT_PORT = 5000;

    private final Map<String, Connection> solvers = new ConcurrentHashMap<>();
    /** Numri i secilit lojtar (P1, P2, ...). Mbetet i njejte gjate gjithe kohes qe lojtari eshte i lidhur. */
    private final Map<String, Integer> playerNumbers = new ConcurrentHashMap<>();
    /** Mbron listen e lojtareve, qe te gjithe ta marrin ne te njejten radhe. */
    private final Object rosterLock = new Object();
    /** Lidhja qe e ka zene vendin e Task Service (edhe para se te konfirmohet). */
    private Connection taskClaim;
    private volatile Connection taskService;
    private final String scoreHost;
    private volatile ScoreRemote score;
    private final AtomicInteger connectionCounter = new AtomicInteger();

    public GatewayService(String scoreHost) {
        this.scoreHost = scoreHost;
    }

    public static void main(String[] args) {
        ParentWatch.start();
        // Mos prit pafundesisht nese laptopi i Score Service humb rrjetin
        System.setProperty("sun.rmi.transport.tcp.responseTimeout", "5000");
        String scoreHost = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_PORT;
        new GatewayService(scoreHost).start(port);
    }

    void start(int port) {
        connectToScoreService();
        ExecutorService pool = Executors.newCachedThreadPool();
        try (ServerSocket server = new ServerSocket(port)) {
            Log.info(NAME, "Gateway listening on port " + port + ". Waiting for services...");
            while (true) {
                Socket socket = server.accept();
                int no = connectionCounter.incrementAndGet();
                pool.execute(() -> {
                    Thread.currentThread().setName("conn-" + no);
                    handle(socket);
                });
            }
        } catch (IOException e) {
            Log.error(NAME, "Server error: " + e.getMessage());
        } finally {
            pool.shutdownNow();
        }
    }

    /** Gjen Score Service ne RMI registry. Provon perseri nese nuk eshte gati. */
    private synchronized ScoreRemote connectToScoreService() {
        if (score != null) return score;
        try {
            Registry registry = LocateRegistry.getRegistry(scoreHost, ScoreRemote.REGISTRY_PORT);
            score = (ScoreRemote) registry.lookup(ScoreRemote.SERVICE_NAME);
            score.getScoreboard(); // test i lidhjes
            for (String p : solvers.keySet()) score.addPlayer(p); // nese Score Service u rinis
            Log.info(NAME, "Score Service registered (RMI at " + scoreHost + ":" + ScoreRemote.REGISTRY_PORT + ")");
        } catch (Exception e) {
            score = null;
            Log.error(NAME, "Score Service not reachable at " + scoreHost + " (" + e.getMessage()
                    + "). Will retry when needed.");
        }
        return score;
    }

    private interface ScoreCall<T> {
        T run(ScoreRemote s) throws RemoteException;
    }

    /**
     * Ben nje thirrje RMI te Score Service. Nese referenca eshte e vjeter (Score Service u rinis),
     * e kerkon perseri ne registry dhe provon edhe nje here.
     */
    private <T> T withScore(ScoreCall<T> call) throws RemoteException {
        for (int attempt = 1; ; attempt++) {
            ScoreRemote s = connectToScoreService();
            if (s == null) throw new RemoteException("Score Service is offline");
            try {
                return call.run(s);
            } catch (RemoteException e) {
                Log.error(NAME, "Score Service call failed: " + e.getMessage());
                score = null;
                boolean notExecuted = e instanceof java.rmi.ConnectException || e instanceof java.rmi.NoSuchObjectException;
                if (attempt == 2 || !notExecuted) throw e;
            }
        }
    }

    // ---------------------- Nje lidhje ----------------------

    private void handle(Socket socket) {
        Connection conn;
        try {
            conn = new Connection(socket);
        } catch (IOException e) {
            Log.error(NAME, "Handshake failed: " + e.getMessage());
            return;
        }
        Log.info(NAME, "New connection from " + conn.remoteAddress());

        String name = null;
        Role role = null;
        try {
            // Mesazhi i pare duhet te jete REGISTER
            Message first = conn.receive();
            if (first.getType() != MessageType.REGISTER) {
                conn.send(Message.of(MessageType.ERROR, NAME, "First message must be REGISTER"));
                return;
            }
            role = Role.valueOf(first.getText());
            name = first.getSender().trim();
            if (!register(conn, role, name)) return;

            // Lexo mesazhe derisa klienti te shkeputet
            while (true) {
                Message m = conn.receive();
                Log.info(NAME, "Received " + m);
                route(conn, role, name, m);
            }
        } catch (SocketTimeoutException e) {
            Log.error(NAME, "No signal from " + (name == null ? conn.remoteAddress() : "'" + name + "'") + " for "
                    + Connection.TIMEOUT_MILLIS / 1000 + "s. Connection lost (Wi-Fi down?)");
        } catch (EOFException | SocketException e) {
            // Klienti e mbylli lidhjen ose u shkeput papritur
        } catch (IOException | ClassNotFoundException | IllegalArgumentException e) {
            Log.error(NAME, "Error with " + conn.remoteAddress() + ": " + e.getMessage());
        } finally {
            if (name != null && role != null) unregister(conn, role, name);
            conn.close();
        }
    }

    private boolean register(Connection conn, Role role, String name) throws IOException {
        if (role == Role.TASK_SERVICE) {
            synchronized (this) {
                if (taskClaim == null) taskClaim = conn;
            }
            if (taskClaim != conn) {
                conn.send(Message.of(MessageType.ERROR, NAME, "A Task Service is already connected."));
                Log.error(NAME, "Rejected second Task Service from " + conn.remoteAddress());
                return false;
            }
            // REGISTERED duhet te jete mesazhi i pare, prandaj 'taskService' vendoset pas tij
            conn.send(Message.of(MessageType.REGISTERED, NAME, "Task Service registered. Players online: " + solvers.size()));
            taskService = conn;
            Log.info(NAME, "Task Service registered from " + conn.remoteAddress());
            announcePlayers();
            return true;
        }

        // SOLVER
        if (name.isEmpty() || name.length() > 12 || !name.matches("[A-Za-z0-9_]+")) {
            conn.send(Message.of(MessageType.ERROR, NAME, "Name must be 1-12 letters/digits."));
            return false;
        }
        int number = assignNumber(name); // e rezervon emrin
        if (number < 0) {
            conn.send(Message.of(MessageType.ERROR, NAME, "The name '" + name + "' is already taken."));
            Log.error(NAME, "Rejected duplicate player name '" + name + "'");
            return false;
        }
        try {
            withScore(s -> { s.addPlayer(name); return null; });
        } catch (RemoteException e) {
            Log.error(NAME, "Player '" + name + "' joined while the Score Service is offline");
        }
        // Se pari REGISTERED, pastaj shtimi te 'solvers'. Perndryshe nje broadcast nga nje thread
        // tjeter mund te arrinte para REGISTERED dhe klienti do ta kuptonte si refuzim.
        try {
            conn.send(Message.of(MessageType.REGISTERED, NAME, "Welcome " + name + "! You are P" + number
                    + ". Waiting for the game to start..."));
        } catch (IOException e) {
            releaseName(name);
            throw e;
        }
        solvers.put(name, conn);
        Log.info(NAME, "Player '" + name + "' (P" + number + ") joined from " + conn.remoteAddress()
                + ". Players online: " + solvers.size());
        broadcast(Message.of(MessageType.INFO, NAME, name + " (P" + number + ") joined the battle ("
                + solvers.size() + " players)."), name);
        announcePlayers();
        try {
            // Nje lojtar qe kthehet i merr piket e veta, prandaj tregoju te gjitheve tabelen
            String board = withScore(ScoreRemote::getScoreboard);
            broadcast(Message.of(MessageType.SCOREBOARD, NAME, "SCOREBOARD\n" + board), null);
        } catch (RemoteException e) {
            // Score Service offline: tabela vjen ne fund te raundit
        }
        return true;
    }

    /** Rezervon emrin dhe jep numrin me te vogel te lire (P1, P2, ...). Kthen -1 nese emri eshte i zene. */
    private int assignNumber(String name) {
        synchronized (rosterLock) {
            if (playerNumbers.containsKey(name)) return -1;
            int n = 1;
            while (playerNumbers.containsValue(n)) n++;
            playerNumbers.put(name, n);
            return n;
        }
    }

    /** Lojtari iku: hiqe nga tabela dhe liro emrin (ne kete radhe, qe nje rilidhje e shpejte te mos fshihet). */
    private void releaseName(String name) {
        try {
            withScore(s -> { s.removePlayer(name); return null; });
        } catch (RemoteException e) {
            Log.error(NAME, "Could not remove '" + name + "' from the scoreboard: " + e.getMessage());
        }
        synchronized (rosterLock) {
            playerNumbers.remove(name);
        }
    }

    /** Lista "Players: P1 Ana, P2 Bob" per lojtaret (GUI e perdor per avataret) dhe numri per Task Service. */
    private void announcePlayers() {
        synchronized (rosterLock) {
            List<Map.Entry<String, Integer>> list = new ArrayList<>(playerNumbers.entrySet());
            list.removeIf(e -> !solvers.containsKey(e.getKey()));
            list.sort(Map.Entry.comparingByValue());
            StringBuilder text = new StringBuilder("Players:");
            for (int i = 0; i < list.size(); i++) {
                text.append(i == 0 ? " " : ", ").append("P").append(list.get(i).getValue()).append(" ").append(list.get(i).getKey());
            }
            broadcast(Message.of(MessageType.PLAYER_LIST, NAME, text.toString()), null);
            notifyTaskService(Message.of(MessageType.INFO, NAME, "PLAYERS " + list.size()));
        }
    }

    private void unregister(Connection conn, Role role, String name) {
        if (role == Role.TASK_SERVICE) {
            synchronized (this) {
                if (taskClaim != conn) return;
                taskClaim = null;
                taskService = null;
            }
            Log.error(NAME, "Task Service disconnected!");
            broadcast(Message.of(MessageType.ERROR, NAME, "Task Service disconnected. Game paused."), null);
            return;
        }
        if (solvers.remove(name, conn)) {
            Log.info(NAME, "Player '" + name + "' disconnected. Players online: " + solvers.size());
            broadcast(Message.of(MessageType.INFO, NAME, name + " left the battle."), null);
            announcePlayers();
            releaseName(name);
        }
    }

    // ---------------------- Rrutimi ----------------------

    private void route(Connection from, Role role, String name, Message m) throws IOException {
        switch (m.getType()) {
            case GAME_START:
            case TASK:
            case INFO:
                if (role != Role.TASK_SERVICE) { deny(from, m); return; }
                if (m.getType() == MessageType.GAME_START) resetScores();
                if (solvers.isEmpty()) {
                    from.send(Message.of(MessageType.ERROR, NAME, "No players connected."));
                    return;
                }
                int sent = broadcast(m, null);
                Log.info(NAME, "Routed " + m.getType() + (m.getTask() != null ? " #" + m.getTaskId() : "") + " to " + sent + " player(s)");
                break;

            case ROUND_END:
            case GAME_OVER:
                if (role != Role.TASK_SERVICE) { deny(from, m); return; }
                broadcastResults(m);
                break;

            case ANSWER:
                if (role != Role.SOLVER) { deny(from, m); return; }
                forwardAnswer(from, name, m);
                break;

            default:
                from.send(Message.of(MessageType.ERROR, NAME, "Unsupported message type: " + m.getType()));
                Log.error(NAME, "Unsupported message " + m.getType() + " from " + name);
        }
    }

    private void deny(Connection from, Message m) throws IOException {
        from.send(Message.of(MessageType.ERROR, NAME, "You are not allowed to send " + m.getType()));
    }

    /** Dergon pergjigjen te Score Service me RMI dhe i kthen rezultatin lojtarit. */
    private void forwardAnswer(Connection from, String player, Message m) throws IOException {
        try {
            AnswerResult r = withScore(s -> s.submitAnswer(player, m.getTaskId(), m.getAnswer()));
            MessageType type = r.isError() ? MessageType.ERROR : MessageType.RESULT;
            from.send(Message.of(type, NAME, r.getMessage()).withTaskId(m.getTaskId()));
            Log.info(NAME, "Result for " + player + " on #" + m.getTaskId() + ": " + r.getStatus());
            broadcastFeed(player, m.getTaskId(), r);
        } catch (RemoteException e) {
            from.send(Message.of(MessageType.ERROR, NAME, "Score Service is offline. Answer not counted.")
                    .withTaskId(m.getTaskId()));
        }
    }

    /**
     * Njofton te gjithe lojtaret kush u pergjigj dhe si (pa e treguar pergjigjen).
     * Formati: "Ana answered task #3: CORRECT +15 (first!)" / "... WRONG" / "... TOO LATE".
     */
    private void broadcastFeed(String player, int taskId, AnswerResult r) {
        String what;
        switch (r.getStatus()) {
            case CORRECT:
                what = "CORRECT +" + r.getPointsAwarded() + (r.getMessage().contains("first") ? " (first!)" : "");
                break;
            case WRONG:
                what = "WRONG";
                break;
            case TOO_LATE:
                what = "TOO LATE";
                break;
            default:
                return; // pergjigje e dyfishte / detyre e panjohur: s'ka nevoje per njoftim
        }
        broadcast(Message.of(MessageType.FEED, player, player + " answered task #" + taskId + ": " + what)
                .withTaskId(taskId), null);
    }

    /** Ne fund te raundit/lojes: shto pergjigjen e sakte dhe tabelen e pikeve. */
    private void broadcastResults(Message m) {
        StringBuilder text = new StringBuilder();
        if (m.getText() != null) text.append(m.getText()).append("\n");
        try {
            if (m.getType() == MessageType.ROUND_END) {
                for (int id : m.getTaskIds()) {
                    text.append("Correct answer for #").append(id).append(": ")
                            .append(withScore(s -> s.revealAnswer(id)).replace("|", " / ")).append("\n");
                }
            } else {
                String leader = withScore(ScoreRemote::getLeader);
                text.append("WINNER: ").append(leader == null ? "nobody scored this time" : leader).append("\n");
            }
            text.append("SCOREBOARD\n").append(withScore(ScoreRemote::getScoreboard));
        } catch (RemoteException e) {
            text.append("(scoreboard unavailable)");
        }
        Message out = Message.of(m.getType(), NAME, text.toString()).withTaskIds(m.getTaskIds());
        broadcast(out, null);
        notifyTaskService(Message.of(MessageType.SCOREBOARD, NAME, text.toString()));
        Log.info(NAME, "Sent " + m.getType() + " + scoreboard to " + solvers.size() + " player(s)");
    }

    private void resetScores() {
        try {
            withScore(s -> { s.resetScores(); return null; });
        } catch (RemoteException e) {
            Log.error(NAME, "Scores were not reset: " + e.getMessage());
        }
    }

    /** Dergon te gjithe Solver-at (pervec 'except'). Kthen sa e moren. */
    private int broadcast(Message m, String except) {
        int count = 0;
        for (Map.Entry<String, Connection> e : solvers.entrySet()) {
            if (e.getKey().equals(except)) continue;
            try {
                e.getValue().send(m);
                count++;
            } catch (IOException ex) {
                // Shkeputja do te pastrohet nga thread-i i atij klienti
                Log.error(NAME, "Could not send to " + e.getKey() + ": " + ex.getMessage());
                e.getValue().close();
            }
        }
        return count;
    }

    private void notifyTaskService(Message m) {
        Connection ts = taskService;
        if (ts == null) return;
        try {
            ts.send(m);
        } catch (IOException e) {
            Log.error(NAME, "Could not notify Task Service: " + e.getMessage());
        }
    }
}
