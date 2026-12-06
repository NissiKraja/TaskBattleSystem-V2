package common;

import java.io.Serializable;

/** Mesazhi standard qe dergohet me ObjectOutputStream mes sherbimeve. */
public class Message implements Serializable {
    private static final long serialVersionUID = 1L;

    private final MessageType type;
    private final String sender;
    private String text;
    private Task task;
    private int taskId;
    private String answer;
    private int[] taskIds = new int[0]; // ROUND_END: te gjitha detyrat e raundit

    public Message(MessageType type, String sender) {
        this.type = type;
        this.sender = sender;
    }

    public static Message of(MessageType type, String sender, String text) {
        Message m = new Message(type, sender);
        m.text = text;
        return m;
    }

    public static Message task(String sender, Task task) {
        Message m = new Message(MessageType.TASK, sender);
        m.task = task;
        m.taskId = task.getId();
        return m;
    }

    public static Message answer(String sender, int taskId, String answer) {
        Message m = new Message(MessageType.ANSWER, sender);
        m.taskId = taskId;
        m.answer = answer;
        return m;
    }

    public MessageType getType() { return type; }
    public String getSender() { return sender; }
    public String getText() { return text; }
    public Task getTask() { return task; }
    public int getTaskId() { return taskId; }
    public String getAnswer() { return answer; }

    public int[] getTaskIds() { return taskIds; }

    public Message withTaskIds(int[] ids) { this.taskIds = ids; return this; }
    public Message withText(String text) { this.text = text; return this; }
    public Message withTaskId(int id) { this.taskId = id; return this; }

    @Override
    public String toString() {
        return type + " from " + sender
                + (task != null ? " [" + task + "]" : "")
                + (answer != null ? " answer='" + answer + "' for #" + taskId : "")
                + (text != null ? " \"" + text + "\"" : "");
    }
}
