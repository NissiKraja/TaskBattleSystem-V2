package common;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Nis nje sherbim si aplikacion Java me vete (proces / JVM i ndare), me ProcessBuilder.
 * Perdoret nga Server dhe ServerGUI: nje klikim, por tre procese te pavarura.
 */
public final class ServiceLauncher {
    private ServiceLauncher() {}

    /**
     * Nis sherbimin dhe pret derisa ne log te shfaqet 'readyText'.
     * @param onLine merr cdo rresht qe shkruan sherbimi
     * @param onExit thirret kur procesi mbaron
     */
    public static Process start(String mainClass, String readyText, Consumer<String> onLine, Runnable onExit,
                                String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(Arrays.asList(
                System.getProperty("java.home") + File.separator + "bin" + File.separator + "java",
                "-Dlauncher.child=true", "-cp", System.getProperty("java.class.path"), mainClass));
        cmd.addAll(Arrays.asList(args));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        Runtime.getRuntime().addShutdownHook(new Thread(p::destroy));

        CountDownLatch finished = new CountDownLatch(1); // gati ose i ndalur
        boolean[] ready = new boolean[1];
        Thread reader = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = in.readLine()) != null) {
                    onLine.accept(line);
                    if (line.contains(readyText)) {
                        ready[0] = true;
                        finished.countDown();
                    }
                }
            } catch (IOException ignored) { }
            finished.countDown();
            onExit.run();
        }, "log-" + mainClass);
        reader.setDaemon(true);
        reader.start();

        if (!finished.await(20, TimeUnit.SECONDS) || !ready[0]) {
            p.destroy();
            throw new IOException(mainClass + " did not start (see the log above)");
        }
        return p;
    }
}
