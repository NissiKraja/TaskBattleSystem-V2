package gui;

import common.Connection;
import common.Log;
import common.Message;
import common.MessageType;
import common.Role;
import common.Task;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Pjesa e rrjetit per lojtarin me GUI (si SolverService, por pa console).
 * - join(): lidhet me Gateway me Socket dhe regjistrohet si SOLVER.
 * - Nje thread degjon mesazhet dhe ia jep GUI-t ne Event Dispatch Thread.
 * - Per cdo detyre aktive, nje thread nga pool-i 'timers' mat kohen (disa detyra njekohesisht).
 * - Cdo ngjarje e rendesishme shkruhet edhe ne console (Log).
 * - Pergjigjet dergohen nga nje thread tjeter, qe GUI te mos bllokohet nga rrjeti.
 */
public class GameClient {

    public interface Listener {
        void onMessage(Message m);
        void onDisconnected(String reason);
    }

    private static final String NAME = "PLAYER";

    private final String host;
    private final String name;
    private Connection conn;
    private Listener listener;
    private volatile boolean closed;
    private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "gui-sender");
        t.setDaemon(true);
        return t;
    });

    private final ScheduledExecutorService timers = Executors.newScheduledThreadPool(4, r -> {
        Thread t = new Thread(r, "task-timer");
        t.setDaemon(true);
        return t;
    });

    public GameClient(String host, String name) {
        this.host = host;
        this.name = name;
    }

    /** Lidhet dhe regjistrohet. Kthen mesazhin e mireseardhjes, ose hedh IOException me arsyen. */
    public String join() throws IOException {
        Log.info(NAME, "Connecting to " + host + " as '" + name + "'...");
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, Integer.getInteger("gateway.port", 5000)), 5000);
        } catch (IOException e) {
            try { socket.close(); } catch (IOException ignored) { }
            Log.error(NAME, "Connection failed: " + e.getMessage());
            throw new IOException("Can't reach the server at " + host + ". Is the Server running and the IP correct?");
        }
        conn = new Connection(socket);
        conn.send(Message.of(MessageType.REGISTER, name, Role.SOLVER.name()));
        Message reply;
        try {
            reply = conn.receive();
        } catch (ClassNotFoundException e) {
            conn.close();
            throw new IOException("The server sent an unexpected reply.");
        }
        if (reply.getType() != MessageType.REGISTERED) {
            conn.close();
            Log.error(NAME, "Refused by the Gateway: " + reply.getText());
            throw new IOException(reply.getText());
        }
        Log.info(NAME, "Registered: " + reply.getText());
        return reply.getText();
    }

    /** Nis thread-in qe degjon mesazhet nga Gateway. */
    public void start(Listener l) {
        this.listener = l;
        Thread t = new Thread(() -> {
            try {
                while (true) {
                    Message m = conn.receive();
                    Log.info(NAME, "Received " + m);
                    if (m.getTask() != null) watch(m.getTask());
                    SwingUtilities.invokeLater(() -> l.onMessage(m));
                }
            } catch (IOException | ClassNotFoundException e) {
                if (!closed) Log.error(NAME, "Lost connection to the server: " + e);
                conn.close();
                timers.shutdownNow();
                if (!closed) SwingUtilities.invokeLater(() -> l.onDisconnected("Lost connection to the server."));
            }
        }, "gui-listener");
        t.setDaemon(true);
        t.start();
    }

    /** Nje timer per kete detyre, i pavarur nga detyrat e tjera aktive. */
    private void watch(Task t) {
        timers.schedule(() -> Log.info(NAME, "Time is over for task #" + t.getId()),
                t.getTimeLimitSeconds(), TimeUnit.SECONDS);
    }

    public void sendAnswer(int taskId, String answer) {
        sender.execute(() -> {
            try {
                conn.send(Message.answer(name, taskId, answer));
                Log.info(NAME, "Sent answer for #" + taskId + ": " + answer);
            } catch (IOException e) {
                if (!closed && listener != null) {
                    SwingUtilities.invokeLater(() -> listener.onDisconnected("Could not send the answer: " + e.getMessage()));
                }
            }
        });
    }

    public void close() {
        closed = true;
        sender.shutdownNow();
        timers.shutdownNow();
        Log.info(NAME, "Connection closed");
        if (conn != null) conn.close();
    }
}
