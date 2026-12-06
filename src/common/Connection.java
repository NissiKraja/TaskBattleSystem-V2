package common;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;

/**
 * Mbeshtjell nje Socket me ObjectOutputStream/ObjectInputStream.
 * send() eshte synchronized: disa thread-e mund te shkruajne ne te njejtin socket.
 *
 * HEARTBEAT: nese nje laptop humb Wi-Fi, TCP nuk njofton askend. Prandaj cdo ane dergon
 * PING cdo 5 sekonda, dhe nese per 15 sekonda nuk vjen asgje, receive() hedh
 * SocketTimeoutException dhe lidhja konsiderohet e humbur.
 */
public class Connection implements AutoCloseable {
    public static final int PING_MILLIS = 5000;
    public static final int TIMEOUT_MILLIS = 15000;

    private final Socket socket;
    private final ObjectOutputStream out;
    private final ObjectInputStream in;

    public Connection(Socket socket) throws IOException {
        this.socket = socket;
        try {
            socket.setSoTimeout(TIMEOUT_MILLIS);
            // Rendi ka rendesi: krijo dhe flush output-in para input-it, perndryshe te dyja palet bllokohen.
            this.out = new ObjectOutputStream(socket.getOutputStream());
            this.out.flush();
            this.in = new ObjectInputStream(socket.getInputStream());
        } catch (IOException e) {
            close();
            throw e;
        }
        Thread heartbeat = new Thread(this::pingLoop, "heartbeat");
        heartbeat.setDaemon(true);
        heartbeat.start();
    }

    private void pingLoop() {
        try {
            while (!socket.isClosed()) {
                Thread.sleep(PING_MILLIS);
                send(new Message(MessageType.PING, "heartbeat"));
            }
        } catch (IOException | InterruptedException e) {
            // Lidhja u mbyll: thread-i qe lexon e zbulon dhe e pastron vete
        }
    }

    public synchronized void send(Message m) throws IOException {
        out.writeObject(m);
        out.reset(); // mos ruaj cache te objekteve te vjetra
        out.flush();
    }

    /** Kthen mesazhin e radhes. PING-et vetem tregojne se ana tjeter eshte gjalle, prandaj kapercehen. */
    public Message receive() throws IOException, ClassNotFoundException {
        while (true) {
            Message m = (Message) in.readObject();
            if (m.getType() != MessageType.PING) return m;
        }
    }

    public String remoteAddress() {
        return socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
    }

    @Override
    public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
