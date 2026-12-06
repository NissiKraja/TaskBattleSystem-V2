package score;

import common.Log;
import common.ParentWatch;
import common.ScoreRemote;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

/**
 * SCORE SERVICE (Java RMI).
 * Starton RMI registry ne portin 1099 dhe publikon objektin "ScoreService".
 *
 * Perdorimi: java -cp bin score.ScoreService [IP-ja e ketij laptopi]
 * IP-ja duhet kur sherbimet jane ne laptope te ndryshme, perndryshe
 * RMI mund t'u jape klienteve adresen e gabuar (p.sh. 127.0.0.1).
 */
public class ScoreService {
    public static void main(String[] args) {
        ParentWatch.start();
        if (args.length > 0) {
            System.setProperty("java.rmi.server.hostname", args[0]);
        }
        try {
            ScoreServiceImpl impl = new ScoreServiceImpl();
            Registry registry = LocateRegistry.createRegistry(ScoreRemote.REGISTRY_PORT);
            registry.rebind(ScoreRemote.SERVICE_NAME, impl);
            Log.info("SCORE", "Score Service started. RMI registry on port " + ScoreRemote.REGISTRY_PORT
                    + ", object on port " + ScoreRemote.OBJECT_PORT + ", bound as '" + ScoreRemote.SERVICE_NAME + "'"
                    + (args.length > 0 ? " (hostname " + args[0] + ")" : ""));
            Log.info("SCORE", "Waiting for Gateway and Task Service...");
        } catch (Exception e) {
            Log.error("SCORE", "Could not start: " + e);
            System.exit(1);
        }
    }
}
