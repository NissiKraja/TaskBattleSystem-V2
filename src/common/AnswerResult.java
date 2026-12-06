package common;

import java.io.Serializable;

/** Rezultati qe Score Service kthen per nje pergjigje (kthehet me RMI). */
public class AnswerResult implements Serializable {
    private static final long serialVersionUID = 1L;

    public enum Status { CORRECT, WRONG, TOO_LATE, ALREADY_ANSWERED, UNKNOWN_TASK }

    private final Status status;
    private final int pointsAwarded;
    private final String message;

    public AnswerResult(Status status, int pointsAwarded, String message) {
        this.status = status;
        this.pointsAwarded = pointsAwarded;
        this.message = message;
    }

    public Status getStatus() { return status; }
    public int getPointsAwarded() { return pointsAwarded; }
    public String getMessage() { return message; }

    /** Pergjigjet per detyra te panjohura ose te dyfishta trajtohen si gabime te protokollit. */
    public boolean isError() {
        return status == Status.UNKNOWN_TASK || status == Status.ALREADY_ANSWERED;
    }
}
