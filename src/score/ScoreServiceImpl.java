package score;

import common.AnswerResult;
import common.AnswerResult.Status;
import common.Log;
import common.ScoreRemote;
import common.Task;
import common.TaskType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Objekti RMI qe jeton ne Score Service.
 * RMI therret metodat nga thread-e te ndryshme njekohesisht, prandaj
 * perdorim ConcurrentHashMap dhe synchronized aty ku duhet.
 */
public class ScoreServiceImpl extends UnicastRemoteObject implements ScoreRemote {
    private static final String NAME = "SCORE";
    private static final Pattern SAVED_LINE = Pattern.compile("^\\s*\\d+\\.\\s+(\\w+)\\s+(\\d+) pts");
    /** Bonus per lojtarin e pare qe pergjigjet sakte. */
    static final int FIRST_CORRECT_BONUS = 5;
    /** Sekonda shtese per vonesen e rrjetit. */
    private static final long GRACE_MILLIS = 1500;

    /** Te dhenat per nje detyre aktive. */
    private static class ActiveTask {
        final Task task;
        final String correctAnswer;
        final long deadline;
        final Set<String> answeredBy = ConcurrentHashMap.newKeySet();
        boolean someoneCorrect = false;

        ActiveTask(Task task, String correctAnswer) {
            this.task = task;
            this.correctAnswer = correctAnswer;
            this.deadline = System.currentTimeMillis() + task.getTimeLimitSeconds() * 1000L + GRACE_MILLIS;
        }
    }

    private final Map<Integer, ActiveTask> tasks = new ConcurrentHashMap<>();
    private final Map<String, Integer> scores = new ConcurrentHashMap<>();
    /** Piket e lojtareve qe jane shkeputur: i marrin perseri kur kthehen. */
    private final Map<String, Integer> offline = new ConcurrentHashMap<>();
    private final Path saveFile = Paths.get("scoreboard.txt");

    public ScoreServiceImpl() throws RemoteException {
        super(OBJECT_PORT);
        load();
    }

    @Override
    public void registerTask(Task task, String correctAnswer) {
        tasks.put(task.getId(), new ActiveTask(task, correctAnswer));
        Log.info(NAME, "Registered " + task + " (correct answer: " + correctAnswer + ")");
    }

    @Override
    public AnswerResult submitAnswer(String player, int taskId, String answer) {
        ActiveTask at = tasks.get(taskId);
        if (at == null) {
            Log.info(NAME, player + " answered unknown task #" + taskId);
            return new AnswerResult(Status.UNKNOWN_TASK, 0, "Task #" + taskId + " does not exist.");
        }
        if (!at.answeredBy.add(player)) {
            Log.info(NAME, player + " tried to answer #" + taskId + " twice");
            return new AnswerResult(Status.ALREADY_ANSWERED, 0, "You already answered task #" + taskId + ".");
        }
        if (System.currentTimeMillis() > at.deadline) {
            Log.info(NAME, player + " answered #" + taskId + " too late");
            return new AnswerResult(Status.TOO_LATE, 0, "Too late! Time for task #" + taskId + " is over.");
        }

        boolean correct = isCorrect(at.task.getType(), answer, at.correctAnswer);
        if (!correct) {
            Log.info(NAME, player + " answered #" + taskId + " '" + answer + "' -> WRONG");
            return new AnswerResult(Status.WRONG, 0, "Wrong! (" + answer + ")");
        }

        int points = at.task.getPoints();
        boolean first;
        synchronized (at) {           // vetem nje lojtar mund te jete "i pari"
            first = !at.someoneCorrect;
            at.someoneCorrect = true;
        }
        if (first) points += FIRST_CORRECT_BONUS;
        scores.merge(player, points, Integer::sum);
        save();

        Log.info(NAME, player + " answered #" + taskId + " '" + answer + "' -> CORRECT +" + points
                + (first ? " (first!)" : ""));
        return new AnswerResult(Status.CORRECT, points,
                "Correct! +" + at.task.getPoints() + (first ? " +" + FIRST_CORRECT_BONUS + " bonus for being first" : ""));
    }

    @Override
    public String revealAnswer(int taskId) {
        ActiveTask at = tasks.get(taskId);
        if (at == null) return "?";
        if (System.currentTimeMillis() <= at.deadline) {
            Log.error(NAME, "Refused to reveal the answer of #" + taskId + ": the task is still open");
            return "(hidden until the time is over)";
        }
        return at.correctAnswer;
    }

    @Override
    public synchronized void addPlayer(String player) {
        Integer saved = offline.remove(player);
        scores.putIfAbsent(player, saved == null ? 0 : saved);
        Log.info(NAME, "Player added to scoreboard: " + player + " (" + scores.get(player) + " pts)");
    }

    @Override
    public synchronized void removePlayer(String player) {
        Integer points = scores.remove(player);
        if (points != null) offline.put(player, points);
        Log.info(NAME, "Player removed from scoreboard: " + player + " (points kept in case they return)");
    }

    @Override
    public String getScoreboard() {
        return format(sorted(scores));
    }

    private static String format(List<Map.Entry<String, Integer>> list) {
        if (list.isEmpty()) return "  (no players)";
        StringBuilder sb = new StringBuilder();
        int rank = 1;
        for (Map.Entry<String, Integer> e : list) {
            sb.append(String.format("  %d. %-12s %4d pts%n", rank++, e.getKey(), e.getValue()));
        }
        return sb.toString().replaceAll("\\s+$", "");
    }

    @Override
    public String getLeader() {
        List<Map.Entry<String, Integer>> list = sorted(scores);
        if (list.isEmpty()) return null;
        int best = list.get(0).getValue();
        if (best == 0) return null; // askush nuk mori pike
        // Barazim: kthe te gjithe emrat me piket maksimale
        return list.stream().filter(e -> e.getValue() == best)
                .map(Map.Entry::getKey).collect(Collectors.joining(" & "))
                + " with " + best + " pts";
    }

    @Override
    public synchronized void resetScores() {
        scores.replaceAll((k, v) -> 0);
        offline.clear();
        tasks.clear();
        Log.info(NAME, "Scores reset for a new game");
        save();
    }

    private static List<Map.Entry<String, Integer>> sorted(Map<String, Integer> points) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(points.entrySet());
        list.sort((a, b) -> b.getValue() != a.getValue().intValue()
                ? b.getValue() - a.getValue() : a.getKey().compareToIgnoreCase(b.getKey()));
        return list;
    }

    /** Lexon scoreboard.txt kur niset sherbimi, qe piket te mos humbin nese Score Service riniset ne mes te lojes. */
    private void load() {
        if (!Files.exists(saveFile)) return;
        try {
            for (String line : Files.readAllLines(saveFile, StandardCharsets.UTF_8)) {
                Matcher m = SAVED_LINE.matcher(line);
                if (m.find()) offline.put(m.group(1), Integer.parseInt(m.group(2)));
            }
            Log.info(NAME, "Loaded " + offline.size() + " saved score(s) from " + saveFile);
        } catch (IOException e) {
            Log.error(NAME, "Could not read " + saveFile + ": " + e.getMessage());
        }
    }

    /** Ruan tabelen ne skedar (scoreboard.txt), bashke me lojtaret e shkeputur. */
    private synchronized void save() {
        try {
            Map<String, Integer> all = new HashMap<>(offline);
            all.putAll(scores);
            Files.write(saveFile, format(sorted(all)).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.error(NAME, "Could not save scoreboard: " + e.getMessage());
        }
    }

    // ---------------------- Validimi i pergjigjeve ----------------------

    /** Krahason pergjigjen sipas llojit te detyres (pa u merakosur per hapesira, shkronja te medha etj.). */
    static boolean isCorrect(TaskType type, String given, String expected) {
        if (given == null) return false;
        String g = given.trim();
        switch (type) {
            case PALINDROME:
            case PRIME:
                return yesNo(g) != null && yesNo(g).equals(yesNo(expected));
            case SORT:
                return numbers(g).equals(numbers(expected));
            case WORD_COUNT:
            case ARITHMETIC:
                return sameNumber(g, expected);
            case REVERSE:
                return normalize(g).equals(normalize(expected));
            case TRIVIA:
            default:
                // Pyetjet trivia mund te kene disa pergjigje te pranueshme, te ndara me '|'
                for (String option : expected.split("\\|")) {
                    if (normalize(g).equals(normalize(option))) return true;
                }
                return false;
        }
    }

    private static String normalize(String s) {
        return s.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private static Boolean yesNo(String s) {
        String n = normalize(s);
        if (n.equals("yes") || n.equals("y") || n.equals("po") || n.equals("true")) return true;
        if (n.equals("no") || n.equals("n") || n.equals("jo") || n.equals("false")) return false;
        return null;
    }

    private static List<String> numbers(String s) {
        return Arrays.stream(s.split("[^0-9-]+"))
                .filter(x -> !x.isEmpty()).collect(Collectors.toList());
    }

    private static boolean sameNumber(String given, String expected) {
        try {
            double g = Double.parseDouble(given.replace(",", "."));
            double e = Double.parseDouble(expected);
            return Math.abs(g - e) < 0.01;
        } catch (NumberFormatException ex) {
            return false;
        }
    }
}
