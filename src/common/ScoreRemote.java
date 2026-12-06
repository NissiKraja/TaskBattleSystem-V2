package common;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * Nderfaqja RMI e Score Service.
 * Task Service e perdor per te regjistruar detyrat me pergjigjen e sakte,
 * Gateway e perdor per te derguar pergjigjet dhe per te lexuar tabelen.
 */
public interface ScoreRemote extends Remote {
    String SERVICE_NAME = "ScoreService";
    int REGISTRY_PORT = 1099;
    /** Port fiks per objektin RMI (pa kete, RMI zgjedh port te rastesishem dhe firewall-i e bllokon). */
    int OBJECT_PORT = 1100;

    /** Regjistron detyren dhe pergjigjen e sakte. Koha fillon tani. */
    void registerTask(Task task, String correctAnswer) throws RemoteException;

    /** Kontrollon pergjigjen e lojtarit dhe shton piket. */
    AnswerResult submitAnswer(String player, int taskId, String answer) throws RemoteException;

    /** Kthen pergjigjen e sakte, por vetem pasi te kete mbaruar koha e detyres. */
    String revealAnswer(int taskId) throws RemoteException;

    void addPlayer(String player) throws RemoteException;

    /** Lojtari u shkeput. Piket i ruhen dhe i kthehen nese lidhet perseri. */
    void removePlayer(String player) throws RemoteException;

    /** Tabela e pikeve si tekst i formatuar. */
    String getScoreboard() throws RemoteException;

    /** Emri i lojtarit me me shume pike (ose null). */
    String getLeader() throws RemoteException;

    /** Fillon loje te re: piket e lojtareve aktive behen 0. */
    void resetScores() throws RemoteException;
}
