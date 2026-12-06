package common;

import java.io.Serializable;

/**
 * Nje detyre (challenge). Udheton neper rrjet me ObjectOutputStream dhe RMI,
 * prandaj eshte Serializable. Pergjigjja e sakte NUK eshte ketu: ajo dergohet
 * vetem te Score Service, qe lojtaret te mos e shohin.
 */
public class Task implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int id;
    private final TaskType type;
    private final String content;
    private final int points;
    private final int timeLimitSeconds;
    private final String hint; // si duhet shkruar pergjigjja

    public Task(int id, TaskType type, String content, int points, int timeLimitSeconds, String hint) {
        this.id = id;
        this.type = type;
        this.content = content;
        this.points = points;
        this.timeLimitSeconds = timeLimitSeconds;
        this.hint = hint;
    }

    public int getId() { return id; }
    public TaskType getType() { return type; }
    public String getContent() { return content; }
    public int getPoints() { return points; }
    public int getTimeLimitSeconds() { return timeLimitSeconds; }
    public String getHint() { return hint; }

    @Override
    public String toString() {
        return "Task #" + id + " | " + type + " | " + points + " pts | " + timeLimitSeconds + "s";
    }
}
