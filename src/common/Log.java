package common;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Log i thjeshte ne console me ore dhe emrin e thread-it. */
public final class Log {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private Log() {}

    public static synchronized void info(String service, String msg) {
        System.out.println("[" + LocalTime.now().format(TIME) + "] [" + service + "] ["
                + Thread.currentThread().getName() + "] " + msg);
    }

    public static synchronized void error(String service, String msg) {
        System.out.println("[" + LocalTime.now().format(TIME) + "] [" + service + "] [ERROR] " + msg);
    }
}
